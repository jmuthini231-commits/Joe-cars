package com.example.ui.game

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CoralTertiary
import com.example.ui.theme.TealSecondary
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.hypot

const val CITY_WORLD_SIZE = 3200f
const val ROAD_WIDTH = 156f
const val ROAD_HALF = ROAD_WIDTH / 2f

enum class LandmarkType {
    GARAGE,
    DRIFT_ARENA,
    HELIPAD,
    PIER,
    PLAZA
}

data class CityDistrict(
    val name: String,
    val center: Offset,
    val accent: Color
)

data class CityBuilding(
    val rect: Rect,
    val roofColor: Color,
    val trimColor: Color,
    val heightPx: Float,
    val hasNeonTrim: Boolean = false
)

data class CityLandmark(
    val id: String,
    val label: String,
    val position: Offset,
    val type: LandmarkType,
    val color: Color
)

data class CityPark(
    val rect: Rect,
    val hasPond: Boolean = false,
    val pondCenter: Offset = Offset.Zero,
    val pondRadius: Float = 0f
)

/**
 * Fictional coastal city layout for Prism Bay — original open-world map with
 * road grid, districts, ocean bay, beach strip, parks, buildings, and GPS routing.
 */
object PrismCityMap {
    // 5 North-South avenues & 5 East-West boulevards create a crisp drivable grid
    val verticalRoads = listOf(420f, 1020f, 1620f, 2220f, 2780f)
    val horizontalRoads = listOf(420f, 1020f, 1620f, 2220f, 2780f)

    // Drivable island shoreline bounds (ocean wraps outside)
    val landBounds = Rect(200f, 200f, 3000f, 3000f)

    // South-east coastal bay cutout for authentic coastal city silhouette
    val oceanZones = listOf(
        Rect(0f, 0f, CITY_WORLD_SIZE, 200f),
        Rect(0f, 3000f, CITY_WORLD_SIZE, CITY_WORLD_SIZE),
        Rect(0f, 200f, 200f, 3000f),
        Rect(3000f, 200f, CITY_WORLD_SIZE, 3000f),
        // Scenic bay inlet on bottom-west edge
        Rect(200f, 2400f, 660f, 3000f)
    )

    val beachStrips = listOf(
        Rect(200f, 2290f, 880f, 2420f),
        Rect(650f, 2380f, 770f, 3000f)
    )

    val parks = listOf(
        CityPark(
            rect = Rect(1120f, 1120f, 1520f, 1520f),
            hasPond = true,
            pondCenter = Offset(1320f, 1320f),
            pondRadius = 92f
        ),
        CityPark(
            rect = Rect(1720f, 520f, 2120f, 920f),
            hasPond = false
        ),
        CityPark(
            rect = Rect(520f, 1720f, 920f, 2120f),
            hasPond = true,
            pondCenter = Offset(720f, 1920f),
            pondRadius = 66f
        )
    )

    val districts = listOf(
        CityDistrict("NORTH HEIGHTS", Offset(720f, 620f), Color(0xFF9AA3B5)),
        CityDistrict("CENTRAL PLAZA", Offset(1320f, 1320f), TealSecondary),
        CityDistrict("DOWNTOWN CORE", Offset(1920f, 1920f), AmberPrimary),
        CityDistrict("AMBER BEACH", Offset(720f, 2560f), AmberPrimary),
        CityDistrict("TEAL HARBOR", Offset(2520f, 2520f), TealSecondary),
        CityDistrict("INDUSTRIAL DOCKS", Offset(2520f, 1320f), CoralTertiary)
    )

    val landmarks = listOf(
        CityLandmark("garage_central", "GARAGE", Offset(1020f, 1620f), LandmarkType.GARAGE, TealSecondary),
        CityLandmark("garage_east", "GARAGE", Offset(2780f, 1020f), LandmarkType.GARAGE, TealSecondary),
        CityLandmark("drift_arena", "DRIFT ZONE", Offset(2500f, 720f), LandmarkType.DRIFT_ARENA, AmberPrimary),
        CityLandmark("helipad", "HELIPAD", Offset(1920f, 1320f), LandmarkType.HELIPAD, Color(0xFF72F2EB)),
        CityLandmark("pier", "BAY PIER", Offset(720f, 2220f), LandmarkType.PIER, AmberPrimary),
        CityLandmark("plaza", "SKY TOWER", Offset(1920f, 1920f), LandmarkType.PLAZA, CoralTertiary)
    )

    // Pre-built city blocks avoiding roads, parks, and bay water
    val buildings: List<CityBuilding> = buildCityBlocks()

    // Non-drivable solid rects for collision response (buildings + water inlet)
    val solidObstacles: List<Rect> = buildList {
        buildings.forEach { add(it.rect) }
        add(Rect(200f, 2440f, 620f, 3000f)) // Deep bay water blocker
    }

    // Road graph nodes (intersections) for real shortest-path GPS routing
    val intersections: List<Offset> = buildList {
        for (x in verticalRoads) {
            for (y in horizontalRoads) {
                // Skip intersection submerged inside bay inlet
                if (x < 680f && y > 2400f) continue
                add(Offset(x, y))
            }
        }
    }

    private fun buildCityBlocks(): List<CityBuilding> {
        val list = mutableListOf<CityBuilding>()
        val blockBoundsX = listOf(
            520f to 920f,
            1120f to 1520f,
            1720f to 2120f,
            2320f to 2680f
        )
        val blockBoundsY = listOf(
            520f to 920f,
            1120f to 1520f,
            1720f to 2120f,
            2320f to 2680f
        )

        val palette = listOf(
            Color(0xFF232938),
            Color(0xFF2A3142),
            Color(0xFF202533),
            Color(0xFF2F3547)
        )

        blockBoundsX.forEachIndexed { bx, (left, right) ->
            blockBoundsY.forEachIndexed { by, (top, bottom) ->
                val blockRect = Rect(left, top, right, bottom)

                // Skip parks
                if (parks.any { it.rect.overlaps(blockRect) }) return@forEachIndexed
                // Skip bay beach block (SW corner)
                if (bx == 0 && by == 3) return@forEachIndexed
                // Keep NE block open as a drift arena plaza with small corner grandstands
                if (bx == 3 && by == 0) {
                    list.add(
                        CityBuilding(
                            rect = Rect(left + 12f, top + 12f, left + 120f, top + 74f),
                            roofColor = Color(0xFF2B2E3C),
                            trimColor = AmberPrimary,
                            heightPx = 14f,
                            hasNeonTrim = true
                        )
                    )
                    return@forEachIndexed
                }

                // Downtown high-rises get bright neon rooftop trims
                val isDowntown = (bx == 2 && by == 2) || (bx == 2 && by == 1) || (bx == 1 && by == 2)
                val trim = when {
                    (bx + by) % 3 == 0 -> AmberPrimary
                    (bx + by) % 3 == 1 -> TealSecondary
                    else -> CoralTertiary
                }

                val midX = (left + right) / 2f
                val midY = (top + bottom) / 2f
                val pad = 16f
                val gap = 14f

                if (bx == 2 && by == 2) {
                    // Iconic Sky Tower centerpiece
                    list.add(
                        CityBuilding(
                            rect = Rect(left + 26f, top + 26f, right - 26f, bottom - 26f),
                            roofColor = Color(0xFF31394F),
                            trimColor = AmberPrimary,
                            heightPx = 30f,
                            hasNeonTrim = true
                        )
                    )
                } else {
                    // 4 crisp courtyard sub-buildings per block
                    val subRects = listOf(
                        Rect(left + pad, top + pad, midX - gap, midY - gap),
                        Rect(midX + gap, top + pad, right - pad, midY - gap),
                        Rect(left + pad, midY + gap, midX - gap, bottom - pad),
                        Rect(midX + gap, midY + gap, right - pad, bottom - pad)
                    )
                    subRects.forEachIndexed { idx, rect ->
                        if (bx == 1 && by == 2 && idx == 0) return@forEachIndexed // Central plaza open pocket
                        val isTall = isDowntown || (bx + by + idx) % 4 == 0
                        list.add(
                            CityBuilding(
                                rect = rect,
                                roofColor = palette[(bx * 3 + by * 5 + idx) % palette.size],
                                trimColor = if ((idx + bx) % 2 == 0) trim else Color(0xFF475166),
                                heightPx = if (isTall) 22f else 12f,
                                hasNeonTrim = isDowntown && idx % 2 == 0
                            )
                        )
                    }
                }
            }
        }
        return list
    }

    fun isOnRoad(pos: Offset): Boolean {
        val onV = verticalRoads.any { rx -> abs(pos.x - rx) <= ROAD_HALF }
        val onH = horizontalRoads.any { ry -> abs(pos.y - ry) <= ROAD_HALF }
        return onV || onH
    }

    fun randomRoadPoint(seedOffset: Int = 0): Offset {
        val list = intersections
        val idx = ((seedOffset * 7 + (Math.random() * list.size).toInt()) % list.size + list.size) % list.size
        return list[idx]
    }

    fun nearestIntersection(pos: Offset): Offset =
        intersections.minByOrNull { hypot(it.x - pos.x, it.y - pos.y) } ?: intersections.first()

    /**
     * Computes a shortest-path GPS polyline along the Prism Bay road network using Dijkstra.
     */
    fun computeGpsRoute(start: Offset, destination: Offset): List<Offset> {
        val nodes = intersections
        if (nodes.isEmpty()) return listOf(start, destination)
        val startNode = nearestIntersection(start)
        val endNode = nearestIntersection(destination)
        if (startNode == endNode) return listOf(start, destination)

        val dist = mutableMapOf<Offset, Float>()
        val prev = mutableMapOf<Offset, Offset>()
        val pq = PriorityQueue<Pair<Offset, Float>>(compareBy { it.second })

        dist[startNode] = 0f
        pq.add(startNode to 0f)

        while (pq.isNotEmpty()) {
            val (cur, curDist) = pq.poll() ?: break
            if (cur == endNode) break
            if (curDist > (dist[cur] ?: Float.MAX_VALUE)) continue

            for (neighbor in neighborsOf(cur)) {
                val weight = hypot(neighbor.x - cur.x, neighbor.y - cur.y)
                val nextDist = curDist + weight
                if (nextDist < (dist[neighbor] ?: Float.MAX_VALUE)) {
                    dist[neighbor] = nextDist
                    prev[neighbor] = cur
                    pq.add(neighbor to nextDist)
                }
            }
        }

        val path = mutableListOf<Offset>()
        var step: Offset? = endNode
        while (step != null) {
            path.add(step)
            step = prev[step]
        }
        path.reverse()

        if (path.isEmpty() || path.first() != startNode) {
            return listOf(start, destination)
        }
        return buildList {
            add(start)
            addAll(path)
            add(destination)
        }
    }

    private fun neighborsOf(node: Offset): List<Offset> {
        val result = mutableListOf<Offset>()
        // Same vertical avenue (closest above/below)
        intersections.filter { it.x == node.x && it.y < node.y }.maxByOrNull { it.y }?.let { result.add(it) }
        intersections.filter { it.x == node.x && it.y > node.y }.minByOrNull { it.y }?.let { result.add(it) }
        // Same horizontal boulevard (closest left/right)
        intersections.filter { it.y == node.y && it.x < node.x }.maxByOrNull { it.x }?.let { result.add(it) }
        intersections.filter { it.y == node.y && it.x > node.x }.minByOrNull { it.x }?.let { result.add(it) }
        return result
    }
}
