package com.example.model

import android.graphics.Bitmap
import com.google.firebase.ai.type.AspectRatio

enum class StudioDestination(val route: String) {
    STUDIO("studio"),
    IMAGE("image"),
    TEXT("text"),
    VISION("vision"),
    GAME("game")
}

enum class ImageToolMode(val label: String) {
    STYLE_TRANSFER("Style Transfer"),
    AI_EDIT("AI Edit"),
    GENERATE("Generate")
}

enum class StudioAspectRatio(
    val label: String,
    val sdkRatio: AspectRatio
) {
    SQUARE("1:1", AspectRatio.SQUARE_1x1),
    LANDSCAPE("16:9", AspectRatio.LANDSCAPE_16x9),
    CLASSIC("4:3", AspectRatio.LANDSCAPE_4x3),
    PORTRAIT("3:4", AspectRatio.PORTRAIT_3x4),
    VERTICAL("9:16", AspectRatio.PORTRAIT_9x16)
}

enum class TextEditAction(
    val label: String,
    val systemHint: String
) {
    POLISH("Polish", "Polish clarity, flow, and word choice while preserving the original meaning and voice."),
    REWRITE("Rewrite", "Rewrite this freshly to be more engaging, vivid, and memorable while keeping all core facts."),
    GRAMMAR("Fix Grammar", "Correct all grammar, spelling, punctuation, and awkward phrasing with minimal stylistic change."),
    SHORTEN("Tighten", "Condense concisely to around 40-50% of the length, cutting filler while keeping every essential point."),
    EXPAND("Expand", "Expand thoughtfully with richer detail, concrete structure, and smooth transitions."),
    SUMMARIZE("Bullet Summary", "Distill the key takeaways into clean, scannable bullet points with concise wording."),
    TONE("Shift Tone", "Rewrite the text seamlessly in the requested tone while preserving the core message."),
    TRANSLATE("Translate", "Translate accurately and naturally into the requested language, preserving idiom and tone.")
}

val AvailableTones = listOf("Professional", "Warm & Friendly", "Bold & Editorial", "Concise", "Poetic", "Academic")
val AvailableLanguages = listOf("Spanish", "French", "Japanese", "German", "Swahili", "Hindi", "Italian")

sealed interface ImageResultState {
    data object Idle : ImageResultState
    data class Loading(val statusMessage: String, val elapsedSeconds: Int = 0) : ImageResultState
    data class Success(
        val resultBitmap: Bitmap,
        val sourceBitmap: Bitmap?,
        val summaryLabel: String,
        val styleName: String? = null,
        val savedRecordId: String? = null
    ) : ImageResultState
    data class Error(val message: String) : ImageResultState
}

sealed interface TextResultState {
    data object Idle : TextResultState
    data object Loading : TextResultState
    data class Streaming(val text: String) : TextResultState
    data class Success(val text: String, val actionLabel: String) : TextResultState
    data class Error(val message: String) : TextResultState
}

data class PaletteColorInfo(
    val name: String,
    val hex: String
)

data class EditRecipe(
    val title: String,
    val instruction: String
)

data class VisionAnalysisResult(
    val subjectAndMood: String,
    val lightingAndComposition: String,
    val colorPalette: List<PaletteColorInfo>,
    val recommendedStyleName: String,
    val recommendedStyleReason: String,
    val editRecipes: List<EditRecipe>,
    val caption: String,
    val altText: String
)

sealed interface VisionResultState {
    data object Idle : VisionResultState
    data object Loading : VisionResultState
    data class Success(val analysis: VisionAnalysisResult) : VisionResultState
    data class Error(val message: String) : VisionResultState
}

data class PendingStudioNavigation(
    val target: StudioDestination,
    val imageMode: ImageToolMode? = null,
    val styleId: String? = null,
    val editInstruction: String? = null,
    val sourceBitmap: Bitmap? = null,
    val textDraft: String? = null
)
