package com.example.ui.game

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CoralTertiary
import com.example.ui.theme.TealSecondary
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val OceanDeep = Color(0xFF0A1D2B)
private val OceanShallow = Color(0xFF0E2C3E)
private val AsphaltBase = Color(0xFF1E2330)
private val SidewalkColor = Color(0xFF2B3242)
private val ParkGrass = Color(0xFF173129)
private val ParkPond = Color(0xFF123B4D)
private val SandColor = Color(0xFF564631)
private val WaypointMagenta = Color(0xFFE863FF)

internal fun DrawScope.drawCityWorld(
    engine: CityGameEngine,
    textMeasurer: TextMeasurer
) {
    val w = size.width
    val h = size.height
    val cameraX = engine.carPosition.x
    val cameraY = engine.carPosition.y
    val zoom = 1.0f

    val shake = engine.shakeIntensity
    val shakeX = if (shake > 0f) sin(engine.timeSeconds * 48f) * 14f * shake else 0f
    val shakeY = if (shake > 0f) cos(engine.timeSeconds * 54f) * 10f * shake else 0f

    // Base ocean outside island
    drawRect(OceanDeep)

    translate(left = w / 2f + shakeX, top = h / 2f + shakeY) {
        scale(scale = zoom, pivot = Offset.Zero) {
            translate(left = -cameraX, top = -cameraY) {
                // Landmass base
                val land = PrismCityMap.landBounds
                drawRect(
                    color = Color(0xFF141822),
                    topLeft = Offset(land.left, land.top),
                    size = Size(land.width, land.height)
                )

                // Ocean bay inlet
                PrismCityMap.oceanZones.forEach { z ->
                    drawRect(OceanShallow, Offset(z.left, z.top), Size(z.width, z.height))
                }
                // Animated shore shimmer along bay edge
                val waveAlpha = 0.25f + sin(engine.timeSeconds * 2.1f) * 0.12f
                drawRect(
                    color = TealSecondary.copy(alpha = waveAlpha),
                    topLeft = Offset(640f, 2400f),
                    size = Size(20f, 600f)
                )
                drawRect(
                    color = TealSecondary.copy(alpha = waveAlpha),
                    topLeft = Offset(200f, 2390f),
                    size = Size(460f, 18f)
                )

                // Beach sand strips
                PrismCityMap.beachStrips.forEach { b ->
                    drawRect(SandColor, Offset(b.left, b.top), Size(b.width, b.height))
                }

                // Sidewalk borders surrounding roads
                PrismCityMap.verticalRoads.forEach { rx ->
                    drawRect(
                        color = SidewalkColor,
                        topLeft = Offset(rx - ROAD_HALF - 18f, 220f),
                        size = Size(ROAD_WIDTH + 36f, if (rx < 680f) 2180f else 2760f)
                    )
                }
                PrismCityMap.horizontalRoads.forEach { ry ->
                    val leftEdge = if (ry > 2400f) 660f else 220f
                    drawRect(
                        color = SidewalkColor,
                        topLeft = Offset(leftEdge, ry - ROAD_HALF - 18f),
                        size = Size(2980f - leftEdge, ROAD_WIDTH + 36f)
                    )
                }

                // Paved asphalt roads
                PrismCityMap.verticalRoads.forEach { rx ->
                    val roadH = if (rx < 680f) 2180f else 2760f
                    drawRect(
                        color = AsphaltBase,
                        topLeft = Offset(rx - ROAD_HALF, 220f),
                        size = Size(ROAD_WIDTH, roadH)
                    )
                    // Dashed centerlines
                    var y = 260f
                    while (y < 220f + roadH - 40f) {
                        drawRect(AmberPrimary.copy(alpha = 0.5f), Offset(rx - 2.5f, y), Size(5f, 38f))
                        y += 80f
                    }
                }
                PrismCityMap.horizontalRoads.forEach { ry ->
                    val leftEdge = if (ry > 2400f) 660f else 220f
                    drawRect(
                        color = AsphaltBase,
                        topLeft = Offset(leftEdge, ry - ROAD_HALF),
                        size = Size(2980f - leftEdge, ROAD_WIDTH)
                    )
                    var x = leftEdge + 40f
                    while (x < 2940f) {
                        drawRect(AmberPrimary.copy(alpha = 0.5f), Offset(x, ry - 2.5f), Size(38f, 5f))
                        x += 80f
                    }
                }

                // Clean intersection boxes + subtle crosswalk stripes
                PrismCityMap.intersections.forEach { inter ->
                    drawRect(
                        color = AsphaltBase,
                        topLeft = Offset(inter.x - ROAD_HALF, inter.y - ROAD_HALF),
                        size = Size(ROAD_WIDTH, ROAD_WIDTH)
                    )
                    for (i in -2..2) {
                        val s = i * 24f
                        drawRect(Color.White.copy(alpha = 0.22f), Offset(inter.x + s - 5f, inter.y - ROAD_HALF + 6f), Size(10f, 18f))
                        drawRect(Color.White.copy(alpha = 0.22f), Offset(inter.x + s - 5f, inter.y + ROAD_HALF - 24f), Size(10f, 18f))
                    }
                }

                // Parks & ponds
                PrismCityMap.parks.forEach { park ->
                    drawRoundRect(
                        color = ParkGrass,
                        topLeft = Offset(park.rect.left, park.rect.top),
                        size = Size(park.rect.width, park.rect.height),
                        cornerRadius = CornerRadius(24f, 24f)
                    )
                    drawRoundRect(
                        color = Color(0xFF285245),
                        topLeft = Offset(park.rect.left, park.rect.top),
                        size = Size(park.rect.width, park.rect.height),
                        cornerRadius = CornerRadius(24f, 24f),
                        style = Stroke(width = 6f)
                    )
                    // Walking cross paths
                    drawLine(
                        color = Color(0xFF394252),
                        start = Offset(park.rect.left + 20f, park.rect.center.y),
                        end = Offset(park.rect.right - 20f, park.rect.center.y),
                        strokeWidth = 14f
                    )
                    drawLine(
                        color = Color(0xFF394252),
                        start = Offset(park.rect.center.x, park.rect.top + 20f),
                        end = Offset(park.rect.center.x, park.rect.bottom - 20f),
                        strokeWidth = 14f
                    )
                    if (park.hasPond) {
                        drawCircle(ParkPond, park.pondRadius, park.pondCenter)
                        drawCircle(TealSecondary.copy(alpha = 0.28f), park.pondRadius, park.pondCenter, style = Stroke(width = 4f))
                    }
                }

                // Drift Zone painted markings in NE plaza
                val driftCenter = Offset(2500f, 720f)
                drawCircle(AmberPrimary.copy(alpha = 0.16f), 140f, driftCenter)
                drawCircle(AmberPrimary.copy(alpha = 0.55f), 140f, driftCenter, style = Stroke(width = 6f))
                drawCircle(Color.White.copy(alpha = 0.3f), 78f, driftCenter, style = Stroke(width = 4f))

                // Helipad H marking
                val heli = Offset(1920f, 1320f)
                drawCircle(Color(0xFF262D3C), 56f, heli)
                drawCircle(Color(0xFF72F2EB), 56f, heli, style = Stroke(width = 4f))

                // Repair Garage bays
                PrismCityMap.landmarks.filter { it.type == LandmarkType.GARAGE }.forEach { lm ->
                    val pulse = 0.22f + sin(engine.timeSeconds * 3f) * 0.1f
                    drawCircle(TealSecondary.copy(alpha = pulse), 74f, lm.position)
                    drawCircle(TealSecondary, 74f, lm.position, style = Stroke(width = 4f))
                }

                // GPS glowing route painted right on the asphalt
                if (engine.gpsRoute.size >= 2) {
                    val gpsColor = if (engine.customWaypoint != null) WaypointMagenta else AmberPrimary
                    val path = Path().apply {
                        moveTo(engine.gpsRoute.first().x, engine.gpsRoute.first().y)
                        for (i in 1 until engine.gpsRoute.size) {
                            lineTo(engine.gpsRoute[i].x, engine.gpsRoute[i].y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = gpsColor.copy(alpha = 0.28f),
                        style = Stroke(width = 22f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = path,
                        color = gpsColor.copy(alpha = 0.9f),
                        style = Stroke(
                            width = 8f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(28f, 18f), -engine.timeSeconds * 110f)
                        )
                    )
                }

                // Tire skid marks
                engine.skidMarks.forEach { skid ->
                    drawLine(
                        color = Color.Black.copy(alpha = skid.alpha),
                        start = skid.start,
                        end = skid.end,
                        strokeWidth = 6f,
                        cap = StrokeCap.Round
                    )
                }

                // Coin collectibles
                engine.collectibles.forEachIndexed { idx, coin ->
                    val p = 1f + sin(engine.timeSeconds * 4f + idx) * 0.16f
                    drawCircle(AmberPrimary.copy(alpha = 0.28f), 26f * p, coin)
                    drawCircle(AmberPrimary, 14f, coin)
                    drawCircle(Color(0xFFFFF4CC), 8f, coin, style = Stroke(width = 2.5f))
                }

                // Active Checkpoint beacon
                val cp = engine.activeCheckpoint.position
                val cpPulse = 1f + sin(engine.timeSeconds * 4.5f) * 0.18f
                drawCircle(AmberPrimary.copy(alpha = 0.24f), 84f * cpPulse, cp)
                drawCircle(AmberPrimary, 58f, cp, style = Stroke(width = 5f))

                // Custom player GPS Waypoint pin beacon
                engine.customWaypoint?.let { wp ->
                    val wpPulse = 1f + sin(engine.timeSeconds * 5f) * 0.2f
                    drawCircle(WaypointMagenta.copy(alpha = 0.26f), 78f * wpPulse, wp)
                    drawCircle(WaypointMagenta, 46f, wp, style = Stroke(width = 5f))
                }

                // Buildings with rooftop shadow depth
                PrismCityMap.buildings.forEach { b ->
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.45f),
                        topLeft = Offset(b.rect.left + b.heightPx, b.rect.top + b.heightPx),
                        size = Size(b.rect.width, b.rect.height),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                    drawRoundRect(
                        color = b.roofColor,
                        topLeft = Offset(b.rect.left, b.rect.top),
                        size = Size(b.rect.width, b.rect.height),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                    drawRoundRect(
                        color = if (b.hasNeonTrim) b.trimColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f),
                        topLeft = Offset(b.rect.left, b.rect.top),
                        size = Size(b.rect.width, b.rect.height),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(width = if (b.hasNeonTrim) 4f else 2f)
                    )
                    // Inner HVAC rooftop detail
                    if (b.rect.width > 90f && b.rect.height > 90f) {
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.22f),
                            topLeft = Offset(b.rect.left + 22f, b.rect.top + 22f),
                            size = Size(b.rect.width - 44f, b.rect.height - 44f),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                    }
                }

                // AI Traffic Cars
                engine.trafficCars.forEach { tc ->
                    drawTopDownVehicle(
                        pos = tc.position,
                        headingRad = tc.headingRad,
                        bodyColor = tc.color,
                        accentColor = tc.roofColor,
                        isPlayer = false,
                        isNitro = false
                    )
                }

                // Particles (smoke, nitro, sparks)
                engine.particles.forEach { p ->
                    val a = (1f - p.life / p.maxLife).coerceIn(0f, 1f)
                    drawCircle(
                        color = p.color.copy(alpha = p.color.alpha * a),
                        radius = p.size * (0.5f + a * 0.6f),
                        center = p.position
                    )
                }

                // Player Car
                drawTopDownVehicle(
                    pos = engine.carPosition,
                    headingRad = engine.carHeadingRad,
                    bodyColor = engine.selectedLivery.bodyColor,
                    accentColor = engine.selectedLivery.accentColor,
                    isPlayer = true,
                    isNitro = engine.nitroTimer > 0f,
                    livery = engine.selectedLivery
                )

                // Subtle directional GPS arrow orbiting the player car
                val dest = engine.activeDestination()
                val dirAngle = atan2(dest.y - engine.carPosition.y, dest.x - engine.carPosition.x)
                val arrowDist = 66f
                val arrowCenter = Offset(
                    engine.carPosition.x + cos(dirAngle) * arrowDist,
                    engine.carPosition.y + sin(dirAngle) * arrowDist
                )
                val gpsColor = if (engine.customWaypoint != null) WaypointMagenta else AmberPrimary
                rotate(degrees = Math.toDegrees(dirAngle.toDouble()).toFloat(), pivot = arrowCenter) {
                    val chevron = Path().apply {
                        moveTo(arrowCenter.x + 12f, arrowCenter.y)
                        lineTo(arrowCenter.x - 8f, arrowCenter.y - 9f)
                        lineTo(arrowCenter.x - 3f, arrowCenter.y)
                        lineTo(arrowCenter.x - 8f, arrowCenter.y + 9f)
                        close()
                    }
                    drawPath(chevron, color = gpsColor)
                }

                // Subtle world watermark labels for iconic districts
                val labelStyle = TextStyle(color = Color.White.copy(alpha = 0.22f), fontSize = 18.sp, fontWeight = FontWeight.Black)
                PrismCityMap.landmarks.filter { it.type == LandmarkType.GARAGE || it.type == LandmarkType.DRIFT_ARENA }.forEach { lm ->
                    val measured = textMeasurer.measure(lm.label, labelStyle)
                    drawText(measured, topLeft = Offset(lm.position.x - measured.size.width / 2f, lm.position.y - 96f))
                }
            }
        }
    }
}

internal fun DrawScope.drawTopDownVehicle(
    pos: Offset,
    headingRad: Float,
    bodyColor: Color,
    accentColor: Color,
    isPlayer: Boolean,
    isNitro: Boolean,
    livery: CarLivery? = null
) {
    val isSuv = livery?.bodyStyle == CarBodyStyle.ARMORED_SUV
    val carLen = if (isSuv) 58f else 54f
    val carWid = if (isSuv) 31f else 28f
    val corner = if (isSuv) 6f else 9f
    rotate(degrees = Math.toDegrees(headingRad.toDouble()).toFloat(), pivot = pos) {
        val left = pos.x - carLen / 2f
        val top = pos.y - carWid / 2f

        // Twin headlight beams pointing along +X
        if (isPlayer) {
            val beamLen = if (isNitro) 128f else 92f
            val beamColor = if (isNitro) TealSecondary else Color(0xFFFFF0C8)
            val beam = Path().apply {
                moveTo(left + carLen - 4f, top + 2f)
                lineTo(left + carLen + beamLen, top - 34f)
                lineTo(left + carLen + beamLen, top + carWid + 34f)
                lineTo(left + carLen - 4f, top + carWid - 2f)
                close()
            }
            drawPath(
                beam,
                brush = Brush.horizontalGradient(
                    colors = listOf(beamColor.copy(alpha = 0.24f), Color.Transparent),
                    startX = left + carLen,
                    endX = left + carLen + beamLen
                )
            )
            // Underglow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf((if (isNitro) TealSecondary else bodyColor).copy(alpha = 0.34f), Color.Transparent),
                    center = pos,
                    radius = 48f
                ),
                radius = 48f,
                center = pos
            )
        }

        // Shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.45f),
            topLeft = Offset(left + 4f, top + 5f),
            size = Size(carLen, carWid),
            cornerRadius = CornerRadius(corner, corner)
        )
        // Chassis
        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(left, top),
            size = Size(carLen, carWid),
            cornerRadius = CornerRadius(corner, corner)
        )
        // Racing stripe for non-SUV player cars
        if (isPlayer && !isSuv) {
            drawRect(accentColor.copy(alpha = 0.72f), Offset(left + 4f, pos.y - 2.5f), Size(carLen - 8f, 5f))
        }
        // Glass cabin
        drawRoundRect(
            color = Color(0xFF0E131D),
            topLeft = Offset(left + (if (isSuv) 6f else 12f), top + 4f),
            size = Size(carLen - (if (isSuv) 18f else 26f), carWid - 8f),
            cornerRadius = CornerRadius(5f, 5f)
        )
        // SUV roof rack
        if (isSuv) {
            drawRoundRect(accentColor, Offset(left + 8f, top + 6f), Size(carLen - 24f, carWid - 12f), CornerRadius(3f, 3f))
            drawLine(Color.White.copy(alpha = 0.35f), Offset(left + 14f, top + 6f), Offset(left + 14f, top + carWid - 6f), strokeWidth = 2f)
            drawLine(Color.White.copy(alpha = 0.35f), Offset(left + 26f, top + 6f), Offset(left + 26f, top + carWid - 6f), strokeWidth = 2f)
        }
        // Rear GT wing on hypercars / drift legend
        if (isPlayer && livery?.hasGtWing == true) {
            val overhang = if (livery.bodyStyle == CarBodyStyle.DRIFT_WING) 3.5f else 1.5f
            drawRoundRect(Color(0xFF171B24), Offset(left + 1f, top - overhang), Size(6f, carWid + overhang * 2f), CornerRadius(2f, 2f))
        }
        // Taillights (-X side)
        drawRect(if (isNitro) TealSecondary else CoralTertiary, Offset(left + 1f, top + 4f), Size(3.5f, 6f))
        drawRect(if (isNitro) TealSecondary else CoralTertiary, Offset(left + 1f, top + carWid - 10f), Size(3.5f, 6f))
        // Headlights (+X side)
        drawRect(Color.White, Offset(left + carLen - 4.5f, top + 4f), Size(3.5f, 6f))
        drawRect(Color.White, Offset(left + carLen - 4.5f, top + carWid - 10f), Size(3.5f, 6f))
    }
}

/**
 * Draws a GTA-style tactical radar minimap showing roads, parks, bay water,
 * buildings, GPS path, landmarks, traffic blips, and rotating player arrow.
 */
internal fun DrawScope.drawRadarMinimap(engine: CityGameEngine) {
    val w = size.width
    val h = size.height
    val mapScale = 0.088f // Zoom factor showing ~1400 world units across radar

    clipRect {
        drawRect(Color(0xFF0A1620))

        translate(left = w / 2f, top = h / 2f) {
            scale(scale = mapScale, pivot = Offset.Zero) {
                translate(left = -engine.carPosition.x, top = -engine.carPosition.y) {
                    drawCityMapGeometry(engine, dotScale = 1f / mapScale)
                }
            }
        }

        // Rotating player directional arrow (always centered)
        val cx = w / 2f
        val cy = h / 2f
        rotate(degrees = Math.toDegrees(engine.carHeadingRad.toDouble()).toFloat() + 90f, pivot = Offset(cx, cy)) {
            val arrow = Path().apply {
                moveTo(cx, cy - 10f)
                lineTo(cx + 8f, cy + 8f)
                lineTo(cx, cy + 4f)
                lineTo(cx - 8f, cy + 8f)
                close()
            }
            drawPath(arrow, color = Color.White)
            drawPath(arrow, color = engine.selectedLivery.bodyColor, style = Stroke(width = 2.4f))
        }
    }
}

/**
 * Draws the full interactive Prism Bay city map used inside the expandable map modal.
 */
internal fun DrawScope.drawFullCityMap(
    engine: CityGameEngine,
    textMeasurer: TextMeasurer,
    zoom: Float,
    pan: Offset
) {
    val w = size.width
    val h = size.height
    val baseScale = minOf(w, h) / CITY_WORLD_SIZE
    val effScale = baseScale * zoom

    drawRect(OceanDeep)

    clipRect {
        translate(left = w / 2f + pan.x, top = h / 2f + pan.y) {
            scale(scale = effScale, pivot = Offset.Zero) {
                translate(left = -CITY_WORLD_SIZE / 2f, top = -CITY_WORLD_SIZE / 2f) {
                    drawCityMapGeometry(engine, dotScale = 1f / effScale)

                    // Player marker
                    val p = engine.carPosition
                    val r = 9f / effScale
                    rotate(degrees = Math.toDegrees(engine.carHeadingRad.toDouble()).toFloat() + 90f, pivot = p) {
                        val arrow = Path().apply {
                            moveTo(p.x, p.y - r * 1.4f)
                            lineTo(p.x + r, p.y + r)
                            lineTo(p.x, p.y + r * 0.45f)
                            lineTo(p.x - r, p.y + r)
                            close()
                        }
                        drawPath(arrow, color = Color.White)
                        drawPath(arrow, color = engine.selectedLivery.bodyColor, style = Stroke(width = 2.2f / effScale))
                    }
                }
            }
        }

        // Crisp screen-space district & landmark labels
        val districtStyle = TextStyle(
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
        PrismCityMap.districts.forEach { d ->
            val sx = w / 2f + pan.x + (d.center.x - CITY_WORLD_SIZE / 2f) * effScale
            val sy = h / 2f + pan.y + (d.center.y - CITY_WORLD_SIZE / 2f) * effScale
            val measured = textMeasurer.measure(d.name, districtStyle)
            drawText(measured, topLeft = Offset(sx - measured.size.width / 2f, sy - measured.size.height / 2f))
        }
    }
}

private fun DrawScope.drawCityMapGeometry(
    engine: CityGameEngine,
    dotScale: Float
) {
    // Landmass silhouette
    val land = PrismCityMap.landBounds
    drawRect(Color(0xFF1A202D), Offset(land.left, land.top), Size(land.width, land.height))
    PrismCityMap.oceanZones.forEach { z ->
        drawRect(OceanShallow, Offset(z.left, z.top), Size(z.width, z.height))
    }
    PrismCityMap.beachStrips.forEach { b ->
        drawRect(SandColor, Offset(b.left, b.top), Size(b.width, b.height))
    }
    PrismCityMap.parks.forEach { p ->
        drawRect(Color(0xFF1F4D3F), Offset(p.rect.left, p.rect.top), Size(p.rect.width, p.rect.height))
        if (p.hasPond) drawCircle(ParkPond, p.pondRadius, p.pondCenter)
    }

    // Road grid (crisp high-contrast radar gray)
    PrismCityMap.verticalRoads.forEach { rx ->
        drawRect(Color(0xFF475166), Offset(rx - ROAD_HALF, 220f), Size(ROAD_WIDTH, if (rx < 680f) 2180f else 2760f))
    }
    PrismCityMap.horizontalRoads.forEach { ry ->
        val leftEdge = if (ry > 2400f) 660f else 220f
        drawRect(Color(0xFF475166), Offset(leftEdge, ry - ROAD_HALF), Size(2980f - leftEdge, ROAD_WIDTH))
    }

    // Building footprints
    PrismCityMap.buildings.forEach { b ->
        drawRect(Color(0xFF283042), Offset(b.rect.left, b.rect.top), Size(b.rect.width, b.rect.height))
    }

    // GPS Route Line
    if (engine.gpsRoute.size >= 2) {
        val gpsColor = if (engine.customWaypoint != null) WaypointMagenta else AmberPrimary
        val path = Path().apply {
            moveTo(engine.gpsRoute.first().x, engine.gpsRoute.first().y)
            for (i in 1 until engine.gpsRoute.size) {
                lineTo(engine.gpsRoute[i].x, engine.gpsRoute[i].y)
            }
        }
        drawPath(
            path = path,
            color = gpsColor,
            style = Stroke(width = 4.2f * dotScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // Traffic blips
    engine.trafficCars.forEach { tc ->
        drawCircle(Color.White.copy(alpha = 0.65f), 2.8f * dotScale, tc.position)
    }

    // Collectibles
    engine.collectibles.forEach { coin ->
        drawCircle(AmberPrimary, 2.8f * dotScale, coin)
    }

    // Landmarks (Garages in Teal, Drift Zone in Amber)
    PrismCityMap.landmarks.filter { it.type == LandmarkType.GARAGE || it.type == LandmarkType.DRIFT_ARENA }.forEach { lm ->
        drawCircle(Color(0xFF0E1014), 6.2f * dotScale, lm.position)
        drawCircle(lm.color, 4.4f * dotScale, lm.position)
    }

    // Active checkpoint beacon
    drawCircle(Color(0xFF0E1014), 7.5f * dotScale, engine.activeCheckpoint.position)
    drawCircle(AmberPrimary, 5.2f * dotScale, engine.activeCheckpoint.position)

    // Custom waypoint pin
    engine.customWaypoint?.let { wp ->
        drawCircle(Color(0xFF0E1014), 8.2f * dotScale, wp)
        drawCircle(WaypointMagenta, 5.8f * dotScale, wp)
    }
}

/**
 * Converts a screen tap on the full interactive city map back into Prism Bay world coordinates.
 */
internal fun mapTapToWorld(
    tapOffset: Offset,
    canvasWidth: Float,
    canvasHeight: Float,
    zoom: Float,
    pan: Offset
): Offset {
    val baseScale = minOf(canvasWidth, canvasHeight) / CITY_WORLD_SIZE
    val effScale = baseScale * zoom
    val wx = (tapOffset.x - canvasWidth / 2f - pan.x) / effScale + CITY_WORLD_SIZE / 2f
    val wy = (tapOffset.y - canvasHeight / 2f - pan.y) / effScale + CITY_WORLD_SIZE / 2f
    return Offset(wx, wy)
}
