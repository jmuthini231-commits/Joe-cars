package com.example.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CoralTertiary
import com.example.ui.theme.TealSecondary
import kotlin.math.sin

enum class CarGameMode {
    CITY_MAP,
    HIGHWAY
}

@Composable
fun CarGameScreen(
    userId: String,
    onBackToStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val statsStore = remember(userId) { GameStatsStore(context, userId) }
    var stats by remember(userId) { mutableStateOf(statsStore.load()) }

    var activeMode by remember { mutableStateOf(CarGameMode.CITY_MAP) }
    var inCityPlay by remember { mutableStateOf(false) }

    val cityEngine = remember(userId) { CityGameEngine(initialLivery = stats.selectedLivery) }
    val engine = remember(userId) { CarGameEngine(initialLivery = stats.selectedLivery) }
    var frameTick by remember { mutableIntStateOf(0) }
    var phaseSnapshot by remember { mutableStateOf(engine.phase) }
    var selectedLivery by remember { mutableStateOf(stats.selectedLivery) }

    if (inCityPlay) {
        CityFreeRoamView(
            engine = cityEngine,
            statsStore = statsStore,
            onScoreUpdated = { stats = it },
            onBackToMenu = { inCityPlay = false },
            modifier = modifier
        )
        return
    }

    val textMeasurer = rememberTextMeasurer()

    val handleEvent: (GameEvent) -> Unit = remember(statsStore) {
        { event ->
            when (event) {
                GameEvent.LANE_SHIFT -> haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                GameEvent.COIN, GameEvent.NITRO_PICKUP, GameEvent.SHIELD_PICKUP ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                GameEvent.NEAR_MISS, GameEvent.NITRO_START, GameEvent.NITRO_SMASH, GameEvent.SHIELD_BREAK ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                GameEvent.CRASH -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    stats = statsStore.recordRun(
                        score = engine.score.toInt(),
                        distanceMeters = engine.distanceMeters.toInt(),
                        coinsEarned = engine.coinsCollected
                    )
                    phaseSnapshot = engine.phase
                }
            }
        }
    }

    // 60fps+ game loop synchronized with display refresh rate
    LaunchedEffect(engine) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = nanos
                engine.step(dt, handleEvent)
                if (phaseSnapshot != engine.phase) {
                    phaseSnapshot = engine.phase
                }
                frameTick++
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D13))
            .pointerInput(phaseSnapshot) {
                if (phaseSnapshot == GamePhase.PLAYING) {
                    var dragAccum = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccum = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            dragAccum += dragAmount
                            if (dragAccum > 68f) {
                                engine.shiftLane(1, handleEvent)
                                dragAccum = 0f
                            } else if (dragAccum < -68f) {
                                engine.shiftLane(-1, handleEvent)
                                dragAccum = 0f
                            }
                        }
                    )
                }
            }
            .pointerInput(phaseSnapshot) {
                if (phaseSnapshot == GamePhase.PLAYING) {
                    detectTapGestures { offset ->
                        if (offset.x < size.width / 2f) {
                            engine.shiftLane(-1, handleEvent)
                        } else {
                            engine.shiftLane(1, handleEvent)
                        }
                    }
                }
            }
    ) {
        // Real-time Highway Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_EXPRESSION")
            frameTick // Observe frame tick to redraw every frame

            val metrics = computeRoadMetrics(size.width)
            val shake = engine.shakeIntensity
            val shakeX = if (shake > 0f) sin(frameTick * 1.9f) * 18f * shake else 0f
            val shakeY = if (shake > 0f) sin(frameTick * 2.7f) * 12f * shake else 0f

            translate(left = shakeX, top = shakeY) {
                drawPrismHighway(engine, metrics)
                drawPickups(engine.pickups, metrics)
                drawTraffic(engine.traffic, metrics)
                drawPlayerCar(engine, metrics)
                drawParticlesAndCallouts(engine, metrics, textMeasurer)
            }

            if (engine.flashAlpha > 0f) {
                drawRect(color = engine.flashColor.copy(alpha = engine.flashAlpha))
            }
        }

        // Top HUD during gameplay / pause
        if (phaseSnapshot == GamePhase.PLAYING || phaseSnapshot == GamePhase.PAUSED) {
            GameHudOverlay(
                score = engine.score.toInt(),
                bestScore = maxOf(stats.bestScore, engine.score.toInt()),
                kmh = engine.displayedKmh,
                combo = engine.comboMultiplier,
                hasShield = engine.hasShield,
                coins = engine.coinsCollected,
                nitroActive = engine.nitroActiveTimer > 0f,
                onPauseToggle = {
                    if (engine.phase == GamePhase.PLAYING) engine.pause() else engine.resume()
                    phaseSnapshot = engine.phase
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )

            // Bottom tactile controls bar
            GameControlDeck(
                nitroCharge = engine.nitroCharge,
                nitroActive = engine.nitroActiveTimer > 0f,
                onLeft = { engine.shiftLane(-1, handleEvent) },
                onRight = { engine.shiftLane(1, handleEvent) },
                onNitro = { engine.activateNitro(handleEvent) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            )
        }

        // Start / Garage Overlay
        if (phaseSnapshot == GamePhase.MENU) {
            GameMenuOverlay(
                stats = stats,
                activeMode = activeMode,
                onSelectMode = { activeMode = it },
                selectedLivery = selectedLivery,
                onSelectLivery = { livery ->
                    selectedLivery = livery
                    engine.selectLivery(livery)
                    cityEngine.selectLivery(livery)
                    statsStore.saveLivery(livery)
                    stats = stats.copy(selectedLivery = livery)
                },
                onPlay = {
                    if (activeMode == CarGameMode.CITY_MAP) {
                        cityEngine.selectLivery(selectedLivery)
                        inCityPlay = true
                    } else {
                        engine.startRun(stats.bestScore)
                        phaseSnapshot = engine.phase
                    }
                },
                onBackToStudio = onBackToStudio
            )
        }

        // Paused Overlay
        if (phaseSnapshot == GamePhase.PAUSED) {
            PausedOverlay(
                score = engine.score.toInt(),
                onResume = {
                    engine.resume()
                    phaseSnapshot = engine.phase
                },
                onRestart = {
                    engine.startRun(stats.bestScore)
                    phaseSnapshot = engine.phase
                },
                onMenu = {
                    engine.returnToMenu()
                    phaseSnapshot = engine.phase
                }
            )
        }

        // Game Over Overlay
        if (phaseSnapshot == GamePhase.GAME_OVER) {
            GameOverOverlay(
                score = engine.score.toInt(),
                bestScore = stats.bestScore,
                isNewBest = engine.isNewBest,
                distanceMeters = engine.distanceMeters.toInt(),
                nearMisses = engine.nearMissCount,
                coinsEarned = engine.coinsCollected,
                onRestart = {
                    engine.startRun(stats.bestScore)
                    phaseSnapshot = engine.phase
                },
                onMenu = {
                    engine.returnToMenu()
                    phaseSnapshot = engine.phase
                }
            )
        }
    }
}

@Composable
private fun GameHudOverlay(
    score: Int,
    bestScore: Int,
    kmh: Int,
    combo: Int,
    hasShield: Boolean,
    coins: Int,
    nitroActive: Boolean,
    onPauseToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Score & Best pill
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xCC0E1014),
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column {
                    Text(
                        text = "SCORE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = score.toString(),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (nitroActive) TealSecondary else AmberPrimary
                    )
                }
                if (combo > 1) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = AmberPrimary.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = "x$combo",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                            color = AmberPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "BEST",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = bestScore.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Speed & status pills + Pause
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xCC0E1014),
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = null,
                        tint = if (nitroActive) TealSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "$kmh",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (nitroActive) TealSecondary else MaterialTheme.colorScheme.onBackground
                    )
                    if (hasShield) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Shield active",
                            tint = Color(0xFF72F2EB),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Toll,
                        contentDescription = null,
                        tint = AmberPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = coins.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberPrimary
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = Color(0xCC0E1014),
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            ) {
                IconButton(
                    onClick = onPauseToggle,
                    modifier = Modifier.testTag("game_pause_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Pause,
                        contentDescription = "Pause game",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }
    }
}

@Composable
private fun GameControlDeck(
    nitroCharge: Float,
    nitroActive: Boolean,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onNitro: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nitroReady = nitroCharge >= 0.35f && !nitroActive

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left steer button (64dp touch target)
        Surface(
            shape = CircleShape,
            color = Color(0xB315181F),
            modifier = Modifier
                .size(64.dp)
                .border(1.5.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .clip(CircleShape)
                .clickable(onClick = onLeft)
                .testTag("game_steer_left")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Steer left",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        // Nitro gauge button
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
                .height(54.dp)
                .clip(RoundedCornerShape(100.dp))
                .background(Color(0xCC15181F))
                .border(
                    width = 1.5.dp,
                    color = when {
                        nitroActive -> TealSecondary
                        nitroReady -> TealSecondary.copy(alpha = 0.85f)
                        else -> MaterialTheme.colorScheme.outline
                    },
                    shape = RoundedCornerShape(100.dp)
                )
                .clickable(enabled = nitroReady, onClick = onNitro)
                .testTag("game_nitro_button"),
            contentAlignment = Alignment.CenterStart
        ) {
            // Fill bar
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (nitroActive) 1f else nitroCharge.coerceIn(0f, 1f))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                TealSecondary.copy(alpha = if (nitroActive) 0.55f else 0.30f),
                                AmberPrimary.copy(alpha = if (nitroActive) 0.55f else 0.22f)
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = if (nitroReady || nitroActive) TealSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        nitroActive -> "OVERDRIVE!"
                        nitroReady -> "NITRO READY"
                        else -> "NITRO ${(nitroCharge * 100).toInt()}%"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (nitroReady || nitroActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Right steer button (64dp touch target)
        Surface(
            shape = CircleShape,
            color = Color(0xB315181F),
            modifier = Modifier
                .size(64.dp)
                .border(1.5.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .clip(CircleShape)
                .clickable(onClick = onRight)
                .testTag("game_steer_right")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Steer right",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}

@Composable
private fun GameMenuOverlay(
    stats: GameStats,
    activeMode: CarGameMode,
    onSelectMode: (CarGameMode) -> Unit,
    selectedLivery: CarLivery,
    onSelectLivery: (CarLivery) -> Unit,
    onPlay: () -> Unit,
    onBackToStudio: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color(0xBB0A0D13),
                    0.45f to Color(0x660A0D13),
                    1f to Color(0xDD0A0D13)
                )
            )
    ) {
        // Top back arrow + stats badges
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xBB15181F),
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            ) {
                IconButton(
                    onClick = onBackToStudio,
                    modifier = Modifier.testTag("game_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Studio",
                        tint = Color.White
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip(Icons.Default.EmojiEvents, stats.bestScore.toString(), AmberPrimary)
                StatChip(Icons.Default.Toll, stats.totalCoins.toString(), TealSecondary)
            }
        }

        // Center Title
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 86.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(100.dp),
                color = AmberPrimary.copy(alpha = 0.18f),
                modifier = Modifier.border(1.dp, AmberPrimary.copy(alpha = 0.5f), RoundedCornerShape(100.dp))
            ) {
                Text(
                    text = if (activeMode == CarGameMode.CITY_MAP) "OPEN-WORLD CITY MAP" else "ARCADE HIGHWAY RUNNER",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                    color = AmberPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "PRISM DRIFT",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp
                ),
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (activeMode == CarGameMode.CITY_MAP) {
                    "Explore Prism Bay • Live radar map & GPS waypoints"
                } else {
                    "Swipe, tap, or steer • Build near-miss combos"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Bottom Mode Toggle + Garage Selector + Start CTA
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ModeTogglePill(
                    label = "CITY MAP",
                    icon = Icons.Default.Map,
                    selected = activeMode == CarGameMode.CITY_MAP,
                    accent = TealSecondary,
                    onClick = { onSelectMode(CarGameMode.CITY_MAP) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("game_mode_city")
                )
                ModeTogglePill(
                    label = "HIGHWAY",
                    icon = Icons.Default.Route,
                    selected = activeMode == CarGameMode.HIGHWAY,
                    accent = AmberPrimary,
                    onClick = { onSelectMode(CarGameMode.HIGHWAY) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("game_mode_highway")
                )
            }

            // Scrollable Supercar Showroom Carousel (all 7 cars unlocked!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "GARAGE · ${selectedLivery.category.uppercase()}",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Bold),
                    color = selectedLivery.bodyColor
                )
                Text(
                    text = "${CarLivery.entries.size} HYPERCARS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(CarLivery.entries, key = { it.id }) { livery ->
                    val selected = livery == selectedLivery
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) livery.bodyColor.copy(alpha = 0.22f) else Color(0xCC15181F),
                        modifier = Modifier
                            .width(126.dp)
                            .height(92.dp)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) livery.bodyColor else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectLivery(livery) }
                            .testTag("game_livery_${livery.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(width = 76.dp, height = 34.dp)) {
                                    drawTopDownVehicle(
                                        pos = Offset(size.width / 2f, size.height / 2f),
                                        headingRad = 0f,
                                        bodyColor = livery.bodyColor,
                                        accentColor = livery.accentColor,
                                        isPlayer = true,
                                        isNitro = false,
                                        livery = livery
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = livery.displayName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                                    color = Color.White,
                                    maxLines = 1
                                )
                                Text(
                                    text = livery.handlingTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) livery.bodyColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Live 4-Stat Comparison Panel for selected supercar
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xCC12161E),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CarStatPill("SPD", selectedLivery.speedStat, selectedLivery.bodyColor, Modifier.weight(1f))
                    CarStatPill("HDL", selectedLivery.handlingStat, TealSecondary, Modifier.weight(1f))
                    CarStatPill("NOS", selectedLivery.nitroStat, AmberPrimary, Modifier.weight(1f))
                    CarStatPill("ARM", selectedLivery.armorStat, CoralTertiary, Modifier.weight(1f))
                }
            }

            Button(
                onClick = onPlay,
                shape = RoundedCornerShape(100.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = selectedLivery.bodyColor,
                    contentColor = Color(0xFF0E1014)
                ),
                contentPadding = PaddingValues(vertical = 15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("game_play_button")
            ) {
                Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (activeMode == CarGameMode.CITY_MAP) "DRIVE CITY MAP" else "START RACE",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                )
            }
        }
    }
}

@Composable
private fun CarStatPill(
    label: String,
    value: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value.toString(), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(100.dp))
                .background(Color.White.copy(alpha = 0.10f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth((value / 100f).coerceIn(0f, 1f))
                    .background(color)
            )
        }
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else Color(0xBB15181F),
        modifier = modifier
            .height(48.dp)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(14.dp)
            )
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = if (selected) accent else Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PausedOverlay(
    score: Int,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onMenu: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA0A0D13)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(26.dp))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "PAUSED",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = Color.White
                )
                Text(
                    text = "Current score: $score",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AmberPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onResume,
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("game_resume_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Resume", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRestart,
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("game_restart_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Restart")
                }
                OutlinedButton(
                    onClick = onMenu,
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Garage Menu")
                }
            }
        }
    }
}

@Composable
private fun GameOverOverlay(
    score: Int,
    bestScore: Int,
    isNewBest: Boolean,
    distanceMeters: Int,
    nearMisses: Int,
    coinsEarned: Int,
    onRestart: () -> Unit,
    onMenu: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBB0A0D13)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .border(
                    width = 1.5.dp,
                    color = if (isNewBest) AmberPrimary else CoralTertiary.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(26.dp)
                )
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isNewBest) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = AmberPrimary.copy(alpha = 0.22f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = AmberPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("NEW BEST SCORE!", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black), color = AmberPrimary)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                Text(
                    text = if (isNewBest) "INCREDIBLE RUN" else "WRECKED",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = if (isNewBest) AmberPrimary else CoralTertiary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = score.toString(),
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black),
                    color = Color.White
                )
                Text(
                    text = "Best: $bestScore",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RunStatBox("DIST", "${distanceMeters}m", Modifier.weight(1f))
                    RunStatBox("NEAR MISS", nearMisses.toString(), Modifier.weight(1f))
                    RunStatBox("COINS", "+$coinsEarned", Modifier.weight(1f))
                }

                Spacer(Modifier.height(20.dp))

                Button(
                    onClick = onRestart,
                    shape = RoundedCornerShape(100.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberPrimary,
                        contentColor = Color(0xFF0E1014)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("game_play_again_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("PLAY AGAIN", fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onMenu,
                    shape = RoundedCornerShape(100.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Garage Menu")
                }
            }
        }
    }
}

@Composable
private fun StatChip(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = Color(0xBB15181F),
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(100.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(text = value, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Color.White)
        }
    }
}

@Composable
private fun RunStatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Text(text = value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
        }
    }
}
