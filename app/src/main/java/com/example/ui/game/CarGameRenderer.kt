package com.example.ui.game

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CoralTertiary
import com.example.ui.theme.TealSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class RoadMetrics(
    val roadLeft: Float,
    val roadRight: Float,
    val roadWidth: Float,
    val laneWidth: Float
)

internal fun computeRoadMetrics(canvasWidth: Float): RoadMetrics {
    val maxRoad = (canvasWidth * 0.90f).coerceAtMost(760f)
    val left = (canvasWidth - maxRoad) / 2f
    return RoadMetrics(
        roadLeft = left,
        roadRight = left + maxRoad,
        roadWidth = maxRoad,
        laneWidth = maxRoad / LANE_COUNT.toFloat()
    )
}

internal fun DrawScope.drawPrismHighway(
    engine: CarGameEngine,
    metrics: RoadMetrics
) {
    val w = size.width
    val h = size.height
    val isNitro = engine.nitroActiveTimer > 0f

    // Night obsidian shoulders with subtle teal/amber ambient horizon
    drawRect(
        brush = Brush.verticalGradient(
            0f to Color(0xFF0A0D13),
            0.38f to Color(0xFF0E121B),
            1f to Color(0xFF090B10)
        )
    )

    // Passing roadside light pools on left & right shoulders
    val lightSpacing = h * 0.28f
    val lightOffset = (engine.roadScroll * h) % lightSpacing
    var ly = lightOffset - lightSpacing
    while (ly < h + lightSpacing) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isNitro) TealSecondary else AmberPrimary).copy(alpha = 0.16f),
                    Color.Transparent
                ),
                center = Offset(metrics.roadLeft - 14f, ly),
                radius = 120f
            ),
            radius = 120f,
            center = Offset(metrics.roadLeft - 14f, ly)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isNitro) AmberPrimary else TealSecondary).copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = Offset(metrics.roadRight + 14f, ly + lightSpacing * 0.5f),
                radius = 120f
            ),
            radius = 120f,
            center = Offset(metrics.roadRight + 14f, ly + lightSpacing * 0.5f)
        )
        ly += lightSpacing
    }

    // Wet asphalt deck
    drawRect(
        brush = Brush.horizontalGradient(
            0f to Color(0xFF141822),
            0.18f to Color(0xFF1B202C),
            0.5f to Color(0xFF1F2533),
            0.82f to Color(0xFF1B202C),
            1f to Color(0xFF141822),
            startX = metrics.roadLeft,
            endX = metrics.roadRight
        ),
        topLeft = Offset(metrics.roadLeft, 0f),
        size = Size(metrics.roadWidth, h)
    )

    // Subtle longitudinal asphalt sheen stripes
    for (lane in 0 until LANE_COUNT) {
        val lx = metrics.roadLeft + lane * metrics.laneWidth + metrics.laneWidth * 0.5f
        drawRect(
            color = Color.White.copy(alpha = 0.018f),
            topLeft = Offset(lx - metrics.laneWidth * 0.18f, 0f),
            size = Size(metrics.laneWidth * 0.36f, h)
        )
    }

    // Animated dashed lane dividers
    val dashLen = h * 0.055f
    val dashGap = h * 0.065f
    val period = dashLen + dashGap
    val offset = (engine.roadScroll * h) % period

    for (lane in 1 until LANE_COUNT) {
        val dividerX = metrics.roadLeft + lane * metrics.laneWidth
        var y = offset - period
        while (y < h + period) {
            drawRoundRect(
                color = if (lane == LANE_COUNT / 2) {
                    AmberPrimary.copy(alpha = 0.42f)
                } else {
                    Color.White.copy(alpha = 0.24f)
                },
                topLeft = Offset(dividerX - 2.5f, y),
                size = Size(5f, dashLen),
                cornerRadius = CornerRadius(3f, 3f)
            )
            y += period
        }
    }

    // Glowing side guardrails with animated alternating curbs
    val curbLen = h * 0.045f
    val curbPeriod = curbLen * 2f
    val curbOffset = (engine.roadScroll * h) % curbPeriod
    val curbWidth = 8f
    var cy = curbOffset - curbPeriod
    var toggle = 0
    while (cy < h + curbPeriod) {
        val isAccent = toggle % 2 == 0
        val leftColor = when {
            isNitro && isAccent -> TealSecondary
            isAccent -> AmberPrimary
            else -> Color(0xFF283042)
        }
        val rightColor = when {
            isNitro && isAccent -> AmberPrimary
            isAccent -> TealSecondary
            else -> Color(0xFF283042)
        }
        drawRect(
            color = leftColor.copy(alpha = if (isAccent) 0.9f else 0.7f),
            topLeft = Offset(metrics.roadLeft - curbWidth, cy),
            size = Size(curbWidth, curbLen)
        )
        drawRect(
            color = rightColor.copy(alpha = if (isAccent) 0.9f else 0.7f),
            topLeft = Offset(metrics.roadRight, cy),
            size = Size(curbWidth, curbLen)
        )
        cy += curbLen
        toggle++
    }

    // Guardrail inner edge bloom lines
    drawLine(
        color = (if (isNitro) TealSecondary else AmberPrimary).copy(alpha = 0.55f),
        start = Offset(metrics.roadLeft + 1f, 0f),
        end = Offset(metrics.roadLeft + 1f, h),
        strokeWidth = 2.5f
    )
    drawLine(
        color = (if (isNitro) AmberPrimary else TealSecondary).copy(alpha = 0.55f),
        start = Offset(metrics.roadRight - 1f, 0f),
        end = Offset(metrics.roadRight - 1f, h),
        strokeWidth = 2.5f
    )

    // Nitro speed streaks
    if (isNitro) {
        val streakPeriod = h * 0.22f
        val streakOff = (engine.roadScroll * h * 2.2f) % streakPeriod
        for (i in 0..10) {
            val sx = (i * 0.098f + 0.02f) * w
            if (sx > metrics.roadLeft + 16f && sx < metrics.roadRight - 16f && i % 2 == 0) continue
            val sy = (streakOff + i * 73f) % (h + 120f) - 60f
            drawLine(
                color = (if (i % 2 == 0) TealSecondary else Color.White).copy(alpha = 0.34f),
                start = Offset(sx, sy),
                end = Offset(sx, sy + 72f),
                strokeWidth = 2.6f
            )
        }
    }
}

internal fun DrawScope.drawPickups(
    pickups: List<PickupEntity>,
    metrics: RoadMetrics
) {
    val h = size.height
    pickups.forEach { item ->
        val cx = metrics.roadLeft + (item.lane + 0.5f) * metrics.laneWidth
        val cy = item.y * h
        val pulse = 1f + sin(item.pulsePhase) * 0.14f
        val baseRadius = (metrics.laneWidth * 0.22f).coerceIn(16f, 26f)

        val (coreColor, outerGlow) = when (item.type) {
            PickupType.COIN -> AmberPrimary to AmberPrimary.copy(alpha = 0.34f)
            PickupType.NITRO -> TealSecondary to TealSecondary.copy(alpha = 0.36f)
            PickupType.SHIELD -> Color(0xFF72F2EB) to Color(0x5572F2EB)
        }

        // Glow ring
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(outerGlow, Color.Transparent),
                center = Offset(cx, cy),
                radius = baseRadius * 1.9f * pulse
            ),
            radius = baseRadius * 1.9f * pulse,
            center = Offset(cx, cy)
        )

        when (item.type) {
            PickupType.COIN -> {
                val spinWidth = baseRadius * (0.65f + absCos(item.pulsePhase) * 0.35f)
                drawOval(
                    color = AmberPrimary,
                    topLeft = Offset(cx - spinWidth, cy - baseRadius),
                    size = Size(spinWidth * 2f, baseRadius * 2f)
                )
                drawOval(
                    color = Color(0xFFFFF1C2),
                    topLeft = Offset(cx - spinWidth * 0.55f, cy - baseRadius * 0.55f),
                    size = Size(spinWidth * 1.1f, baseRadius * 1.1f),
                    style = Stroke(width = 2.5f)
                )
            }
            PickupType.NITRO -> {
                // Lightning diamond capsule
                val path = Path().apply {
                    moveTo(cx, cy - baseRadius * 1.15f)
                    lineTo(cx + baseRadius * 0.85f, cy)
                    lineTo(cx, cy + baseRadius * 1.15f)
                    lineTo(cx - baseRadius * 0.85f, cy)
                    close()
                }
                drawPath(path, color = TealSecondary)
                drawPath(path, color = Color.White.copy(alpha = 0.7f), style = Stroke(width = 2.5f))
                // Inner bolt
                val bolt = Path().apply {
                    moveTo(cx + 3f, cy - baseRadius * 0.55f)
                    lineTo(cx - 5f, cy + 1f)
                    lineTo(cx + 1f, cy + 1f)
                    lineTo(cx - 3f, cy + baseRadius * 0.55f)
                    lineTo(cx + 6f, cy - 2f)
                    lineTo(cx, cy - 2f)
                    close()
                }
                drawPath(bolt, color = Color(0xFF00211B))
            }
            PickupType.SHIELD -> {
                val hex = Path().apply {
                    for (i in 0 until 6) {
                        val a = (PI / 3.0 * i - PI / 6.0).toFloat()
                        val px = cx + cos(a) * baseRadius * 1.05f
                        val py = cy + sin(a) * baseRadius * 1.05f
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(hex, color = coreColor.copy(alpha = 0.88f))
                drawPath(hex, color = Color.White, style = Stroke(width = 2.5f))
                drawCircle(color = Color(0xFF0B2E2B), radius = baseRadius * 0.36f, center = Offset(cx, cy))
            }
        }
    }
}

private fun absCos(x: Float): Float {
    val c = cos(x)
    return if (c < 0f) -c else c
}

internal fun DrawScope.drawTraffic(
    traffic: List<TrafficEntity>,
    metrics: RoadMetrics
) {
    val h = size.height
    traffic.forEach { car ->
        if (car.smashed) return@forEach
        val cx = metrics.roadLeft + (car.lane + 0.5f) * metrics.laneWidth
        val cy = car.y * h
        val carW = metrics.laneWidth * car.type.widthFactor
        val carH = metrics.laneWidth * car.type.heightFactor

        if (car.type == TrafficType.BARRIER) {
            drawHazardBarrier(cx, cy, carW, carH)
        } else {
            drawTrafficVehicle(cx, cy, carW, carH, car.type)
        }
    }
}

private fun DrawScope.drawHazardBarrier(cx: Float, cy: Float, w: Float, h: Float) {
    val left = cx - w / 2f
    val top = cy - h / 2f
    // Ground shadow
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.5f),
        topLeft = Offset(left + 4f, top + 6f),
        size = Size(w, h),
        cornerRadius = CornerRadius(8f, 8f)
    )
    // Barrier housing
    drawRoundRect(
        color = Color(0xFF23262F),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(8f, 8f)
    )
    // Diagonal warning stripes
    val stripeCount = 5
    val stripeW = w / (stripeCount * 1.45f)
    for (i in 0 until stripeCount) {
        val sx = left + 8f + i * (w - 16f) / stripeCount
        drawRoundRect(
            color = if (i % 2 == 0) AmberPrimary else CoralTertiary,
            topLeft = Offset(sx, top + 4f),
            size = Size(stripeW, h - 8f),
            cornerRadius = CornerRadius(4f, 4f)
        )
    }
    // Blinking corner beacons
    drawCircle(color = CoralTertiary.copy(alpha = 0.9f), radius = 6f, center = Offset(left + 8f, top + h / 2f))
    drawCircle(color = CoralTertiary.copy(alpha = 0.9f), radius = 6f, center = Offset(left + w - 8f, top + h / 2f))
}

private fun DrawScope.drawTrafficVehicle(
    cx: Float,
    cy: Float,
    w: Float,
    h: Float,
    type: TrafficType
) {
    val left = cx - w / 2f
    val top = cy - h / 2f
    val corner = if (type == TrafficType.TRUCK) 10f else w * 0.28f

    // Ground drop shadow
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.48f),
        topLeft = Offset(left + 6f, top + 10f),
        size = Size(w, h),
        cornerRadius = CornerRadius(corner, corner)
    )

    // Subtle red tail-light glow pool behind traffic car
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(CoralTertiary.copy(alpha = 0.25f), Color.Transparent),
            center = Offset(cx, top + h + 8f),
            radius = w * 0.65f
        ),
        radius = w * 0.65f,
        center = Offset(cx, top + h + 8f)
    )

    // Wheels
    val wheelW = 6f
    val wheelH = h * 0.16f
    drawRoundRect(Color(0xFF0E1014), Offset(left - 3f, top + h * 0.14f), Size(wheelW, wheelH), CornerRadius(3f, 3f))
    drawRoundRect(Color(0xFF0E1014), Offset(left + w - 3f, top + h * 0.14f), Size(wheelW, wheelH), CornerRadius(3f, 3f))
    drawRoundRect(Color(0xFF0E1014), Offset(left - 3f, top + h * 0.70f), Size(wheelW, wheelH), CornerRadius(3f, 3f))
    drawRoundRect(Color(0xFF0E1014), Offset(left + w - 3f, top + h * 0.70f), Size(wheelW, wheelH), CornerRadius(3f, 3f))

    // Main chassis
    drawRoundRect(
        color = type.bodyColor,
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(corner, corner)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.14f),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(width = 1.6f)
    )

    if (type == TrafficType.TRUCK) {
        // Cargo trailer ribs + cab
        drawRoundRect(
            color = type.roofColor,
            topLeft = Offset(left + 5f, top + h * 0.24f),
            size = Size(w - 10f, h * 0.72f),
            cornerRadius = CornerRadius(6f, 6f)
        )
        for (i in 1..4) {
            val ry = top + h * (0.24f + i * 0.14f)
            drawLine(
                color = Color.Black.copy(alpha = 0.24f),
                start = Offset(left + 8f, ry),
                end = Offset(left + w - 8f, ry),
                strokeWidth = 2f
            )
        }
        // Windshield
        drawRoundRect(
            color = Color(0xFF121822),
            topLeft = Offset(left + 7f, top + h * 0.08f),
            size = Size(w - 14f, h * 0.11f),
            cornerRadius = CornerRadius(5f, 5f)
        )
    } else {
        // Cabin & glass
        drawRoundRect(
            color = Color(0xFF111620),
            topLeft = Offset(left + w * 0.14f, top + h * 0.24f),
            size = Size(w * 0.72f, h * 0.50f),
            cornerRadius = CornerRadius(corner * 0.55f, corner * 0.55f)
        )
        drawRoundRect(
            color = type.roofColor,
            topLeft = Offset(left + w * 0.18f, top + h * 0.36f),
            size = Size(w * 0.64f, h * 0.26f),
            cornerRadius = CornerRadius(corner * 0.4f, corner * 0.4f)
        )
    }

    // Crisp taillights (bottom edge facing player)
    drawRoundRect(
        color = CoralTertiary,
        topLeft = Offset(left + w * 0.10f, top + h - 5f),
        size = Size(w * 0.24f, 4.5f),
        cornerRadius = CornerRadius(2f, 2f)
    )
    drawRoundRect(
        color = CoralTertiary,
        topLeft = Offset(left + w * 0.66f, top + h - 5f),
        size = Size(w * 0.24f, 4.5f),
        cornerRadius = CornerRadius(2f, 2f)
    )
}

internal fun DrawScope.drawPlayerCar(
    engine: CarGameEngine,
    metrics: RoadMetrics
) {
    val h = size.height
    val cx = metrics.roadLeft + (engine.playerLanePos + 0.5f) * metrics.laneWidth
    val cy = PLAYER_Y_NORM * h
    val carW = (metrics.laneWidth * 0.58f).coerceAtMost(104f)
    val carH = carW * 1.98f
    val livery = engine.selectedLivery
    val isNitro = engine.nitroActiveTimer > 0f

    // Invulnerability blink after shield break
    val alpha = if (engine.hitInvulnTimer > 0f && ((engine.hitInvulnTimer * 18f).toInt() % 2 == 0)) 0.48f else 1f

    rotate(degrees = Math.toDegrees(engine.playerTiltRad.toDouble()).toFloat(), pivot = Offset(cx, cy)) {
        val left = cx - carW / 2f
        val top = cy - carH / 2f

        // Twin headlight volumetric beams projecting forward
        val beamLen = carH * (if (isNitro) 1.7f else 1.25f)
        val beamColor = if (isNitro) TealSecondary else Color(0xFFFFF0C8)
        val beamPathLeft = Path().apply {
            moveTo(left + carW * 0.18f, top + 6f)
            lineTo(left - carW * 0.22f, top - beamLen)
            lineTo(left + carW * 0.42f, top - beamLen)
            close()
        }
        val beamPathRight = Path().apply {
            moveTo(left + carW * 0.82f, top + 6f)
            lineTo(left + carW * 0.58f, top - beamLen)
            lineTo(left + carW * 1.22f, top - beamLen)
            close()
        }
        val beamBrush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, beamColor.copy(alpha = 0.22f * alpha)),
            startY = top - beamLen,
            endY = top + 8f
        )
        drawPath(beamPathLeft, brush = beamBrush)
        drawPath(beamPathRight, brush = beamBrush)

        // Underglow halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isNitro) TealSecondary else livery.glowColor).copy(alpha = 0.48f * alpha),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = carW * 1.15f
            ),
            radius = carW * 1.15f,
            center = Offset(cx, cy)
        )

        // Ground shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.55f * alpha),
            topLeft = Offset(left + 7f, top + 12f),
            size = Size(carW, carH),
            cornerRadius = CornerRadius(carW * 0.30f, carW * 0.30f)
        )

        // Wheels
        val wheelW = 7f
        val wheelH = carH * 0.18f
        drawRoundRect(Color(0xFF0B0D12), Offset(left - 3.5f, top + carH * 0.13f), Size(wheelW, wheelH), CornerRadius(3f, 3f))
        drawRoundRect(Color(0xFF0B0D12), Offset(left + carW - 3.5f, top + carH * 0.13f), Size(wheelW, wheelH), CornerRadius(3f, 3f))
        drawRoundRect(Color(0xFF0B0D12), Offset(left - 3.5f, top + carH * 0.68f), Size(wheelW, wheelH), CornerRadius(3f, 3f))
        drawRoundRect(Color(0xFF0B0D12), Offset(left + carW - 3.5f, top + carH * 0.68f), Size(wheelW, wheelH), CornerRadius(3f, 3f))

        // Main sculpted body shaped by CarBodyStyle
        val bodyCorner = when (livery.bodyStyle) {
            CarBodyStyle.ARMORED_SUV -> carW * 0.16f
            CarBodyStyle.HYPER_W16 -> carW * 0.38f
            else -> carW * 0.32f
        }
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    livery.accentColor.copy(alpha = alpha),
                    livery.bodyColor.copy(alpha = alpha),
                    livery.bodyColor.copy(alpha = 0.85f * alpha)
                ),
                startY = top,
                endY = top + carH
            ),
            topLeft = Offset(left, top),
            size = Size(carW, carH),
            cornerRadius = CornerRadius(bodyCorner, bodyCorner)
        )

        // Side air intakes / aero blades
        when (livery.bodyStyle) {
            CarBodyStyle.HYPER_W16, CarBodyStyle.TRACK_WEDGE -> {
                drawRoundRect(Color(0xFF0E1014).copy(alpha = 0.65f * alpha), Offset(left + 2f, top + carH * 0.42f), Size(7f, carH * 0.24f), CornerRadius(3f, 3f))
                drawRoundRect(Color(0xFF0E1014).copy(alpha = 0.65f * alpha), Offset(left + carW - 9f, top + carH * 0.42f), Size(7f, carH * 0.24f), CornerRadius(3f, 3f))
            }
            CarBodyStyle.ELECTRIC_AERO -> {
                drawLine(livery.accentColor.copy(alpha = 0.9f * alpha), Offset(left + 3f, top + carH * 0.28f), Offset(left + 3f, top + carH * 0.72f), strokeWidth = 3f)
                drawLine(livery.accentColor.copy(alpha = 0.9f * alpha), Offset(left + carW - 3f, top + carH * 0.28f), Offset(left + carW - 3f, top + carH * 0.72f), strokeWidth = 3f)
            }
            CarBodyStyle.ARMORED_SUV -> {
                // Front steel bullbar
                drawRoundRect(Color(0xFF1A1E26).copy(alpha = alpha), Offset(left + 4f, top - 2f), Size(carW - 8f, 6f), CornerRadius(2f, 2f))
            }
            else -> Unit
        }

        // Dual center racing stripe (skip on SUV)
        if (livery.bodyStyle != CarBodyStyle.ARMORED_SUV) {
            drawRect(
                color = Color(0xFF0E1014).copy(alpha = 0.45f * alpha),
                topLeft = Offset(cx - carW * 0.10f, top + 6f),
                size = Size(carW * 0.065f, carH - 12f)
            )
            drawRect(
                color = Color(0xFF0E1014).copy(alpha = 0.45f * alpha),
                topLeft = Offset(cx + carW * 0.035f, top + 6f),
                size = Size(carW * 0.065f, carH - 12f)
            )
        }

        // Sleek swept windshield + glass canopy (longer cabin for SUV)
        val canopyTop = if (livery.bodyStyle == CarBodyStyle.ARMORED_SUV) top + carH * 0.22f else top + carH * 0.25f
        val canopyH = if (livery.bodyStyle == CarBodyStyle.ARMORED_SUV) carH * 0.62f else carH * 0.44f
        drawRoundRect(
            color = Color(0xFF0F141D).copy(alpha = alpha),
            topLeft = Offset(left + carW * 0.15f, canopyTop),
            size = Size(carW * 0.70f, canopyH),
            cornerRadius = CornerRadius(carW * 0.18f, carW * 0.18f)
        )
        // Specular windshield reflection
        drawLine(
            color = Color.White.copy(alpha = 0.38f * alpha),
            start = Offset(left + carW * 0.24f, canopyTop + carH * 0.05f),
            end = Offset(left + carW * 0.56f, canopyTop + carH * 0.09f),
            strokeWidth = 3f
        )
        // Roof deck / SUV rack
        if (livery.bodyStyle == CarBodyStyle.ARMORED_SUV) {
            drawRoundRect(livery.accentColor.copy(alpha = alpha), Offset(left + carW * 0.18f, top + carH * 0.35f), Size(carW * 0.64f, carH * 0.44f), CornerRadius(6f, 6f))
            drawLine(Color.White.copy(alpha = 0.3f * alpha), Offset(left + carW * 0.24f, top + carH * 0.42f), Offset(left + carW * 0.76f, top + carH * 0.42f), strokeWidth = 2.5f)
            drawLine(Color.White.copy(alpha = 0.3f * alpha), Offset(left + carW * 0.24f, top + carH * 0.68f), Offset(left + carW * 0.76f, top + carH * 0.68f), strokeWidth = 2.5f)
        } else {
            drawRoundRect(
                color = livery.bodyColor.copy(alpha = alpha),
                topLeft = Offset(left + carW * 0.22f, top + carH * 0.39f),
                size = Size(carW * 0.56f, carH * 0.20f),
                cornerRadius = CornerRadius(carW * 0.12f, carW * 0.12f)
            )
        }

        // Rear aero GT wing (wider on Drift Legend)
        if (livery.hasGtWing) {
            val wingOverhang = if (livery.bodyStyle == CarBodyStyle.DRIFT_WING) 6f else 2f
            drawRoundRect(
                color = Color(0xFF171B24).copy(alpha = alpha),
                topLeft = Offset(left - wingOverhang, top + carH - 13f),
                size = Size(carW + wingOverhang * 2f, 9f),
                cornerRadius = CornerRadius(3f, 3f)
            )
            drawRect(livery.accentColor.copy(alpha = 0.85f * alpha), Offset(left - wingOverhang, top + carH - 13f), Size(3f, 9f))
            drawRect(livery.accentColor.copy(alpha = 0.85f * alpha), Offset(left + carW + wingOverhang - 3f, top + carH - 13f), Size(3f, 9f))
        }

        // Headlight lenses
        drawRoundRect(
            color = Color.White.copy(alpha = 0.95f * alpha),
            topLeft = Offset(left + carW * 0.12f, top + 3f),
            size = Size(carW * 0.22f, 5f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.95f * alpha),
            topLeft = Offset(left + carW * 0.66f, top + 3f),
            size = Size(carW * 0.22f, 5f),
            cornerRadius = CornerRadius(3f, 3f)
        )

        // Tail light LED bar
        drawRoundRect(
            color = if (isNitro) TealSecondary else CoralTertiary,
            topLeft = Offset(left + carW * 0.12f, top + carH - 5f),
            size = Size(carW * 0.76f, 4f),
            cornerRadius = CornerRadius(2f, 2f)
        )

        // Twin exhaust nitro flames
        if (isNitro) {
            val flameH = carH * 0.34f
            drawOval(
                color = TealSecondary.copy(alpha = 0.85f),
                topLeft = Offset(cx - carW * 0.26f, top + carH),
                size = Size(carW * 0.18f, flameH)
            )
            drawOval(
                color = TealSecondary.copy(alpha = 0.85f),
                topLeft = Offset(cx + carW * 0.08f, top + carH),
                size = Size(carW * 0.18f, flameH)
            )
        }
    }

    // Active Shield Dome
    if (engine.hasShield) {
        val domeRadius = carH * 0.60f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x1272F2EB), Color(0x4572F2EB)),
                center = Offset(cx, cy),
                radius = domeRadius
            ),
            radius = domeRadius,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = Color(0xCC72F2EB),
            radius = domeRadius,
            center = Offset(cx, cy),
            style = Stroke(width = 3.2f)
        )
    }
}

internal fun DrawScope.drawParticlesAndCallouts(
    engine: CarGameEngine,
    metrics: RoadMetrics,
    textMeasurer: TextMeasurer
) {
    val h = size.height
    engine.particles.forEach { p ->
        val progress = (p.life / p.maxLife).coerceIn(0f, 1f)
        val a = 1f - progress
        val px = metrics.roadLeft + p.x * metrics.roadWidth
        val py = p.y * h
        drawCircle(
            color = p.color.copy(alpha = p.color.alpha * a),
            radius = p.size * (0.45f + a * 0.7f),
            center = Offset(px, py)
        )
    }

    engine.callouts.forEach { c ->
        val progress = (c.life / c.maxLife).coerceIn(0f, 1f)
        val a = (1f - progress * progress).coerceIn(0f, 1f)
        val layout = textMeasurer.measure(
            text = c.text,
            style = TextStyle(
                color = c.color.copy(alpha = a),
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
            )
        )
        val tx = (metrics.roadLeft + c.x * metrics.roadWidth - layout.size.width / 2f)
            .coerceIn(16f, size.width - layout.size.width - 16f)
        val ty = c.y * h - layout.size.height / 2f
        drawText(layout, topLeft = Offset(tx, ty))
    }
}
