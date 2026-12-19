package com.example.ui.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CoralTertiary
import com.example.ui.theme.TealSecondary

private val WaypointMagenta = Color(0xFFE863FF)

@Composable
fun CityFreeRoamView(
    engine: CityGameEngine,
    statsStore: GameStatsStore,
    onScoreUpdated: (GameStats) -> Unit,
    onBackToMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()

    var frameTick by remember { mutableIntStateOf(0) }
    var fullMapOpen by remember { mutableStateOf(false) }

    // Holdable control flags
    var steerLeftHeld by remember { mutableStateOf(false) }
    var steerRightHeld by remember { mutableStateOf(false) }
    var gasHeld by remember { mutableStateOf(false) }
    var brakeHeld by remember { mutableStateOf(false) }
    var driftHeld by remember { mutableStateOf(false) }

    var lastSavedCoins by remember { mutableIntStateOf(engine.coinsCollected) }
    var lastSavedScore by remember { mutableIntStateOf(engine.score) }

    val handleEvent: (GameEvent) -> Unit = remember {
        { event ->
            when (event) {
                GameEvent.COIN, GameEvent.NEAR_MISS -> {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val deltaCoins = engine.coinsCollected - lastSavedCoins
                    if (deltaCoins > 0 || engine.score > lastSavedScore) {
                        lastSavedCoins = engine.coinsCollected
                        lastSavedScore = engine.score
                        val updated = statsStore.recordRun(
                            score = engine.score,
                            distanceMeters = 0,
                            coinsEarned = deltaCoins.coerceAtLeast(0)
                        )
                        onScoreUpdated(updated)
                    }
                }
                GameEvent.NITRO_SMASH, GameEvent.SHIELD_BREAK, GameEvent.SHIELD_PICKUP ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                else -> Unit
            }
        }
    }

    // 60fps+ open-world driving simulation loop
    LaunchedEffect(engine, fullMapOpen) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = nanos

                if (!fullMapOpen) {
                    engine.steerInput = when {
                        steerLeftHeld && !steerRightHeld -> -1f
                        steerRightHeld && !steerLeftHeld -> 1f
                        else -> 0f
                    }
                    engine.throttleInput = when {
                        gasHeld && !brakeHeld -> 1f
                        brakeHeld && !gasHeld -> -1f
                        else -> 0f
                    }
                    engine.handbrakeHeld = driftHeld
                    engine.step(dt, handleEvent)
                }
                frameTick++
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Open-World City Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_EXPRESSION")
            frameTick
            drawCityWorld(engine, textMeasurer)
        }

        // Top-Left: GTA-Style Tactical Radar Minimap (tap to expand full map!)
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(134.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(2.dp, Color(0xCC2EE6C5), RoundedCornerShape(18.dp))
                    .background(Color(0xDD0A1620))
                    .clickable { fullMapOpen = true }
                    .testTag("city_radar_minimap")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_EXPRESSION")
                    frameTick
                    drawRadarMinimap(engine)
                }

                // North compass badge
                Surface(
                    shape = CircleShape,
                    color = Color(0xDD0E1014),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp)
                        .size(18.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "N",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = AmberPrimary
                        )
                    }
                }

                // Expand badge
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xCC0E1014),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Map,
                            contentDescription = "Open full city map",
                            tint = TealSecondary,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "${engine.distanceToDestinationMeters()}m",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (engine.customWaypoint != null) WaypointMagenta else AmberPrimary
                        )
                    }
                }
            }

            // Health & Nitro micro-bars directly beneath minimap (classic GTA HUD!)
            Row(
                modifier = Modifier.width(134.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HudMicroBar(
                    fraction = (engine.health / 100f).coerceIn(0f, 1f),
                    fillColor = if (engine.health > 35f) TealSecondary else CoralTertiary,
                    modifier = Modifier.weight(1f)
                )
                HudMicroBar(
                    fraction = if (engine.nitroTimer > 0f) 1f else engine.nitroCharge.coerceIn(0f, 1f),
                    fillColor = AmberPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Top-Right: District, Score, Speed & Menu Button
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 12.dp, top = 12.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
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
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Toll, contentDescription = null, tint = AmberPrimary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = engine.score.toString(),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                                color = AmberPrimary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Speed, contentDescription = null, tint = TealSecondary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "${engine.displayedKmh}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = Color(0xCC0E1014),
                    modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                ) {
                    IconButton(
                        onClick = onBackToMenu,
                        modifier = Modifier.testTag("city_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to game menu",
                            tint = Color.White
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(100.dp),
                color = Color(0xBB0E1014),
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(100.dp))
            ) {
                Text(
                    text = engine.activeDistrictName,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Dynamic status toast (drift banked, checkpoint, GPS set, garage repair)
        AnimatedVisibility(
            visible = engine.statusToast != null && !fullMapOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 166.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(100.dp),
                color = Color(0xDD0E1014),
                modifier = Modifier.border(1.dp, AmberPrimary.copy(alpha = 0.6f), RoundedCornerShape(100.dp))
            ) {
                Text(
                    text = engine.statusToast.orEmpty(),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = AmberPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Bottom Dual-Thumb Driving Controls
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            // Left thumb: Steer Left & Steer Right
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HoldPadButton(
                    label = null,
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDesc = "Steer left",
                    active = steerLeftHeld,
                    accent = Color.White,
                    widthDp = 64,
                    heightDp = 64,
                    onHoldChanged = { steerLeftHeld = it },
                    modifier = Modifier.testTag("city_steer_left")
                )
                HoldPadButton(
                    label = null,
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDesc = "Steer right",
                    active = steerRightHeld,
                    accent = Color.White,
                    widthDp = 64,
                    heightDp = 64,
                    onHoldChanged = { steerRightHeld = it },
                    modifier = Modifier.testTag("city_steer_right")
                )
            }

            // Right thumb: Drift + Nitro above, Brake + Gas below
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HoldPadButton(
                        label = "DRIFT",
                        icon = null,
                        contentDesc = "Handbrake drift",
                        active = driftHeld,
                        accent = CoralTertiary,
                        widthDp = 68,
                        heightDp = 48,
                        onHoldChanged = { driftHeld = it },
                        modifier = Modifier.testTag("city_drift_button")
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (engine.nitroTimer > 0f || engine.nitroCharge >= 0.30f) {
                            TealSecondary.copy(alpha = 0.28f)
                        } else {
                            Color(0xAA15181F)
                        },
                        modifier = Modifier
                            .width(68.dp)
                            .height(48.dp)
                            .border(
                                1.5.dp,
                                if (engine.nitroTimer > 0f || engine.nitroCharge >= 0.30f) TealSecondary else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(16.dp)
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (engine.activateNitro()) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            }
                            .testTag("city_nitro_button")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = "Nitro boost", tint = TealSecondary, modifier = Modifier.size(16.dp))
                            Text("NOS", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HoldPadButton(
                        label = "BRK",
                        icon = null,
                        contentDesc = "Brake or reverse",
                        active = brakeHeld,
                        accent = CoralTertiary,
                        widthDp = 64,
                        heightDp = 64,
                        onHoldChanged = { brakeHeld = it },
                        modifier = Modifier.testTag("city_brake_button")
                    )
                    HoldPadButton(
                        label = "GAS",
                        icon = null,
                        contentDesc = "Accelerate",
                        active = gasHeld,
                        accent = AmberPrimary,
                        widthDp = 76,
                        heightDp = 64,
                        onHoldChanged = { gasHeld = it },
                        modifier = Modifier.testTag("city_gas_button")
                    )
                }
            }
        }

        // Full-Screen Interactive City Map Overlay
        if (fullMapOpen) {
            FullCityMapModal(
                engine = engine,
                onDismiss = { fullMapOpen = false }
            )
        }
    }
}

@Composable
private fun FullCityMapModal(
    engine: CityGameEngine,
    onDismiss: () -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    var zoom by remember { mutableFloatStateOf(1.05f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var waypointRefresh by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF5070D14))
    ) {
        // Interactive Map Canvas (tap to drop GPS pin, drag to pan)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .pointerInput(zoom, pan) {
                    detectTapGestures { tapOffset ->
                        if (canvasSize.width > 0 && canvasSize.height > 0) {
                            val world = mapTapToWorld(
                                tapOffset = tapOffset,
                                canvasWidth = canvasSize.width.toFloat(),
                                canvasHeight = canvasSize.height.toFloat(),
                                zoom = zoom,
                                pan = pan
                            )
                            engine.setWaypoint(world)
                            waypointRefresh++
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { _, drag ->
                        pan = Offset(
                            (pan.x + drag.x).coerceIn(-650f, 650f),
                            (pan.y + drag.y).coerceIn(-650f, 650f)
                        )
                    }
                }
        ) {
            @Suppress("UNUSED_EXPRESSION")
            waypointRefresh
            drawFullCityMap(engine, textMeasurer, zoom, pan)
        }

        // Top Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xDD0E1014),
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(
                        text = "PRISM BAY MAP",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black, letterSpacing = 1.sp),
                        color = Color.White
                    )
                    Text(
                        text = "Tap anywhere to drop a GPS waypoint",
                        style = MaterialTheme.typography.labelSmall,
                        color = TealSecondary
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = Color(0xDD0E1014),
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("city_map_close")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close map", tint = Color.White)
                }
            }
        }

        // Map Zoom & Utility Controls on Right Edge
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MapToolIconButton(Icons.Default.Add, "Zoom in") { zoom = (zoom * 1.3f).coerceAtMost(2.8f) }
            MapToolIconButton(Icons.Default.Remove, "Zoom out") { zoom = (zoom / 1.3f).coerceAtLeast(0.85f) }
            MapToolIconButton(Icons.Default.MyLocation, "Center map") { pan = Offset.Zero; zoom = 1.05f }
            if (engine.customWaypoint != null) {
                MapToolIconButton(Icons.Default.LocationOff, "Clear waypoint") {
                    engine.clearWaypoint()
                    waypointRefresh++
                }
            }
        }

        // Bottom Landmark Quick-GPS Chips + Legend
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp)
            ) {
                items(PrismCityMap.landmarks, key = { it.id }) { lm ->
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = Color(0xDD15181F),
                        modifier = Modifier
                            .border(1.dp, lm.color.copy(alpha = 0.7f), RoundedCornerShape(100.dp))
                            .clip(RoundedCornerShape(100.dp))
                            .clickable {
                                engine.setWaypoint(lm.position)
                                waypointRefresh++
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Default.GpsFixed, contentDescription = null, tint = lm.color, modifier = Modifier.size(14.dp))
                            Text(lm.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MapLegendDot(AmberPrimary, "Checkpoint")
                MapLegendDot(WaypointMagenta, "GPS Pin")
                MapLegendDot(TealSecondary, "Garage")
                MapLegendDot(Color.White.copy(alpha = 0.7f), "Traffic")
            }
        }
    }
}

@Composable
private fun MapToolIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color(0xDD15181F),
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
    ) {
        IconButton(onClick = onClick) {
            Icon(imageVector = icon, contentDescription = description, tint = Color.White)
        }
    }
}

@Composable
private fun MapLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HudMicroBar(fraction: Float, fillColor: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(6.dp)
            .clip(RoundedCornerShape(100.dp))
            .background(Color(0xBB0E1014))
            .border(0.5.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(100.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction)
                .background(fillColor)
        )
    }
}

@Composable
private fun HoldPadButton(
    label: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    contentDesc: String,
    active: Boolean,
    accent: Color,
    widthDp: Int,
    heightDp: Int,
    onHoldChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (active) accent.copy(alpha = 0.34f) else Color(0xB815181F),
        modifier = modifier
            .width(widthDp.dp)
            .height(heightDp.dp)
            .border(
                width = if (active) 2.dp else 1.2.dp,
                color = if (active) accent else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(18.dp)
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onHoldChanged(true)
                    do {
                        val event = awaitPointerEvent()
                    } while (event.changes.any { it.pressed })
                    onHoldChanged(false)
                }
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = contentDesc, tint = Color.White, modifier = Modifier.size(34.dp))
            } else if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black, letterSpacing = 0.6.sp),
                    color = if (active) Color.White else accent
                )
            }
        }
    }
}
