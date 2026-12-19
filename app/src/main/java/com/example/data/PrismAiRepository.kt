package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.ArtStyle
import com.example.model.ClassicArtStyles
import com.example.model.EditRecipe
import com.example.model.PaletteColorInfo
import com.example.model.StudioAspectRatio
import com.example.model.StyleStrength
import com.example.model.TextEditAction
import com.example.model.VisionAnalysisResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "PrismAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class PrismAiRepository {

    // Text editing models with lazy initialization and explicit thinkingConfig
    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are PrismEdit, a crisp expert editorial assistant. " +
                        "Return ONLY the edited text itself with no preamble, no quotes around the whole response, " +
                        "and no commentary explaining your changes unless explicitly requested."
                )
            }
        )

    private val primaryTextModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400
        createTextModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackTextModel by lazy {
        createTextModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    // Structured Vision Analysis schema and paired models
    private val visionSchema = Schema.obj(
        properties = mapOf(
            "subjectAndMood" to Schema.string(description = "Concise 1-2 sentence description of the main subject and emotional mood."),
            "lightingAndComposition" to Schema.string(description = "Concise 1-2 sentence critique of lighting, depth, and framing."),
            "colorPalette" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Evocative color name (e.g. 'Deep Cobalt')"),
                        "hex" to Schema.string(description = "6-digit uppercase hex code starting with # (e.g. '#1E4C8A')")
                    )
                ),
                description = "4 to 5 dominant colors present in the photo"
            ),
            "recommendedStyleName" to Schema.enumeration(
                values = ClassicArtStyles.all.map { it.name },
                description = "The single classic art style from this list that would best elevate this photo"
            ),
            "recommendedStyleReason" to Schema.string(description = "One sentence explaining why that classic art style suits this photo."),
            "editRecipes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short 2-4 word title for the edit recipe"),
                        "instruction" to Schema.string(description = "A concrete ready-to-run AI photo editing instruction")
                    )
                ),
                description = "Exactly 3 creative, specific photo edit instructions tailored to this image"
            ),
            "caption" to Schema.string(description = "An evocative, share-ready social caption (1-2 sentences)"),
            "altText" to Schema.string(description = "Objective, accessible alt text description for screen readers")
        )
    )

    private fun createVisionModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = visionSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryVisionModel by lazy {
        createVisionModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackVisionModel by lazy {
        createVisionModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    // Image editing & style transfer model (zero-config baseline preserves/adapts input framing)
    private val imageEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun createImageGenModel(aspectRatio: StudioAspectRatio): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(aspectRatio.sdkRatio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun applyStyleTransfer(
        inputBitmap: Bitmap,
        style: ArtStyle,
        strength: StyleStrength,
        customNote: String
    ): Bitmap {
        val promptText = ClassicArtStyles.buildPrompt(style, strength, customNote)
        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageEditModel.generateContent(
                content {
                    image(inputBitmap)
                    text(promptText)
                }
            )
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
        }
        return bitmap ?: throw IllegalStateException("No styled image was returned by the model.")
    }

    suspend fun editImage(
        inputBitmap: Bitmap,
        instruction: String
    ): Bitmap {
        val fullInstruction =
            "Edit this photo according to the following instruction while keeping unmentioned elements coherent and natural: $instruction. No borders, frames, or watermarks."
        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageEditModel.generateContent(
                content {
                    image(inputBitmap)
                    text(fullInstruction)
                }
            )
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
        }
        return bitmap ?: throw IllegalStateException("No edited image was returned by the model.")
    }

    suspend fun generateImage(
        prompt: String,
        aspectRatio: StudioAspectRatio
    ): Bitmap {
        val model = createImageGenModel(aspectRatio)
        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = model.generateContent(prompt)
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
        }
        return bitmap ?: throw IllegalStateException("No generated image was returned by the model.")
    }

    suspend fun streamTextEdit(
        sourceText: String,
        action: TextEditAction,
        tone: String,
        language: String,
        customInstruction: String,
        onChunk: (String) -> Unit
    ): String {
        val directive = buildString {
            when {
                customInstruction.isNotBlank() -> {
                    append("Apply this exact editing instruction: ")
                    append(customInstruction.trim())
                }
                action == TextEditAction.TONE -> {
                    append("Rewrite this text in a ")
                    append(tone)
                    append(" tone while preserving the core message.")
                }
                action == TextEditAction.TRANSLATE -> {
                    append("Translate this text naturally and accurately into ")
                    append(language)
                    append(".")
                }
                else -> append(action.systemHint)
            }
            append("\n\nSource text:\n")
            append(sourceText.trim())
        }

        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(directive).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun analyzeImage(bitmap: Bitmap): VisionAnalysisResult {
        val prompt = content {
            image(bitmap)
            text(
                "Analyze this photograph as a senior art director and photo editor. " +
                    "Identify its subject/mood, lighting and composition, 4 to 5 dominant colors with exact hex codes, " +
                    "the best classic art style transfer match from the schema options, 3 practical AI edit recipes, " +
                    "a share-ready caption, and accessible alt text."
            )
        }

        val jsonString = runWithFallback(primaryVisionModel, fallbackVisionModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Vision analysis returned an empty response.")
        }

        val root = JSONObject(jsonString)
        val paletteJson = root.optJSONArray("colorPalette")
        val palette = buildList {
            if (paletteJson != null) {
                for (i in 0 until paletteJson.length()) {
                    val item = paletteJson.getJSONObject(i)
                    add(
                        PaletteColorInfo(
                            name = item.optString("name", "Tone"),
                            hex = item.optString("hex", "#FFB547")
                        )
                    )
                }
            }
        }

        val recipesJson = root.optJSONArray("editRecipes")
        val recipes = buildList {
            if (recipesJson != null) {
                for (i in 0 until recipesJson.length()) {
                    val item = recipesJson.getJSONObject(i)
                    add(
                        EditRecipe(
                            title = item.optString("title", "Studio Edit"),
                            instruction = item.optString("instruction", "")
                        )
                    )
                }
            }
        }.filter { it.instruction.isNotBlank() }

        return VisionAnalysisResult(
            subjectAndMood = root.optString("subjectAndMood"),
            lightingAndComposition = root.optString("lightingAndComposition"),
            colorPalette = palette,
            recommendedStyleName = root.optString("recommendedStyleName", ClassicArtStyles.all.first().name),
            recommendedStyleReason = root.optString("recommendedStyleReason"),
            editRecipes = recipes,
            caption = root.optString("caption"),
            altText = root.optString("altText")
        )
    }
}
