package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.authStateFlow
import com.example.core.configureAppCheck
import com.example.core.signOutUser
import com.example.data.StudioCloudRepository
import com.example.model.StudioDestination
import com.example.ui.CloudHistoryUiState
import com.example.ui.PrismEditViewModel
import com.example.ui.game.CarGameScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HistoryBottomSheet
import com.example.ui.screens.ImageStudioScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.screens.TextStudioScreen
import com.example.ui.screens.VisionStudioScreen
import com.example.ui.theme.PrismEditTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            PrismEditTheme {
                PrismEditRoot()
            }
        }
    }
}

private data class NavTabItem(
    val destination: StudioDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NavTabs = listOf(
    NavTabItem(
        destination = StudioDestination.STUDIO,
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome
    ),
    NavTabItem(
        destination = StudioDestination.IMAGE,
        labelRes = R.string.nav_image,
        selectedIcon = Icons.Filled.Palette,
        unselectedIcon = Icons.Outlined.Palette
    ),
    NavTabItem(
        destination = StudioDestination.TEXT,
        labelRes = R.string.nav_text,
        selectedIcon = Icons.Filled.EditNote,
        unselectedIcon = Icons.Outlined.EditNote
    ),
    NavTabItem(
        destination = StudioDestination.VISION,
        labelRes = R.string.nav_vision,
        selectedIcon = Icons.Filled.Visibility,
        unselectedIcon = Icons.Outlined.Visibility
    ),
    NavTabItem(
        destination = StudioDestination.GAME,
        labelRes = R.string.nav_game,
        selectedIcon = Icons.Filled.DirectionsCar,
        unselectedIcon = Icons.Outlined.DirectionsCar
    )
)

@Composable
private fun PrismEditRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            PrismEditApp(
                currentUserId = user.uid,
                userDisplayName = user.displayName.orEmpty().ifBlank {
                    user.email?.substringBefore("@").orEmpty().ifBlank { "Creator" }
                },
                userEmail = user.email.orEmpty()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrismEditApp(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String
) {
    val viewModel: PrismEditViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                PrismEditViewModel(
                    appContext = app,
                    cloudRepository = StudioCloudRepository(db),
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName
                )
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var accountMenuOpen by remember { mutableStateOf(false) }

    val historyItems = when (val state = historyState) {
        is CloudHistoryUiState.Success -> state.items
        else -> emptyList()
    }
    val historyError = (historyState as? CloudHistoryUiState.Error)?.message

    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeStatusMessage()
        }
    }

    // Back handler on secondary tabs returns cleanly to Studio Home
    BackHandler(enabled = uiState.currentDestination != StudioDestination.STUDIO) {
        viewModel.navigateTo(StudioDestination.STUDIO)
    }

    val isGameScreen = uiState.currentDestination == StudioDestination.GAME
    val topTitle = when (uiState.currentDestination) {
        StudioDestination.STUDIO -> stringResource(R.string.app_name)
        StudioDestination.IMAGE -> uiState.imageMode.label
        StudioDestination.TEXT -> stringResource(R.string.tool_text)
        StudioDestination.VISION -> stringResource(R.string.tool_vision)
        StudioDestination.GAME -> stringResource(R.string.tool_car_game)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isGameScreen) TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.tertiary,
                                                MaterialTheme.colorScheme.secondary
                                            )
                                        )
                                    )
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = topTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.setHistorySheetOpen(true) },
                            modifier = Modifier.testTag("open_history_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (historyItems.isNotEmpty()) {
                                        Badge(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ) {
                                            Text(
                                                text = if (historyItems.size > 9) "9+" else historyItems.size.toString(),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = stringResource(R.string.cd_open_history),
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { accountMenuOpen = true },
                                modifier = Modifier.testTag("account_menu_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = userDisplayName.firstOrNull()?.uppercaseChar()?.toString() ?: "C",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            DropdownMenu(
                                expanded = accountMenuOpen,
                                onDismissRequest = { accountMenuOpen = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (userEmail.isNotBlank()) "$userDisplayName\n$userEmail" else userDisplayName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    onClick = {},
                                    enabled = false
                                )
                                DropdownMenuItem(
                                    text = { Text("Sign Out") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Logout,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        accountMenuOpen = false
                                        signOutUser(credentialManager, scope)
                                    },
                                    modifier = Modifier.testTag("sign_out_menu_item")
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (!isExpanded) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        windowInsets = WindowInsets.navigationBars,
                        tonalElevation = 0.dp
                    ) {
                        NavTabs.forEach { tab ->
                            val selected = uiState.currentDestination == tab.destination
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(tab.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.destination.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpanded) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        NavTabs.forEach { tab ->
                            val selected = uiState.currentDestination == tab.destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(tab.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(Color.Transparent),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Crossfade(
                        targetState = uiState.currentDestination,
                        animationSpec = tween(durationMillis = 180),
                        label = "studio_tab_transition",
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                    ) { destination ->
                        when (destination) {
                            StudioDestination.STUDIO -> StudioHomeScreen(
                                recentCreations = historyItems,
                                onOpenStyleTransfer = viewModel::openStyleTransferWith,
                                onOpenImageMode = viewModel::openImageStudio,
                                onNavigate = viewModel::navigateTo,
                                onOpenHistoryItem = viewModel::reopenHistoryItem,
                                onOpenHistorySheet = { viewModel.setHistorySheetOpen(true) }
                            )

                            StudioDestination.IMAGE -> ImageStudioScreen(
                                uiState = uiState,
                                onModeSelected = viewModel::setImageMode,
                                onPhotoPicked = { uri -> viewModel.loadImageFromUri(uri, forVision = false) },
                                onUseSample = { viewModel.loadSamplePhoto(forVision = false) },
                                onClearPhoto = viewModel::clearSourceImage,
                                onSelectStyle = viewModel::selectStyle,
                                onSelectStrength = viewModel::selectStrength,
                                onCustomNoteChanged = viewModel::updateStyleCustomNote,
                                onEditInstructionChanged = viewModel::updateEditInstruction,
                                onGeneratePromptChanged = viewModel::updateGeneratePrompt,
                                onSelectAspectRatio = viewModel::selectAspectRatio,
                                onToggleComparison = viewModel::setShowComparison,
                                onRunAction = viewModel::runImageAction,
                                onSaveToGallery = viewModel::saveCurrentImageToGallery,
                                onUseResultAsInput = viewModel::useResultAsInput
                            )

                            StudioDestination.TEXT -> TextStudioScreen(
                                uiState = uiState,
                                onTextChanged = viewModel::updateTextInput,
                                onActionSelected = viewModel::selectTextAction,
                                onToneSelected = viewModel::selectTone,
                                onLanguageSelected = viewModel::selectLanguage,
                                onCustomInstructionChanged = viewModel::updateCustomTextInstruction,
                                onClear = viewModel::clearTextStudio,
                                onRunEdit = viewModel::runTextEdit,
                                onReplaceInput = viewModel::replaceInputWithResult,
                                onShowStatus = viewModel::showStatus
                            )

                            StudioDestination.VISION -> VisionStudioScreen(
                                uiState = uiState,
                                onPhotoPicked = { uri -> viewModel.loadImageFromUri(uri, forVision = true) },
                                onUseSample = { viewModel.loadSamplePhoto(forVision = true) },
                                onClearPhoto = viewModel::clearVisionPhoto,
                                onAnalyze = viewModel::analyzeVisionPhoto,
                                onOpenRecommendedStyle = viewModel::launchStyleTransferFromVision,
                                onRunEditRecipe = viewModel::launchEditRecipeFromVision,
                                onShowStatus = viewModel::showStatus
                            )

                            StudioDestination.GAME -> CarGameScreen(
                                userId = currentUserId,
                                onBackToStudio = { viewModel.navigateTo(StudioDestination.STUDIO) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.isHistorySheetOpen) {
        HistoryBottomSheet(
            items = historyItems,
            errorMessage = historyError,
            onDismiss = { viewModel.setHistorySheetOpen(false) },
            onOpenItem = viewModel::reopenHistoryItem,
            onToggleFavorite = viewModel::toggleFavorite,
            onDeleteItem = viewModel::deleteHistoryItem,
            onClearAll = viewModel::clearAllHistory
        )
    }
}
