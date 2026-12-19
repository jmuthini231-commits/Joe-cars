package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.CloudCreation
import com.example.data.CreationTypes
import com.example.data.ImageStorageHelper
import com.example.data.PrismAiRepository
import com.example.data.StudioCloudRepository
import com.example.model.ArtStyle
import com.example.model.AvailableLanguages
import com.example.model.AvailableTones
import com.example.model.ClassicArtStyles
import com.example.model.ImageResultState
import com.example.model.ImageToolMode
import com.example.model.StudioAspectRatio
import com.example.model.StudioDestination
import com.example.model.StyleStrength
import com.example.model.TextEditAction
import com.example.model.TextResultState
import com.example.model.VisionResultState
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "PrismEditViewModel"
private const val STOP_TIMEOUT_MILLIS = 5_000L

sealed interface CloudHistoryUiState {
    data object Loading : CloudHistoryUiState
    data class Success(val items: List<CloudCreation>) : CloudHistoryUiState
    data class Error(val message: String) : CloudHistoryUiState
}

data class PrismUiState(
    val currentDestination: StudioDestination = StudioDestination.STUDIO,
    // Image Studio
    val imageMode: ImageToolMode = ImageToolMode.STYLE_TRANSFER,
    val sourceBitmap: Bitmap? = null,
    val selectedStyle: ArtStyle = ClassicArtStyles.all.first(),
    val styleStrength: StyleStrength = StyleStrength.BALANCED,
    val styleCustomNote: String = "",
    val editInstruction: String = "",
    val generatePrompt: String = "",
    val aspectRatio: StudioAspectRatio = StudioAspectRatio.SQUARE,
    val imageResult: ImageResultState = ImageResultState.Idle,
    val showComparison: Boolean = true,
    // Text Studio
    val textInput: String = "",
    val selectedTextAction: TextEditAction = TextEditAction.POLISH,
    val selectedTone: String = AvailableTones.first(),
    val selectedLanguage: String = AvailableLanguages.first(),
    val customTextInstruction: String = "",
    val textResult: TextResultState = TextResultState.Idle,
    // Vision Studio
    val visionBitmap: Bitmap? = null,
    val visionResult: VisionResultState = VisionResultState.Idle,
    // History Sheet & Snackbars
    val isHistorySheetOpen: Boolean = false,
    val statusMessage: String? = null
)

class PrismEditViewModel(
    private val appContext: Application,
    private val cloudRepository: StudioCloudRepository,
    private val currentUserId: String,
    userDisplayName: String
) : ViewModel() {

    private val aiRepository = PrismAiRepository()

    private val _uiState = MutableStateFlow(PrismUiState())
    val uiState: StateFlow<PrismUiState> = _uiState.asStateFlow()

    // Two-tier Flow error unwrapping for Firestore real-time snapshots
    val historyState: StateFlow<CloudHistoryUiState> = cloudRepository
        .observeCreations(currentUserId)
        .map<List<CloudCreation>, CloudHistoryUiState> { CloudHistoryUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing creations", rootError)
            emit(CloudHistoryUiState.Error(rootError.message ?: "Failed to sync cloud history."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = CloudHistoryUiState.Loading
        )

    private var elapsedTimerJob: Job? = null
    private var activeImageJob: Job? = null
    private var activeTextJob: Job? = null
    private var activeVisionJob: Job? = null

    init {
        viewModelScope.launch {
            val result = cloudRepository.ensureUserProfile(
                displayName = userDisplayName,
                defaultStyleId = ClassicArtStyles.all.first().id,
                defaultStrength = StyleStrength.BALANCED
            )
            result.getOrNull()?.let { profile ->
                val matchedStyle = profile.defaultStyleId?.let { ClassicArtStyles.findByIdOrName(it) }
                val matchedStrength = profile.defaultStrength?.let { raw ->
                    StyleStrength.entries.firstOrNull { it.name == raw }
                }
                _uiState.update { state ->
                    state.copy(
                        selectedStyle = matchedStyle ?: state.selectedStyle,
                        styleStrength = matchedStrength ?: state.styleStrength
                    )
                }
            }
        }
    }

    fun navigateTo(destination: StudioDestination) {
        _uiState.update { it.copy(currentDestination = destination) }
    }

    fun openStyleTransferWith(style: ArtStyle) {
        _uiState.update {
            it.copy(
                currentDestination = StudioDestination.IMAGE,
                imageMode = ImageToolMode.STYLE_TRANSFER,
                selectedStyle = style
            )
        }
        saveStylePreference(style.id, _uiState.value.styleStrength)
    }

    fun openImageStudio(mode: ImageToolMode) {
        _uiState.update {
            it.copy(
                currentDestination = StudioDestination.IMAGE,
                imageMode = mode
            )
        }
    }

    fun setImageMode(mode: ImageToolMode) {
        _uiState.update { it.copy(imageMode = mode) }
    }

    fun selectStyle(style: ArtStyle) {
        _uiState.update { it.copy(selectedStyle = style) }
        saveStylePreference(style.id, _uiState.value.styleStrength)
    }

    fun selectStrength(strength: StyleStrength) {
        _uiState.update { it.copy(styleStrength = strength) }
        saveStylePreference(_uiState.value.selectedStyle.id, strength)
    }

    private fun saveStylePreference(styleId: String, strength: StyleStrength) {
        viewModelScope.launch {
            cloudRepository.updateStylePreferences(styleId, strength)
        }
    }

    fun updateStyleCustomNote(value: String) {
        _uiState.update { it.copy(styleCustomNote = value) }
    }

    fun updateEditInstruction(value: String) {
        _uiState.update { it.copy(editInstruction = value) }
    }

    fun updateGeneratePrompt(value: String) {
        _uiState.update { it.copy(generatePrompt = value) }
    }

    fun selectAspectRatio(ratio: StudioAspectRatio) {
        _uiState.update { it.copy(aspectRatio = ratio) }
    }

    fun setShowComparison(show: Boolean) {
        _uiState.update { it.copy(showComparison = show) }
    }

    fun clearSourceImage() {
        _uiState.update {
            it.copy(
                sourceBitmap = null,
                imageResult = ImageResultState.Idle
            )
        }
    }

    fun loadImageFromUri(uri: Uri, forVision: Boolean = false) {
        viewModelScope.launch {
            val bitmap = ImageStorageHelper.decodeBitmapFromUri(appContext, uri)
            if (bitmap != null) {
                if (forVision) {
                    _uiState.update {
                        it.copy(
                            visionBitmap = bitmap,
                            visionResult = VisionResultState.Idle
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            sourceBitmap = bitmap,
                            imageResult = ImageResultState.Idle
                        )
                    }
                }
            } else {
                showStatus("Could not load selected image.")
            }
        }
    }

    fun loadSamplePhoto(forVision: Boolean = false) {
        viewModelScope.launch {
            val bitmap = ImageStorageHelper.decodeSampleDrawable(
                appContext,
                R.drawable.img_sample_lighthouse
            )
            if (bitmap != null) {
                if (forVision) {
                    _uiState.update {
                        it.copy(
                            visionBitmap = bitmap,
                            visionResult = VisionResultState.Idle
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            sourceBitmap = bitmap,
                            imageResult = ImageResultState.Idle
                        )
                    }
                }
            }
        }
    }

    fun useResultAsInput() {
        val currentResult = _uiState.value.imageResult
        if (currentResult is ImageResultState.Success) {
            _uiState.update {
                it.copy(
                    sourceBitmap = currentResult.resultBitmap,
                    imageResult = ImageResultState.Idle,
                    showComparison = true
                )
            }
            showStatus("Result loaded as your new input photo")
        }
    }

    fun runImageAction() {
        val snapshot = _uiState.value
        when (snapshot.imageMode) {
            ImageToolMode.STYLE_TRANSFER -> runStyleTransfer(snapshot)
            ImageToolMode.AI_EDIT -> runPhotoEdit(snapshot)
            ImageToolMode.GENERATE -> runGenerateImage(snapshot)
        }
    }

    private fun startImageTimer(statusMessage: String) {
        elapsedTimerJob?.cancel()
        _uiState.update {
            it.copy(imageResult = ImageResultState.Loading(statusMessage, elapsedSeconds = 0))
        }
        elapsedTimerJob = viewModelScope.launch {
            var seconds = 0
            while (isActive) {
                delay(1_000L)
                seconds += 1
                _uiState.update { state ->
                    if (state.imageResult is ImageResultState.Loading) {
                        state.copy(
                            imageResult = ImageResultState.Loading(
                                statusMessage = statusMessage,
                                elapsedSeconds = seconds
                            )
                        )
                    } else {
                        state
                    }
                }
            }
        }
    }

    private fun stopImageTimer() {
        elapsedTimerJob?.cancel()
        elapsedTimerJob = null
    }

    private fun runStyleTransfer(snapshot: PrismUiState) {
        val input = snapshot.sourceBitmap
        if (input == null) {
            _uiState.update {
                it.copy(
                    imageResult = ImageResultState.Error(
                        "Upload a photo or tap 'Use Sample' before applying a classic art style."
                    )
                )
            }
            return
        }

        activeImageJob?.cancel()
        activeImageJob = viewModelScope.launch {
            val style = snapshot.selectedStyle
            val strength = snapshot.styleStrength
            val note = snapshot.styleCustomNote
            startImageTimer("Painting in ${style.name} style…")
            try {
                val resultBitmap = aiRepository.applyStyleTransfer(
                    inputBitmap = input,
                    style = style,
                    strength = strength,
                    customNote = note
                )
                stopImageTimer()
                val savedId = persistImageCreation(
                    type = CreationTypes.STYLE_TRANSFER,
                    title = "${style.name} Style",
                    prompt = note.ifBlank { "${strength.label} ${style.name} style transfer" },
                    styleName = style.name,
                    bitmap = resultBitmap
                )
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Success(
                            resultBitmap = resultBitmap,
                            sourceBitmap = input,
                            summaryLabel = "${style.name} · ${strength.label}",
                            styleName = style.name,
                            savedRecordId = savedId
                        ),
                        showComparison = true
                    )
                }
            } catch (e: TimeoutCancellationException) {
                stopImageTimer()
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Error(
                            "Style transfer timed out after 60 seconds. Please retry."
                        )
                    )
                }
            } catch (e: QuotaExceededException) {
                stopImageTimer()
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Error(
                            "Rate limit or quota reached. Please try again shortly."
                        )
                    )
                }
            } catch (e: CancellationException) {
                stopImageTimer()
                throw e
            } catch (e: Exception) {
                stopImageTimer()
                Log.e(TAG, "Style transfer failed", e)
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Error(
                            e.localizedMessage ?: "Style transfer failed. Check your connection and try again."
                        )
                    )
                }
            }
        }
    }

    private fun runPhotoEdit(snapshot: PrismUiState) {
        val input = snapshot.sourceBitmap
        val instruction = snapshot.editInstruction.trim()
        if (input == null) {
            _uiState.update {
                it.copy(
                    imageResult = ImageResultState.Error(
                        "Upload a photo or tap 'Use Sample' before running an AI edit."
                    )
                )
            }
            return
        }
        if (instruction.isEmpty()) {
            _uiState.update {
                it.copy(
                    imageResult = ImageResultState.Error(
                        "Describe the edit you'd like to make or pick a quick preset."
                    )
                )
            }
            return
        }

        activeImageJob?.cancel()
        activeImageJob = viewModelScope.launch {
            startImageTimer("Applying AI photo edit…")
            try {
                val resultBitmap = aiRepository.editImage(input, instruction)
                stopImageTimer()
                val savedId = persistImageCreation(
                    type = CreationTypes.AI_EDIT,
                    title = instruction.take(36),
                    prompt = instruction,
                    styleName = null,
                    bitmap = resultBitmap
                )
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Success(
                            resultBitmap = resultBitmap,
                            sourceBitmap = input,
                            summaryLabel = "AI Edit",
                            savedRecordId = savedId
                        ),
                        showComparison = true
                    )
                }
            } catch (e: TimeoutCancellationException) {
                stopImageTimer()
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Error(
                            "Photo edit timed out after 60 seconds. Please retry."
                        )
                    )
                }
            } catch (e: QuotaExceededException) {
                stopImageTimer()
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Error(
                            "Rate limit or quota reached. Please try again shortly."
                        )
                    )
                }
            } catch (e: CancellationException) {
                stopImageTimer()
                throw e
            } catch (e: Exception) {
                stopImageTimer()
                Log.e(TAG, "Photo edit failed", e)
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Error(
                            e.localizedMessage ?: "Photo edit failed."
                        )
                    )
                }
            }
        }
    }

    private fun runGenerateImage(snapshot: PrismUiState) {
        val prompt = snapshot.generatePrompt.trim()
        if (prompt.isEmpty()) {
            _uiState.update {
                it.copy(
                    imageResult = ImageResultState.Error("Enter a creative prompt to generate artwork.")
                )
            }
            return
        }

        activeImageJob?.cancel()
        activeImageJob = viewModelScope.launch {
            startImageTimer("Synthesizing ${snapshot.aspectRatio.label} artwork…")
            try {
                val resultBitmap = aiRepository.generateImage(prompt, snapshot.aspectRatio)
                stopImageTimer()
                val savedId = persistImageCreation(
                    type = CreationTypes.IMAGE_GEN,
                    title = prompt.take(36),
                    prompt = prompt,
                    styleName = snapshot.aspectRatio.label,
                    bitmap = resultBitmap
                )
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Success(
                            resultBitmap = resultBitmap,
                            sourceBitmap = null,
                            summaryLabel = "Generated · ${snapshot.aspectRatio.label}",
                            savedRecordId = savedId
                        ),
                        showComparison = false
                    )
                }
            } catch (e: TimeoutCancellationException) {
                stopImageTimer()
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Error(
                            "Image generation timed out after 60 seconds. Please retry."
                        )
                    )
                }
            } catch (e: QuotaExceededException) {
                stopImageTimer()
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Error(
                            "Rate limit or quota reached. Please try again shortly."
                        )
                    )
                }
            } catch (e: CancellationException) {
                stopImageTimer()
                throw e
            } catch (e: Exception) {
                stopImageTimer()
                Log.e(TAG, "Image generation failed", e)
                _uiState.update {
                    it.copy(
                        imageResult = ImageResultState.Error(
                            e.localizedMessage ?: "Image generation failed."
                        )
                    )
                }
            }
        }
    }

    private suspend fun persistImageCreation(
        type: String,
        title: String,
        prompt: String,
        styleName: String?,
        bitmap: Bitmap
    ): String? {
        val localFileName = ImageStorageHelper.saveHistoryImage(appContext, bitmap)
        val result = cloudRepository.addCreation(
            type = type,
            title = title,
            prompt = prompt,
            styleName = styleName,
            localFileName = localFileName
        )
        return result.onFailure {
            showStatus("Saved on device; cloud sync failed.")
        }.getOrNull()
    }

    fun saveCurrentImageToGallery() {
        val result = _uiState.value.imageResult
        if (result !is ImageResultState.Success) return
        viewModelScope.launch {
            val ok = ImageStorageHelper.saveToGallery(appContext, result.resultBitmap)
            showStatus(
                if (ok) appContext.getString(R.string.toast_saved_gallery)
                else appContext.getString(R.string.toast_save_failed)
            )
        }
    }

    // Text Studio Actions
    fun updateTextInput(value: String) {
        _uiState.update { it.copy(textInput = value) }
    }

    fun selectTextAction(action: TextEditAction) {
        _uiState.update { it.copy(selectedTextAction = action) }
    }

    fun selectTone(tone: String) {
        _uiState.update { it.copy(selectedTone = tone) }
    }

    fun selectLanguage(language: String) {
        _uiState.update { it.copy(selectedLanguage = language) }
    }

    fun updateCustomTextInstruction(value: String) {
        _uiState.update { it.copy(customTextInstruction = value) }
    }

    fun clearTextStudio() {
        activeTextJob?.cancel()
        _uiState.update {
            it.copy(
                textInput = "",
                customTextInstruction = "",
                textResult = TextResultState.Idle
            )
        }
    }

    fun replaceInputWithResult() {
        val result = _uiState.value.textResult
        if (result is TextResultState.Success) {
            _uiState.update {
                it.copy(
                    textInput = result.text,
                    textResult = TextResultState.Idle
                )
            }
            showStatus("Loaded edited result back into draft")
        }
    }

    fun runTextEdit() {
        val snapshot = _uiState.value
        val source = snapshot.textInput.trim()
        if (source.isEmpty()) {
            _uiState.update {
                it.copy(textResult = TextResultState.Error("Enter or paste some text to edit first."))
            }
            return
        }

        val label = when {
            snapshot.customTextInstruction.isNotBlank() -> "Custom Edit"
            snapshot.selectedTextAction == TextEditAction.TONE -> "${snapshot.selectedTone} Tone"
            snapshot.selectedTextAction == TextEditAction.TRANSLATE -> "Translated · ${snapshot.selectedLanguage}"
            else -> snapshot.selectedTextAction.label
        }

        activeTextJob?.cancel()
        activeTextJob = viewModelScope.launch {
            _uiState.update { it.copy(textResult = TextResultState.Loading) }
            try {
                val fullText = aiRepository.streamTextEdit(
                    sourceText = source,
                    action = snapshot.selectedTextAction,
                    tone = snapshot.selectedTone,
                    language = snapshot.selectedLanguage,
                    customInstruction = snapshot.customTextInstruction,
                    onChunk = { accumulated ->
                        _uiState.update { it.copy(textResult = TextResultState.Streaming(accumulated)) }
                    }
                )
                if (fullText.isNotBlank()) {
                    _uiState.update {
                        it.copy(textResult = TextResultState.Success(fullText, label))
                    }
                    cloudRepository.addCreation(
                        type = CreationTypes.TEXT_EDIT,
                        title = label,
                        prompt = snapshot.customTextInstruction.ifBlank { source.take(80) },
                        textContent = fullText
                    ).onFailure {
                        showStatus("Edited text could not be synced to cloud.")
                    }
                } else {
                    _uiState.update {
                        it.copy(textResult = TextResultState.Error("Model returned an empty edit. Please try again."))
                    }
                }
            } catch (e: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(textResult = TextResultState.Error("Text edit timed out. Please try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Text editing failed", e)
                _uiState.update {
                    it.copy(
                        textResult = TextResultState.Error(
                            e.localizedMessage ?: "Text editing failed."
                        )
                    )
                }
            }
        }
    }

    // Vision Lab Actions
    fun clearVisionPhoto() {
        activeVisionJob?.cancel()
        _uiState.update {
            it.copy(
                visionBitmap = null,
                visionResult = VisionResultState.Idle
            )
        }
    }

    fun analyzeVisionPhoto() {
        val bitmap = _uiState.value.visionBitmap
        if (bitmap == null) {
            _uiState.update {
                it.copy(
                    visionResult = VisionResultState.Error("Upload a photo or tap 'Use Sample' to analyze it.")
                )
            }
            return
        }

        activeVisionJob?.cancel()
        activeVisionJob = viewModelScope.launch {
            _uiState.update { it.copy(visionResult = VisionResultState.Loading) }
            try {
                val analysis = aiRepository.analyzeImage(bitmap)
                _uiState.update { it.copy(visionResult = VisionResultState.Success(analysis)) }
            } catch (e: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(
                        visionResult = VisionResultState.Error("Photo analysis timed out. Please try again.")
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vision analysis failed", e)
                _uiState.update {
                    it.copy(
                        visionResult = VisionResultState.Error(
                            e.localizedMessage ?: "Vision analysis failed."
                        )
                    )
                }
            }
        }
    }

    fun launchStyleTransferFromVision(styleName: String) {
        val currentBitmap = _uiState.value.visionBitmap ?: return
        val matchedStyle = ClassicArtStyles.findByIdOrName(styleName) ?: ClassicArtStyles.all.first()
        _uiState.update {
            it.copy(
                currentDestination = StudioDestination.IMAGE,
                imageMode = ImageToolMode.STYLE_TRANSFER,
                sourceBitmap = currentBitmap,
                selectedStyle = matchedStyle,
                imageResult = ImageResultState.Idle
            )
        }
    }

    fun launchEditRecipeFromVision(instruction: String) {
        val currentBitmap = _uiState.value.visionBitmap ?: return
        _uiState.update {
            it.copy(
                currentDestination = StudioDestination.IMAGE,
                imageMode = ImageToolMode.AI_EDIT,
                sourceBitmap = currentBitmap,
                editInstruction = instruction,
                imageResult = ImageResultState.Idle
            )
        }
    }

    // Cloud History Sheet
    fun setHistorySheetOpen(open: Boolean) {
        _uiState.update { it.copy(isHistorySheetOpen = open) }
    }

    fun toggleFavorite(creation: CloudCreation) {
        viewModelScope.launch {
            cloudRepository.toggleFavorite(creation.id, !creation.favorite).onFailure {
                showStatus("Could not update favorite status.")
            }
        }
    }

    fun reopenHistoryItem(creation: CloudCreation) {
        viewModelScope.launch {
            if (creation.type == CreationTypes.TEXT_EDIT && !creation.textContent.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        isHistorySheetOpen = false,
                        currentDestination = StudioDestination.TEXT,
                        textInput = creation.textContent,
                        textResult = TextResultState.Idle
                    )
                }
            } else if (!creation.localFileName.isNullOrBlank()) {
                val bitmap = ImageStorageHelper.loadHistoryImage(appContext, creation.localFileName)
                if (bitmap != null) {
                    val mode = when (creation.type) {
                        CreationTypes.STYLE_TRANSFER -> ImageToolMode.STYLE_TRANSFER
                        CreationTypes.AI_EDIT -> ImageToolMode.AI_EDIT
                        else -> ImageToolMode.GENERATE
                    }
                    _uiState.update {
                        it.copy(
                            isHistorySheetOpen = false,
                            currentDestination = StudioDestination.IMAGE,
                            imageMode = mode,
                            sourceBitmap = bitmap,
                            imageResult = ImageResultState.Success(
                                resultBitmap = bitmap,
                                sourceBitmap = null,
                                summaryLabel = creation.title,
                                styleName = creation.styleName,
                                savedRecordId = creation.id
                            ),
                            showComparison = false
                        )
                    }
                } else {
                    // Metadata synced from another device without local JPEG cache: preload prompt!
                    val mode = when (creation.type) {
                        CreationTypes.STYLE_TRANSFER -> ImageToolMode.STYLE_TRANSFER
                        CreationTypes.AI_EDIT -> ImageToolMode.AI_EDIT
                        else -> ImageToolMode.GENERATE
                    }
                    _uiState.update {
                        it.copy(
                            isHistorySheetOpen = false,
                            currentDestination = StudioDestination.IMAGE,
                            imageMode = mode,
                            editInstruction = if (mode == ImageToolMode.AI_EDIT) creation.prompt else it.editInstruction,
                            generatePrompt = if (mode == ImageToolMode.GENERATE) creation.prompt else it.generatePrompt,
                            styleCustomNote = if (mode == ImageToolMode.STYLE_TRANSFER) creation.prompt else it.styleCustomNote,
                            selectedStyle = creation.styleName?.let { name -> ClassicArtStyles.findByIdOrName(name) } ?: it.selectedStyle
                        )
                    }
                    showStatus("Loaded synced recipe prompt into studio")
                }
            } else {
                showStatus("Creation recipe loaded from cloud")
            }
        }
    }

    fun deleteHistoryItem(creation: CloudCreation) {
        viewModelScope.launch {
            ImageStorageHelper.deleteHistoryImage(appContext, creation.localFileName)
            cloudRepository.deleteCreation(creation.id).onFailure {
                showStatus("Could not delete cloud record.")
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            ImageStorageHelper.clearAllHistoryImages(appContext)
            cloudRepository.clearAllCreations()
                .onSuccess { showStatus("Cloud creation history cleared") }
                .onFailure { showStatus("Could not clear cloud history.") }
        }
    }

    fun showStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        stopImageTimer()
    }
}
