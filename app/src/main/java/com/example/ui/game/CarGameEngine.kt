package com.example.ui.game

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CoralTertiary
import com.example.ui.theme.TealSecondary
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

const val LANE_COUNT = 4
const val PLAYER_Y_NORM = 0.77f

enum class GameEvent {
    LANE_SHIFT,
    COIN,
    NITRO_PICKUP,
    SHIELD_PICKUP,
    NEAR_MISS,
    NITRO_START,
    NITRO_SMASH,
    SHIELD_BREAK,
    CRASH
}

/**
 * Pure Kotlin real-time simulation engine for Prism Drift.
 * All spatial coordinates are normalized so physics feel identical across phones, foldables, and tablets.
 */
class CarGameEngine(
    initialLivery: CarLivery = CarLivery.AMBER_GT
) {
    var phase: GamePhase = GamePhase.MENU
        private set

    var selectedLivery: CarLivery = initialLivery
        private set

    // Player kinematics
    var targetLane: Int = 1
        private set
    var playerLanePos: Float = 1f
        private set
    var playerTiltRad: Float = 0f
        private set

    // Progression & telemetry
    var score: Float = 0f
        private set
    var distanceMeters: Float = 0f
        private set
    var coinsCollected: Int = 0
        private set
    var nearMissCount: Int = 0
        private set
    var comboMultiplier: Int = 1
        private set
    var comboTimer: Float = 0f
        private set
    var bestScoreBeforeRun: Int = 0
        private set
    var isNewBest: Boolean = false
        private set

    // Speed & road scroll (in normalized screen heights per second)
    var roadScroll: Float = 0f
        private set
    var currentSpeedNorm: Float = 0.56f
        private set
    var displayedKmh: Int = 92
        private set

    // Power-ups & juice
    var nitroCharge: Float = 0.45f // 0..1
        private set
    var nitroActiveTimer: Float = 0f
        private set
    var hasShield: Boolean = false
        private set
    var hitInvulnTimer: Float = 0f
        private set
    var shakeIntensity: Float = 0f
        private set
    var flashAlpha: Float = 0f
        private set
    var flashColor: Color = CoralTertiary
        private set

    // Entities
    val traffic: MutableList<TrafficEntity> = mutableListOf()
    val pickups: MutableList<PickupEntity> = mutableListOf()
    val particles: MutableList<Particle> = mutableListOf()
    val callouts: MutableList<FloatingCallout> = mutableListOf()

    private var nextEntityId = 1L
    private var spawnTimer = 0.65f
    private var pickupSpawnTimer = 0.85f
    private var tireSmokeTimer = 0f
    private var elapsedPlayTime = 0f
    private var runTimeSeconds = 0f

    // Normalized collision half-dimensions expressed in lane units / screen-height units
    private val playerHalfLane = 0.25f
    private val playerHalfY = 0.044f

    fun selectLivery(livery: CarLivery) {
        selectedLivery = livery
    }

    fun startRun(currentBestScore: Int) {
        phase = GamePhase.PLAYING
        bestScoreBeforeRun = currentBestScore
        isNewBest = false
        targetLane = 1
        playerLanePos = 1f
        playerTiltRad = 0f
        score = 0f
        distanceMeters = 0f
        coinsCollected = 0
        nearMissCount = 0
        comboMultiplier = 1
        comboTimer = 0f
        currentSpeedNorm = 0.58f
        nitroCharge = 0.55f
        nitroActiveTimer = 0f
        hasShield = false
        hitInvulnTimer = 0f
        shakeIntensity = 0f
        flashAlpha = 0f
        spawnTimer = 0.55f
        pickupSpawnTimer = 0.7f
        elapsedPlayTime = 0f
        traffic.clear()
        pickups.clear()
        particles.clear()
        callouts.clear()
    }

    fun pause() {
        if (phase == GamePhase.PLAYING) {
            phase = GamePhase.PAUSED
        }
    }

    fun resume() {
        if (phase == GamePhase.PAUSED) {
            phase = GamePhase.PLAYING
        }
    }

    fun returnToMenu() {
        phase = GamePhase.MENU
        traffic.clear()
        pickups.clear()
        particles.clear()
        callouts.clear()
        nitroActiveTimer = 0f
        shakeIntensity = 0f
        flashAlpha = 0f
        playerTiltRad = 0f
    }

    fun shiftLane(delta: Int, onEvent: (GameEvent) -> Unit) {
        if (phase != GamePhase.PLAYING) return
        val next = (targetLane + delta).coerceIn(0, LANE_COUNT - 1)
        if (next != targetLane) {
            targetLane = next
            onEvent(GameEvent.LANE_SHIFT)
        }
    }

    fun activateNitro(onEvent: (GameEvent) -> Unit): Boolean {
        if (phase != GamePhase.PLAYING) return false
        if (nitroActiveTimer > 0f || nitroCharge < 0.35f) return false
        nitroActiveTimer = 2.0f + nitroCharge * 2.2f
        nitroCharge = 0f
        flashAlpha = 0.24f
        flashColor = TealSecondary
        shakeIntensity = maxOf(shakeIntensity, 0.45f)
        addCallout("NITRO OVERDRIVE!", laneCenterX(playerLanePos), PLAYER_Y_NORM - 0.08f, TealSecondary)
        onEvent(GameEvent.NITRO_START)
        return true
    }

    fun step(rawDt: Float, onEvent: (GameEvent) -> Unit) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        runTimeSeconds += dt

        // Decay screen feedback even on pause/game over visuals
        shakeIntensity = (shakeIntensity - dt * 2.8f).coerceAtLeast(0f)
        flashAlpha = (flashAlpha - dt * 1.4f).coerceAtLeast(0f)

        updateParticles(dt)
        updateCallouts(dt)

        if (phase == GamePhase.MENU) {
            // Smooth idle cruise along the neon highway behind the garage overlay
            val cruise = 0.42f
            roadScroll = (roadScroll + cruise * dt) % 1000f
            displayedKmh = 96
            // Gentle sway so the car feels alive
            playerLanePos = 1.5f + sin(runTimeSeconds * 0.7f) * 0.42f
            playerTiltRad = cos(runTimeSeconds * 0.7f) * 0.045f
            return
        }

        if (phase != GamePhase.PLAYING) return

        elapsedPlayTime += dt
        if (hitInvulnTimer > 0f) hitInvulnTimer = (hitInvulnTimer - dt).coerceAtLeast(0f)

        // Combo decay
        if (comboTimer > 0f) {
            comboTimer -= dt
            if (comboTimer <= 0f) {
                comboMultiplier = 1
            }
        }

        // Progressive highway speed ramp tuned to selected supercar
        val difficultyFactor = (elapsedPlayTime / 75f).coerceIn(0f, 1f)
        val baseSpeed = (0.56f + difficultyFactor * 0.56f) * selectedLivery.maxSpeedMult
        val isNitro = nitroActiveTimer > 0f
        if (isNitro) {
            nitroActiveTimer = (nitroActiveTimer - dt).coerceAtLeast(0f)
            if (nitroActiveTimer == 0f) {
                hitInvulnTimer = 0.65f
            }
        } else {
            nitroCharge = (nitroCharge + dt * 0.032f * selectedLivery.nitroGainMult).coerceAtMost(1f)
        }

        val targetSpeed = if (isNitro) baseSpeed * 1.62f else baseSpeed
        currentSpeedNorm += (targetSpeed - currentSpeedNorm) * (dt * 6f).coerceAtMost(1f)
        displayedKmh = (currentSpeedNorm * 225f).toInt().coerceIn(85, 380)

        roadScroll = (roadScroll + currentSpeedNorm * dt) % 1000f
        distanceMeters += currentSpeedNorm * dt * 62f
        val scoreRate = currentSpeedNorm * (if (isNitro) 95f else 52f) * comboMultiplier
        score += scoreRate * dt
        if (score.toInt() > bestScoreBeforeRun && bestScoreBeforeRun > 0) {
            isNewBest = true
        }

        // Spring lane steering with drift tilt angle tuned to selected car
        val agility = 14.0f * selectedLivery.agilityMult
        val laneDelta = targetLane - playerLanePos
        playerLanePos += laneDelta * (dt * agility).coerceAtMost(1f)
        val desiredTilt = (laneDelta * 0.30f).coerceIn(-0.28f, 0.28f)
        playerTiltRad += (desiredTilt - playerTiltRad) * (dt * 14f).coerceAtMost(1f)

        // Emit drift tire smoke & exhaust/nitro flames
        tireSmokeTimer -= dt
        if (tireSmokeTimer <= 0f) {
            tireSmokeTimer = if (isNitro) 0.025f else 0.055f
            val carX = laneCenterX(playerLanePos)
            if (abs(laneDelta) > 0.08f) {
                spawnParticle(
                    x = carX - 0.035f,
                    y = PLAYER_Y_NORM + 0.038f,
                    vx = -laneDelta * 0.08f + Random.nextFloat() * 0.02f - 0.01f,
                    vy = 0.25f,
                    maxLife = 0.28f,
                    size = 9f,
                    color = Color(0x88E0E8F5)
                )
                spawnParticle(
                    x = carX + 0.035f,
                    y = PLAYER_Y_NORM + 0.038f,
                    vx = -laneDelta * 0.08f + Random.nextFloat() * 0.02f - 0.01f,
                    vy = 0.25f,
                    maxLife = 0.28f,
                    size = 9f,
                    color = Color(0x88E0E8F5)
                )
            }
            if (isNitro) {
                spawnParticle(
                    x = carX + (Random.nextFloat() - 0.5f) * 0.035f,
                    y = PLAYER_Y_NORM + 0.048f,
                    vx = (Random.nextFloat() - 0.5f) * 0.06f,
                    vy = 0.55f + Random.nextFloat() * 0.25f,
                    maxLife = 0.24f,
                    size = 11f,
                    color = if (Random.nextBoolean()) TealSecondary else AmberPrimary
                )
            }
        }

        // Spawn traffic waves while guaranteeing at least one open lane
        spawnTimer -= dt
        if (spawnTimer <= 0f) {
            spawnTrafficWave(difficultyFactor)
            val minInterval = (0.72f - difficultyFactor * 0.34f).coerceAtLeast(0.36f)
            val maxInterval = (1.22f - difficultyFactor * 0.45f).coerceAtLeast(0.60f)
            spawnTimer = minInterval + Random.nextFloat() * (maxInterval - minInterval)
        }

        // Spawn collectibles & power-ups
        pickupSpawnTimer -= dt
        if (pickupSpawnTimer <= 0f) {
            spawnPickup()
            pickupSpawnTimer = 1.0f + Random.nextFloat() * 1.15f
        }

        // Move traffic & evaluate collisions / near-misses
        val trafficIter = traffic.listIterator()
        while (trafficIter.hasNext()) {
            val car = trafficIter.next()
            val movedY = car.y + currentSpeedNorm * car.speedFactor * dt
            if (movedY > 1.25f) {
                trafficIter.remove()
                continue
            }
            var updated = car.copy(y = movedY)
            trafficIter.set(updated)

            if (updated.smashed) continue

            val laneDist = abs(updated.lane - playerLanePos)
            val yDist = abs(updated.y - PLAYER_Y_NORM)
            val trafficHalfLane = when (updated.type) {
                TrafficType.TRUCK -> 0.32f
                TrafficType.BARRIER -> 0.34f
                else -> 0.25f
            }
            val trafficHalfY = when (updated.type) {
                TrafficType.TRUCK -> 0.068f
                TrafficType.BARRIER -> 0.024f
                else -> 0.044f
            }

            // Direct collision check
            if (laneDist < (playerHalfLane + trafficHalfLane) * 0.86f &&
                yDist < (playerHalfY + trafficHalfY) * 0.86f
            ) {
                if (isNitro) {
                    // Nitro Overdrive blasts right through!
                    updated = updated.copy(smashed = true)
                    trafficIter.set(updated)
                    score += 100f * comboMultiplier
                    shakeIntensity = maxOf(shakeIntensity, 0.55f)
                    flashAlpha = 0.16f
                    flashColor = TealSecondary
                    burstParticles(laneCenterX(updated.lane.toFloat()), updated.y, TealSecondary, 14)
                    addCallout("SMASH +${100 * comboMultiplier}", laneCenterX(updated.lane.toFloat()), updated.y - 0.04f, TealSecondary)
                    onEvent(GameEvent.NITRO_SMASH)
                } else if (hasShield) {
                    hasShield = false
                    hitInvulnTimer = 1.2f
                    updated = updated.copy(smashed = true)
                    trafficIter.set(updated)
                    shakeIntensity = maxOf(shakeIntensity, 0.65f)
                    flashAlpha = 0.28f
                    flashColor = TealSecondary
                    burstParticles(laneCenterX(playerLanePos), PLAYER_Y_NORM, TealSecondary, 18)
                    addCallout("SHIELD SAVED!", laneCenterX(playerLanePos), PLAYER_Y_NORM - 0.08f, TealSecondary)
                    onEvent(GameEvent.SHIELD_BREAK)
                } else if (hitInvulnTimer <= 0f) {
                    triggerCrash(onEvent)
                    return
                }
            } else if (!updated.nearMissAwarded &&
                updated.y > PLAYER_Y_NORM + 0.02f &&
                updated.y < PLAYER_Y_NORM + 0.12f &&
                laneDist in 0.55f..1.16f
            ) {
                updated = updated.copy(nearMissAwarded = true)
                trafficIter.set(updated)
                nearMissCount += 1
                comboMultiplier = (comboMultiplier + 1).coerceAtMost(6)
                comboTimer = 4.2f
                val bonus = 50 * comboMultiplier
                score += bonus
                nitroCharge = (nitroCharge + 0.14f).coerceAtMost(1f)
                addCallout("NEAR MISS +$bonus", laneCenterX(playerLanePos), PLAYER_Y_NORM - 0.08f, AmberPrimary)
                onEvent(GameEvent.NEAR_MISS)
            }
        }

        // Move pickups & check collection
        val pickupIter = pickups.listIterator()
        while (pickupIter.hasNext()) {
            val item = pickupIter.next()
            val movedY = item.y + currentSpeedNorm * 0.92f * dt
            if (movedY > 1.15f) {
                pickupIter.remove()
                continue
            }
            val laneDist = abs(item.lane - playerLanePos)
            val yDist = abs(movedY - PLAYER_Y_NORM)
            if (laneDist < 0.52f && yDist < 0.068f) {
                val x = laneCenterX(item.lane.toFloat())
                when (item.type) {
                    PickupType.COIN -> {
                        coinsCollected += 1
                        val pts = 25 * comboMultiplier
                        score += pts
                        nitroCharge = (nitroCharge + 0.05f).coerceAtMost(1f)
                        burstParticles(x, movedY, AmberPrimary, 8)
                        addCallout("+$pts", x, movedY - 0.04f, AmberPrimary)
                        onEvent(GameEvent.COIN)
                    }
                    PickupType.NITRO -> {
                        nitroCharge = (nitroCharge + 0.42f).coerceAtMost(1f)
                        score += 40f
                        burstParticles(x, movedY, TealSecondary, 12)
                        addCallout("NITRO+", x, movedY - 0.04f, TealSecondary)
                        onEvent(GameEvent.NITRO_PICKUP)
                    }
                    PickupType.SHIELD -> {
                        hasShield = true
                        score += 60f
                        burstParticles(x, movedY, Color(0xFF72F2EB), 14)
                        addCallout("SHIELD!", x, movedY - 0.04f, Color(0xFF72F2EB))
                        onEvent(GameEvent.SHIELD_PICKUP)
                    }
                }
                pickupIter.remove()
            } else {
                pickupIter.set(item.copy(y = movedY, pulsePhase = item.pulsePhase + dt * 5f))
            }
        }
    }

    private fun triggerCrash(onEvent: (GameEvent) -> Unit) {
        phase = GamePhase.GAME_OVER
        shakeIntensity = 1.0f
        flashAlpha = 0.42f
        flashColor = CoralTertiary
        val x = laneCenterX(playerLanePos)
        burstParticles(x, PLAYER_Y_NORM, CoralTertiary, 24)
        burstParticles(x, PLAYER_Y_NORM, AmberPrimary, 16)
        if (score.toInt() > bestScoreBeforeRun) {
            isNewBest = true
        }
        onEvent(GameEvent.CRASH)
    }

    private fun spawnTrafficWave(difficulty: Float) {
        val occupiedNearTop = traffic.filter { it.y < 0.22f }.map { it.lane }.toSet()
        val availableLanes = (0 until LANE_COUNT).filter { it !in occupiedNearTop }.shuffled()
        if (availableLanes.isEmpty()) return

        // Always keep at least 1 lane completely open for a fair escape route
        val maxToSpawn = when {
            difficulty > 0.65f && Random.nextFloat() < 0.35f -> 3
            Random.nextFloat() < 0.55f + difficulty * 0.25f -> 2
            else -> 1
        }.coerceAtMost((availableLanes.size - 1).coerceAtLeast(1))

        val guaranteedFreeLane = availableLanes.last()
        val chosen = availableLanes.filter { it != guaranteedFreeLane }.take(maxToSpawn)
        val lanesToSpawn = if (chosen.isEmpty()) listOf(availableLanes.first()) else chosen

        lanesToSpawn.forEach { lane ->
            val type = pickTrafficType(difficulty)
            traffic.add(
                TrafficEntity(
                    id = nextEntityId++,
                    lane = lane,
                    y = -0.14f - Random.nextFloat() * 0.08f,
                    type = type,
                    speedFactor = type.baseSpeedFactor + Random.nextFloat() * 0.08f
                )
            )
        }
    }

    private fun pickTrafficType(difficulty: Float): TrafficType {
        val roll = Random.nextFloat()
        return when {
            roll < 0.40f -> TrafficType.SEDAN
            roll < 0.70f -> TrafficType.COUPE
            roll < 0.86f + difficulty * 0.06f -> TrafficType.TRUCK
            else -> TrafficType.BARRIER
        }
    }

    private fun spawnPickup() {
        val blocked = traffic.filter { it.y < 0.16f }.map { it.lane }.toSet()
        val safeLanes = (0 until LANE_COUNT).filter { it !in blocked }
        if (safeLanes.isEmpty()) return
        val lane = safeLanes.random()

        val roll = Random.nextFloat()
        val type = when {
            !hasShield && roll < 0.10f -> PickupType.SHIELD
            nitroCharge < 0.85f && roll < 0.28f -> PickupType.NITRO
            else -> PickupType.COIN
        }

        pickups.add(
            PickupEntity(
                id = nextEntityId++,
                lane = lane,
                y = -0.08f,
                type = type,
                pulsePhase = Random.nextFloat() * PI.toFloat() * 2f
            )
        )
    }

    private fun updateParticles(dt: Float) {
        val iter = particles.listIterator()
        while (iter.hasNext()) {
            val p = iter.next()
            val nextLife = p.life + dt
            if (nextLife >= p.maxLife) {
                iter.remove()
            } else {
                iter.set(
                    p.copy(
                        x = p.x + p.vx * dt,
                        y = p.y + p.vy * dt,
                        life = nextLife
                    )
                )
            }
        }
    }

    private fun updateCallouts(dt: Float) {
        val iter = callouts.listIterator()
        while (iter.hasNext()) {
            val c = iter.next()
            val nextLife = c.life + dt
            if (nextLife >= c.maxLife) {
                iter.remove()
            } else {
                iter.set(
                    c.copy(
                        y = c.y - dt * 0.09f,
                        life = nextLife
                    )
                )
            }
        }
    }

    private fun spawnParticle(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        maxLife: Float,
        size: Float,
        color: Color
    ) {
        if (particles.size > 120) return
        particles.add(Particle(x, y, vx, vy, 0f, maxLife, size, color))
    }

    private fun burstParticles(x: Float, y: Float, color: Color, count: Int) {
        repeat(count) {
            val angle = Random.nextFloat() * 2f * PI.toFloat()
            val speed = 0.08f + Random.nextFloat() * 0.28f
            spawnParticle(
                x = x,
                y = y,
                vx = cos(angle) * speed,
                vy = sin(angle) * speed,
                maxLife = 0.35f + Random.nextFloat() * 0.28f,
                size = 6f + Random.nextFloat() * 7f,
                color = color
            )
        }
    }

    private fun addCallout(text: String, x: Float, y: Float, color: Color) {
        if (callouts.size > 6) callouts.removeAt(0)
        callouts.add(
            FloatingCallout(
                id = nextEntityId++,
                text = text,
                x = x.coerceIn(0.18f, 0.82f),
                y = y.coerceIn(0.16f, 0.78f),
                life = 0f,
                maxLife = 0.95f,
                color = color
            )
        )
    }

    private fun laneCenterX(lanePos: Float): Float = (lanePos + 0.5f) / LANE_COUNT.toFloat()
}
