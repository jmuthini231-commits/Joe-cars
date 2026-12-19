package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ImageStorageHelper
import com.example.model.ArtStyle
import com.example.model.ClassicArtStyles
import com.example.model.ImageResultState
import com.example.model.ImageToolMode
import com.example.model.StudioAspectRatio
import com.example.model.StyleStrength
import com.example.ui.PrismUiState
import com.example.ui.components.ArtStyleCard
import com.example.ui.components.BeforeAfterComparisonView
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.PrismSynthesisLoader
import com.example.ui.components.StudioPillBadge
import kotlinx.coroutines.launch

private val QuickEditPresets = listOf(
    "Transform lighting into warm golden hour",
    "Replace the sky with dramatic twilight clouds",
    "Add gentle atmospheric fog and cinematic depth",
    "Convert to moody black-and-white fine art photography",
    "Apply subtle vintage 35mm film grain and warm highlights",
    "Add delicate falling snow across the scene"
)

private val StarterGeneratePrompts = listOf(
    "Minimalist brutalist concrete library bathed in warm golden afternoon shafts",
    "Botanical conservatory filled with luminous teal glass and tropical ferns",
    "Moody espresso bar in Tokyo at midnight with warm amber rain reflections"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageStudioScreen(
    uiState: PrismUiState,
    onModeSelected: (ImageToolMode) -> Unit,
    onPhotoPicked: (android.net.Uri) -> Unit,
    onUseSample: () -> Unit,
    onClearPhoto: () -> Unit,
    onSelectStyle: (ArtStyle) -> Unit,
    onSelectStrength: (StyleStrength) -> Unit,
    onCustomNoteChanged: (String) -> Unit,
    onEditInstructionChanged: (String) -> Unit,
    onGeneratePromptChanged: (String) -> Unit,
    onSelectAspectRatio: (StudioAspectRatio) -> Unit,
    onToggleComparison: (Boolean) -> Unit,
    onRunAction: () -> Unit,
    onSaveToGallery: () -> Unit,
    onUseResultAsInput: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPhotoPicked(uri)
    }

    val isLoading = uiState.imageResult is ImageResultState.Loading

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 3-way Studio Mode Segmented Control
        item {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_mode_selector")
            ) {
                ImageToolMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = uiState.imageMode == mode,
                        onClick = { onModeSelected(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = ImageToolMode.entries.size
                        ),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            activeContentColor = MaterialTheme.colorScheme.primary,
                            inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            activeBorderColor = MaterialTheme.colorScheme.primary,
                            inactiveBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.testTag("mode_tab_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Main Interactive Canvas (Result / Compare / Loading / Source / Empty Picker)
        item {
            when (val result = uiState.imageResult) {
                is ImageResultState.Loading -> {
                    PrismSynthesisLoader(
                        statusMessage = result.statusMessage,
                        elapsedSeconds = result.elapsedSeconds
                    )
                }

                is ImageResultState.Success -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (result.sourceBitmap != null && uiState.showComparison) {
                            BeforeAfterComparisonView(
                                beforeBitmap = result.sourceBitmap,
                                afterBitmap = result.resultBitmap
                            )
                        } else {
                            val resultBitmap = remember(result.resultBitmap) {
                                result.resultBitmap.asImageBitmap()
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(4f / 3f)
                                    .clip(MaterialTheme.shapes.large)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline,
                                        MaterialTheme.shapes.large
                                    )
                            ) {
                                Image(
                                    bitmap = resultBitmap,
                                    contentDescription = result.summaryLabel,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                                StudioPillBadge(
                                    text = result.summaryLabel,
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(12.dp)
                                )
                            }
                        }

                        // Result Action Bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (result.sourceBitmap != null) {
                                FilterChip(
                                    selected = uiState.showComparison,
                                    onClick = { onToggleComparison(!uiState.showComparison) },
                                    label = {
                                        Text(
                                            if (uiState.showComparison) stringResource(R.string.toggle_compare)
                                            else stringResource(R.string.toggle_result)
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Compare,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.secondary,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.secondary
                                    ),
                                    modifier = Modifier.testTag("toggle_compare_chip")
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            OutlinedButton(
                                onClick = onUseResultAsInput,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("use_result_as_input_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Replay,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.btn_use_as_input))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onSaveToGallery,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_gallery_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.btn_save_gallery))
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val shareIntent = ImageStorageHelper.createShareIntent(
                                            context = context,
                                            bitmap = result.resultBitmap,
                                            title = "Created with PrismEdit · ${result.summaryLabel}"
                                        )
                                        if (shareIntent != null) {
                                            context.startActivity(
                                                android.content.Intent.createChooser(shareIntent, "Share artwork")
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_image_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.btn_share))
                            }
                        }
                    }
                }

                else -> {
                    if (uiState.imageMode != ImageToolMode.GENERATE) {
                        SourcePhotoCanvas(
                            bitmap = uiState.sourceBitmap,
                            onPickPhoto = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onUseSample = onUseSample,
                            onClear = onClearPhoto
                        )
                    }
                }
            }
        }

        // Inline Transparent Error Card (no silent mocks)
        if (uiState.imageResult is ImageResultState.Error) {
            item {
                ErrorBannerCard(
                    message = uiState.imageResult.message,
                    onRetry = onRunAction
                )
            }
        }

        // Re-pick photo bar visible after success in edit/style mode
        if (uiState.imageResult is ImageResultState.Success && uiState.imageMode != ImageToolMode.GENERATE) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Photo")
                    }
                    OutlinedButton(
                        onClick = onUseSample,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.btn_use_sample))
                    }
                }
            }
        }

        // Mode-Specific Controls
        when (uiState.imageMode) {
            ImageToolMode.STYLE_TRANSFER -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.label_select_style),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            StudioPillBadge(
                                text = uiState.selectedStyle.era,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(ClassicArtStyles.all, key = { it.id }) { style ->
                                ArtStyleCard(
                                    style = style,
                                    selected = style.id == uiState.selectedStyle.id,
                                    onClick = { onSelectStyle(style) }
                                )
                            }
                        }

                        // Active style description card with live swatches
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    MaterialTheme.shapes.medium
                                )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = uiState.selectedStyle.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        uiState.selectedStyle.swatchColors.forEach { swatch ->
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(swatch)
                                                    .border(0.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = uiState.selectedStyle.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Style Strength Chips
                        Text(
                            text = stringResource(R.string.label_style_strength),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StyleStrength.entries.forEach { strength ->
                                FilterChip(
                                    selected = uiState.styleStrength == strength,
                                    onClick = { onSelectStrength(strength) },
                                    label = { Text(strength.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("strength_${strength.name.lowercase()}")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = uiState.styleCustomNote,
                            onValueChange = onCustomNoteChanged,
                            label = { Text(stringResource(R.string.label_custom_note)) },
                            placeholder = { Text(stringResource(R.string.hint_custom_note)) },
                            singleLine = true,
                            colors = studioTextFieldColors(),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("style_custom_note_input")
                        )
                    }
                }
            }

            ImageToolMode.AI_EDIT -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = uiState.editInstruction,
                            onValueChange = onEditInstructionChanged,
                            label = { Text("Edit Instruction") },
                            placeholder = { Text(stringResource(R.string.hint_edit_instruction)) },
                            minLines = 3,
                            maxLines = 5,
                            colors = studioTextFieldColors(),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_instruction_input")
                        )

                        Text(
                            text = "Quick Presets",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QuickEditPresets.forEach { preset ->
                                AssistChip(
                                    onClick = { onEditInstructionChanged(preset) },
                                    label = {
                                        Text(
                                            preset.removePrefix("Transform ").removePrefix("Replace ")
                                                .removePrefix("Add ").removePrefix("Convert to ")
                                                .removePrefix("Apply subtle ").replaceFirstChar { it.uppercase() }
                                                .take(26)
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        labelColor = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                        }
                    }
                }
            }

            ImageToolMode.GENERATE -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = uiState.generatePrompt,
                            onValueChange = onGeneratePromptChanged,
                            label = { Text("Creative Prompt") },
                            placeholder = { Text(stringResource(R.string.hint_generate_prompt)) },
                            minLines = 3,
                            maxLines = 5,
                            colors = studioTextFieldColors(),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("generate_prompt_input")
                        )

                        Text(
                            text = stringResource(R.string.label_aspect_ratio),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(StudioAspectRatio.entries) { ratio ->
                                FilterChip(
                                    selected = uiState.aspectRatio == ratio,
                                    onClick = { onSelectAspectRatio(ratio) },
                                    label = { Text(ratio.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("aspect_ratio_${ratio.name.lowercase()}")
                                )
                            }
                        }

                        Text(
                            text = "Starter Ideas",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        StarterGeneratePrompts.forEach { idea ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                onClick = { onGeneratePromptChanged(idea) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        MaterialTheme.shapes.small
                                    )
                            ) {
                                Text(
                                    text = idea,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Primary CTA Button
        item {
            val buttonLabel = when (uiState.imageMode) {
                ImageToolMode.STYLE_TRANSFER -> stringResource(R.string.btn_apply_style)
                ImageToolMode.AI_EDIT -> stringResource(R.string.btn_run_edit)
                ImageToolMode.GENERATE -> stringResource(R.string.btn_generate_image)
            }
            val buttonIcon = when (uiState.imageMode) {
                ImageToolMode.STYLE_TRANSFER -> Icons.Default.Palette
                ImageToolMode.AI_EDIT -> Icons.Default.AutoFixHigh
                ImageToolMode.GENERATE -> Icons.Default.AutoAwesome
            }

            Button(
                onClick = onRunAction,
                enabled = !isLoading,
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(vertical = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("run_image_action_button")
            ) {
                Icon(
                    imageVector = buttonIcon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isLoading) "Rendering…" else buttonLabel,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SourcePhotoCanvas(
    bitmap: android.graphics.Bitmap?,
    onPickPhoto: () -> Unit,
    onUseSample: () -> Unit,
    onClear: () -> Unit
) {
    AnimatedVisibility(visible = true) {
        if (bitmap != null) {
            val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline,
                        MaterialTheme.shapes.large
                    )
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Uploaded source photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                ) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.testTag("clear_source_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.btn_clear_photo),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                OutlinedButton(
                    onClick = onPickPhoto,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.6f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .testTag("replace_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Change Photo")
                }
            }
        } else {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline,
                        MaterialTheme.shapes.large
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Choose a photo to transform",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Private Android Photo Picker · Zero storage permissions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onPickPhoto,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("upload_photo_button")
                        ) {
                            Text(stringResource(R.string.btn_pick_photo))
                        }
                        OutlinedButton(
                            onClick = onUseSample,
                            modifier = Modifier.testTag("use_sample_photo_button")
                        ) {
                            Text(stringResource(R.string.btn_use_sample))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun studioTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
)
