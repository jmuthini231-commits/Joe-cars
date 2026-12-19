package com.example.ui.game

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CoralTertiary
import com.example.ui.theme.TealSecondary
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class CityTrafficCar(
    val id: Long,
    val position: Offset,
    val headingRad: Float,
    val speed: Float,
    val color: Color,
    val roofColor: Color,
    val axisHorizontal: Boolean,
    val direction: Float // +1 or -1
)

data class CitySkidMark(
    val start: Offset,
    val end: Offset,
    val alpha: Float
)

data class CityParticle(
    val position: Offset,
    val velocity: Offset,
    val life: Float,
    val maxLife: Float,
    val size: Float,
    val color: Color
)

data class CityCheckpoint(
    val position: Offset,
    val label: String,
    val reward: Int
)

/**
 * Top-down open-world 2D car simulation for Prism Bay.
 * Supports smooth drift physics, nitro overdrive, custom GPS waypoints,
 * AI traffic cruising avenues, repair garages, checkpoints, and radar blips.
 */
class CityGameEngine(
    initialLivery: CarLivery = CarLivery.AMBER_GT
) {
    var selectedLivery: CarLivery = initialLivery
        private set

    // Car state in world units
    var carPosition: Offset = Offset(1020f, 1620f)
        private set
    var carHeadingRad: Float = -PI.toFloat() / 2f // Facing North
        private set
    var velocity: Offset = Offset.Zero
        private set
    var displayedKmh: Int = 0
        private set

    // Controls
    var steerInput: Float = 0f // -1 left, +1 right
    var throttleInput: Float = 0f // +1 gas, -1 brake/reverse
    var handbrakeHeld: Boolean = false

    // Status & progression
    var health: Float = 100f
        private set
    var nitroCharge: Float = 0.7f
        private set
    var nitroTimer: Float = 0f
        private set
    var score: Int = 0
        private set
    var checkpointsCleared: Int = 0
        private set
    var driftPointsBank: Float = 0f
        private set
    var coinsCollected: Int = 0
        private set
    var activeDistrictName: String = "CENTRAL PLAZA"
        private set
    var statusToast: String? = null
        private set
    private var statusToastTimer: Float = 0f

    // GPS Waypoint & Active Checkpoint
    var customWaypoint: Offset? = null
        private set
    var activeCheckpoint: CityCheckpoint = nextCheckpoint(exclude = carPosition)
        private set
    var gpsRoute: List<Offset> = emptyList()
        private set
    private var routeRecalcTimer: Float = 0f

    // World entities
    val trafficCars: MutableList<CityTrafficCar> = mutableListOf()
    val collectibles: MutableList<Offset> = mutableListOf()
    val skidMarks: MutableList<CitySkidMark> = mutableListOf()
    val particles: MutableList<CityParticle> = mutableListOf()

    var timeSeconds: Float = 0f
        private set
    var shakeIntensity: Float = 0f
        private set

    private var prevRearLeft: Offset? = null
    private var prevRearRight: Offset? = null
    private var smokeTimer = 0f
    private var hitCooldown = 0f
    private var repairCooldown = 0f

    init {
        resetWorld()
    }

    fun selectLivery(livery: CarLivery) {
        selectedLivery = livery
    }

    fun resetWorld() {
        carPosition = Offset(1020f, 1620f)
        carHeadingRad = -PI.toFloat() / 2f
        velocity = Offset.Zero
        displayedKmh = 0
        health = 100f
        nitroCharge = 0.8f
        nitroTimer = 0f
        score = 0
        checkpointsCleared = 0
        driftPointsBank = 0f
        coinsCollected = 0
        customWaypoint = null
        skidMarks.clear()
        particles.clear()
        trafficCars.clear()
        collectibles.clear()
        prevRearLeft = null
        prevRearRight = null
        activeCheckpoint = nextCheckpoint(exclude = carPosition)
        spawnTraffic()
        spawnCollectibles()
        recalculateRoute()
        setToast("Tap the Radar Map to set a GPS waypoint!")
    }

    fun setWaypoint(worldPos: Offset) {
        val clamped = Offset(
            worldPos.x.coerceIn(PrismCityMap.landBounds.left + 80f, PrismCityMap.landBounds.right - 80f),
            worldPos.y.coerceIn(PrismCityMap.landBounds.top + 80f, PrismCityMap.landBounds.bottom - 80f)
        )
        customWaypoint = clamped
        recalculateRoute()
        setToast("GPS route set")
    }

    fun clearWaypoint() {
        customWaypoint = null
        recalculateRoute()
        setToast("GPS switched to checkpoint")
    }

    fun activateNitro(): Boolean {
        if (nitroTimer > 0f || nitroCharge < 0.30f) return false
        nitroTimer = 2.0f + nitroCharge * 1.8f
        nitroCharge = 0f
        shakeIntensity = maxOf(shakeIntensity, 0.35f)
        setToast("NITRO BOOST!")
        return true
    }

    fun step(rawDt: Float, onEvent: (GameEvent) -> Unit) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        timeSeconds += dt
        if (hitCooldown > 0f) hitCooldown -= dt
        if (repairCooldown > 0f) repairCooldown -= dt
        if (statusToastTimer > 0f) {
            statusToastTimer -= dt
            if (statusToastTimer <= 0f) statusToast = null
        }
        shakeIntensity = (shakeIntensity - dt * 2.5f).coerceAtLeast(0f)

        val isNitro = nitroTimer > 0f
        if (isNitro) {
            nitroTimer = (nitroTimer - dt).coerceAtLeast(0f)
        } else {
            nitroCharge = (nitroCharge + dt * 0.03f * selectedLivery.nitroGainMult).coerceAtMost(1f)
        }

        // Basis vectors along car heading
        val fx = cos(carHeadingRad)
        val fy = sin(carHeadingRad)
        val rx = -fy
        val ry = fx

        val forwardSpeed = velocity.x * fx + velocity.y * fy
        val lateralSpeed = velocity.x * rx + velocity.y * ry

        // Livery tuning driven by the selected supercar's real stats
        val maxSpeed = 580f * selectedLivery.maxSpeedMult * (if (isNitro) 1.48f else 1f)
        val accelRate = (if (isNitro) 860f else 480f) * selectedLivery.accelMult
        val steeringRate = 2.75f * selectedLivery.agilityMult

        // Effective forward acceleration
        var newForward = forwardSpeed
        if (isNitro) {
            newForward += accelRate * dt
        } else if (throttleInput > 0f) {
            newForward += accelRate * throttleInput * dt
        } else if (throttleInput < 0f) {
            newForward += (if (newForward > 20f) 620f else 280f) * throttleInput * dt
        } else {
            // Smooth coasting drag
            newForward *= (1f - dt * 1.45f).coerceAtLeast(0f)
        }

        // Slight off-road grass/sand slowdown when not on asphalt
        val onRoad = PrismCityMap.isOnRoad(carPosition)
        val effectiveMax = if (onRoad || isNitro) maxSpeed else maxSpeed * 0.72f
        newForward = newForward.coerceIn(-210f, effectiveMax)

        // Steering scales naturally with speed and flips in reverse
        val speedFactor = (abs(newForward) / 170f).coerceIn(0f, 1f)
        val reverseFlip = if (newForward >= -5f) 1f else -1f
        val driftTurnBoost = if (handbrakeHeld) 1.38f else 1f
        carHeadingRad += steerInput * steeringRate * speedFactor * driftTurnBoost * reverseFlip * dt

        // Lateral tire grip (drifting lets the rear kick out!)
        val grip = if (handbrakeHeld) 1.8f else if (onRoad) 6.2f else 3.8f
        val newLateral = lateralSpeed * (1f - grip * dt).coerceAtLeast(0f)

        val nfx = cos(carHeadingRad)
        val nfy = sin(carHeadingRad)
        val nrx = -nfy
        val nry = nfx

        velocity = Offset(
            nfx * newForward + nrx * newLateral,
            nfy * newForward + nry * newLateral
        )

        val nextPos = Offset(
            (carPosition.x + velocity.x * dt).coerceIn(220f, CITY_WORLD_SIZE - 220f),
            (carPosition.y + velocity.y * dt).coerceIn(220f, CITY_WORLD_SIZE - 220f)
        )
        carPosition = resolveBuildingCollisions(nextPos)
        displayedKmh = (hypot(velocity.x, velocity.y) * 0.34f).toInt().coerceIn(0, 320)

        // Award drift combo points when sliding sideways fast
        val isDrifting = (abs(lateralSpeed) > 62f && abs(newForward) > 130f) || (handbrakeHeld && abs(newForward) > 120f)
        if (isDrifting) {
            driftPointsBank += abs(lateralSpeed) * dt * 0.4f
            nitroCharge = (nitroCharge + dt * 0.08f).coerceAtMost(1f)
        } else if (driftPointsBank > 0f) {
            val banked = driftPointsBank.toInt()
            if (banked >= 25) {
                score += banked
                setToast("DRIFT +$banked")
            }
            driftPointsBank = 0f
        }

        // Emit skid marks & tire smoke / nitro flames
        emitSkidsAndParticles(isDrifting, isNitro, nfx, nfy, nrx, nry, dt)

        // Update current district label
        PrismCityMap.districts.minByOrNull {
            hypot(it.center.x - carPosition.x, it.center.y - carPosition.y)
        }?.let { activeDistrictName = it.name }

        // Check active waypoint arrival
        customWaypoint?.let { wp ->
            if (hypot(carPosition.x - wp.x, carPosition.y - wp.y) < 105f) {
                customWaypoint = null
                recalculateRoute()
                setToast("Arrived at GPS destination!")
                onEvent(GameEvent.COIN)
            }
        }

        // Check active checkpoint arrival
        if (hypot(carPosition.x - activeCheckpoint.position.x, carPosition.y - activeCheckpoint.position.y) < 108f) {
            checkpointsCleared += 1
            score += activeCheckpoint.reward
            nitroCharge = (nitroCharge + 0.35f).coerceAtMost(1f)
            burstWorldParticles(activeCheckpoint.position, AmberPrimary, 16)
            setToast("CHECKPOINT +${activeCheckpoint.reward}!")
            activeCheckpoint = nextCheckpoint(exclude = activeCheckpoint.position)
            recalculateRoute()
            onEvent(GameEvent.NEAR_MISS)
        }

        // Check Garage auto-repair
        if (repairCooldown <= 0f && health < 100f) {
            val nearGarage = PrismCityMap.landmarks.any {
                it.type == LandmarkType.GARAGE &&
                    hypot(it.position.x - carPosition.x, it.position.y - carPosition.y) < 115f
            }
            if (nearGarage) {
                health = 100f
                repairCooldown = 4f
                burstWorldParticles(carPosition, TealSecondary, 14)
                setToast("GARAGE: REPAIRED 100%")
                onEvent(GameEvent.SHIELD_PICKUP)
            }
        }

        // Check coin collectibles
        val coinIter = collectibles.iterator()
        while (coinIter.hasNext()) {
            val coin = coinIter.next()
            if (hypot(coin.x - carPosition.x, coin.y - carPosition.y) < 46f) {
                coinsCollected += 1
                score += 50
                nitroCharge = (nitroCharge + 0.08f).coerceAtMost(1f)
                burstWorldParticles(coin, AmberPrimary, 8)
                coinIter.remove()
                onEvent(GameEvent.COIN)
            }
        }
        if (collectibles.size < 8) {
            spawnCollectibles()
        }

        // Update AI city traffic
        updateTraffic(dt, onEvent)

        // Update particles
        val pIter = particles.listIterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            val life = p.life + dt
            if (life >= p.maxLife) {
                pIter.remove()
            } else {
                pIter.set(p.copy(position = p.position + p.velocity * dt, life = life))
            }
        }

        // Refresh GPS line smoothly as player drives around corners
        routeRecalcTimer -= dt
        if (routeRecalcTimer <= 0f) {
            routeRecalcTimer = 0.35f
            recalculateRoute()
        }
    }

    private fun resolveBuildingCollisions(pos: Offset): Offset {
        var x = pos.x
        var y = pos.y
        val carRadius = 21f
        for (rect in PrismCityMap.solidObstacles) {
            val closestX = x.coerceIn(rect.left, rect.right)
            val closestY = y.coerceIn(rect.top, rect.bottom)
            val dx = x - closestX
            val dy = y - closestY
            val dist = hypot(dx, dy)
            if (dist < carRadius) {
                if (dist > 0.001f) {
                    val push = carRadius - dist
                    x += (dx / dist) * push
                    y += (dy / dist) * push
                } else {
                    y = rect.top - carRadius
                }
                val impact = hypot(velocity.x, velocity.y)
                if (impact > 140f && hitCooldown <= 0f) {
                    hitCooldown = 0.35f
                    shakeIntensity = maxOf(shakeIntensity, 0.35f)
                    health = (health - 6f * selectedLivery.damageTakenMult).coerceAtLeast(15f)
                    burstWorldParticles(Offset(closestX, closestY), AmberPrimary, 8)
                }
                velocity = velocity * 0.45f
            }
        }
        return Offset(x, y)
    }

    private fun emitSkidsAndParticles(
        isDrifting: Boolean,
        isNitro: Boolean,
        fx: Float,
        fy: Float,
        rx: Float,
        ry: Float,
        dt: Float
    ) {
        val rearCenter = Offset(carPosition.x - fx * 18f, carPosition.y - fy * 18f)
        val rl = Offset(rearCenter.x - rx * 10f, rearCenter.y - ry * 10f)
        val rr = Offset(rearCenter.x + rx * 10f, rearCenter.y + ry * 10f)

        if (isDrifting) {
            val oldRl = prevRearLeft
            val oldRr = prevRearRight
            if (oldRl != null && oldRr != null && hypot(rl.x - oldRl.x, rl.y - oldRl.y) < 40f) {
                skidMarks.add(CitySkidMark(oldRl, rl, 0.45f))
                skidMarks.add(CitySkidMark(oldRr, rr, 0.45f))
                while (skidMarks.size > 180) {
                    skidMarks.removeAt(0)
                }
            }
        }
        prevRearLeft = rl
        prevRearRight = rr

        smokeTimer -= dt
        if (smokeTimer <= 0f && (isDrifting || isNitro)) {
            smokeTimer = if (isNitro) 0.03f else 0.06f
            if (isDrifting) {
                particles.add(CityParticle(rl, Offset((Random.nextFloat() - 0.5f) * 35f, (Random.nextFloat() - 0.5f) * 35f), 0f, 0.42f, 10f, Color(0x88E2E8F0)))
                particles.add(CityParticle(rr, Offset((Random.nextFloat() - 0.5f) * 35f, (Random.nextFloat() - 0.5f) * 35f), 0f, 0.42f, 10f, Color(0x88E2E8F0)))
            }
            if (isNitro) {
                particles.add(CityParticle(rearCenter, Offset(-fx * 120f + (Random.nextFloat() - 0.5f) * 40f, -fy * 120f + (Random.nextFloat() - 0.5f) * 40f), 0f, 0.25f, 11f, if (Random.nextBoolean()) TealSecondary else AmberPrimary))
            }
        }
    }

    private fun updateTraffic(dt: Float, onEvent: (GameEvent) -> Unit) {
        val iter = trafficCars.listIterator()
        while (iter.hasNext()) {
            val car = iter.next()
            var x = car.position.x
            var y = car.position.y
            var dir = car.direction
            var heading = car.headingRad

            if (car.axisHorizontal) {
                x += car.speed * dir * dt
                if (x > 2860f) { dir = -1f; heading = PI.toFloat() }
                if (x < 340f || (y > 2400f && x < 740f)) { dir = 1f; heading = 0f }
            } else {
                y += car.speed * dir * dt
                if (y > 2860f || (x < 680f && y > 2360f)) { dir = -1f; heading = -PI.toFloat() / 2f }
                if (y < 340f) { dir = 1f; heading = PI.toFloat() / 2f }
            }

            val updated = car.copy(position = Offset(x, y), direction = dir, headingRad = heading)
            iter.set(updated)

            // Player vs AI traffic bump
            val dist = hypot(carPosition.x - x, carPosition.y - y)
            if (dist < 38f && hitCooldown <= 0f) {
                hitCooldown = 0.5f
                if (nitroTimer > 0f) {
                    score += 80
                    burstWorldParticles(Offset(x, y), TealSecondary, 12)
                    setToast("NITRO BUMP +80")
                    onEvent(GameEvent.NITRO_SMASH)
                } else {
                    velocity = velocity * 0.4f
                    health = (health - 10f * selectedLivery.damageTakenMult).coerceAtLeast(15f)
                    shakeIntensity = maxOf(shakeIntensity, 0.55f)
                    burstWorldParticles(Offset(x, y), CoralTertiary, 10)
                    onEvent(GameEvent.SHIELD_BREAK)
                }
            }
        }
    }

    private fun spawnTraffic() {
        val colors = listOf(
            Color(0xFF3E4A5E) to Color(0xFF283140),
            Color(0xFF5A3F6E) to Color(0xFF3B2849),
            Color(0xFF3E615A) to Color(0xFF27403B),
            Color(0xFF6B4B3E) to Color(0xFF473026)
        )
        var id = 1L
        PrismCityMap.horizontalRoads.forEachIndexed { idx, ry ->
            val (body, roof) = colors[idx % colors.size]
            trafficCars.add(
                CityTrafficCar(
                    id = id++,
                    position = Offset(600f + idx * 420f, ry + 34f),
                    headingRad = 0f,
                    speed = 115f + idx * 14f,
                    color = body,
                    roofColor = roof,
                    axisHorizontal = true,
                    direction = 1f
                )
            )
        }
        PrismCityMap.verticalRoads.forEachIndexed { idx, rx ->
            val (body, roof) = colors[(idx + 2) % colors.size]
            trafficCars.add(
                CityTrafficCar(
                    id = id++,
                    position = Offset(rx - 34f, 650f + idx * 380f),
                    headingRad = -PI.toFloat() / 2f,
                    speed = 120f + idx * 12f,
                    color = body,
                    roofColor = roof,
                    axisHorizontal = false,
                    direction = -1f
                )
            )
        }
    }

    private fun spawnCollectibles() {
        repeat(16 - collectibles.size) {
            val pt = PrismCityMap.randomRoadPoint(it + collectibles.size)
            val jitter = Offset((Random.nextFloat() - 0.5f) * 60f, (Random.nextFloat() - 0.5f) * 60f)
            collectibles.add(pt + jitter)
        }
    }

    private fun nextCheckpoint(exclude: Offset): CityCheckpoint {
        val candidates = PrismCityMap.intersections.filter { hypot(it.x - exclude.x, it.y - exclude.y) > 700f }
        val target = if (candidates.isNotEmpty()) candidates.random() else PrismCityMap.intersections.random()
        val district = PrismCityMap.districts.minByOrNull {
            hypot(it.center.x - target.x, it.center.y - target.y)
        }?.name ?: "CHECKPOINT"
        return CityCheckpoint(position = target, label = district, reward = 250)
    }

    private fun recalculateRoute() {
        val destination = customWaypoint ?: activeCheckpoint.position
        gpsRoute = PrismCityMap.computeGpsRoute(carPosition, destination)
    }

    private fun burstWorldParticles(origin: Offset, color: Color, count: Int) {
        if (particles.size > 120) return
        repeat(count) {
            val a = Random.nextFloat() * 2f * PI.toFloat()
            val spd = 70f + Random.nextFloat() * 190f
            particles.add(
                CityParticle(
                    position = origin,
                    velocity = Offset(cos(a) * spd, sin(a) * spd),
                    life = 0f,
                    maxLife = 0.45f,
                    size = 7f + Random.nextFloat() * 6f,
                    color = color
                )
            )
        }
    }

    private fun setToast(msg: String) {
        statusToast = msg
        statusToastTimer = 2.6f
    }

    fun activeDestination(): Offset = customWaypoint ?: activeCheckpoint.position

    fun distanceToDestinationMeters(): Int =
        (hypot(activeDestination().x - carPosition.x, activeDestination().y - carPosition.y) * 0.28f).toInt()
}
