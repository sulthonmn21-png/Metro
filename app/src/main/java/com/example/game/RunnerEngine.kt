package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.data.HoverboardStyle
import com.example.data.PlayerProfileEntity
import com.example.data.PowerUpKind
import com.example.data.RunnerCharacter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

class RunnerEngine(
    private val profile: PlayerProfileEntity,
    private val onEvent: (GameEvent) -> Unit
) {
    companion object {
        const val TRAIN_HEIGHT = 1.02f
        const val RAMP_LENGTH = 5.2f
        const val TRAIN_LENGTH = 17.5f
        const val HORIZON_Z = 128f
        const val BASE_SPEED = 24f
        const val MAX_SPEED = 50f
    }

    private var nextId = 1L
    private var chunkSpawnCursorZ = 34f
    private var chunksSincePowerUp = 0

    var phase: RunPhase = RunPhase.RUNNING
        private set

    // Player physics
    var targetLane: Int = 0
        private set
    var laneX: Float = 0f
        private set
    var playerY: Float = 0f
        private set
    var velocityY: Float = 0f
        private set
    var rollTimer: Float = 0f
        private set
    var jumpBufferTimer: Float = 0f
        private set
    var runCycle: Float = 0f
        private set
    var leanAngle: Float = 0f
        private set

    // Run progress
    var speed: Float = BASE_SPEED
        private set
    var distanceWorld: Float = 0f
        private set
    var scoreFloat: Float = 0f
        private set
    var runCoins: Int = 0
        private set
    var revivesUsed: Int = 0
        private set
    var hoverboardsUsedInRun: Int = 0
        private set
    var powerUpsCollectedInRun: Int = 0
        private set
    var crashReason: String = ""
        private set

    // Timers
    var magnetTimer: Float = 0f
        private set
    var jetpackTimer: Float = 0f
        private set
    var sneakersTimer: Float = 0f
        private set
    var doubleScoreTimer: Float = 0f
        private set
    var hoverboardTimer: Float = 0f
        private set
    var invulnerableTimer: Float = 0f
        private set
    var stumbleTimer: Float = 0f
        private set
    var screenShake: Float = 0f
        private set

    var hoverboardStock: Int = profile.hoverboardCount
        private set

    private val magnetMax = PowerUpKind.MAGNET.durationSeconds(profile.magnetLevel)
    private val jetpackMax = PowerUpKind.JETPACK.durationSeconds(profile.jetpackLevel)
    private val sneakersMax = PowerUpKind.SNEAKERS.durationSeconds(profile.sneakersLevel)
    private val doubleScoreMax = PowerUpKind.DOUBLE_SCORE.durationSeconds(profile.doubleScoreLevel)
    private val hoverboardMax = 22f

    private val character = RunnerCharacter.fromId(profile.selectedCharacterId)
    private val board = HoverboardStyle.fromId(profile.selectedBoardId)

    val obstacles = mutableListOf<TrackObstacle>()
    val coins = mutableListOf<TrackCoin>()
    val powerUps = mutableListOf<TrackPowerUp>()
    val particles = mutableListOf<BurstParticle>()

    init {
        seedInitialTrack()
    }

    private fun seedInitialTrack() {
        // Welcome coin line before first obstacles
        for (i in 0 until 6) {
            coins += TrackCoin(nextId++, 0f, 0.25f, 14f + i * 2.4f)
        }
        chunkSpawnCursorZ = 34f
        while (chunkSpawnCursorZ < HORIZON_Z) {
            spawnNextChunk()
        }
    }

    fun pause() {
        if (phase == RunPhase.RUNNING) phase = RunPhase.PAUSED
    }

    fun resume() {
        if (phase == RunPhase.PAUSED) phase = RunPhase.RUNNING
    }

    fun moveLeft() {
        if (phase != RunPhase.RUNNING) return
        if (targetLane > -1) {
            val nextLane = targetLane - 1
            if (isSideBlocked(nextLane)) {
                handleSideGraze()
                return
            }
            targetLane = nextLane
            leanAngle = -0.32f
            onEvent(GameEvent.Swiped)
        }
    }

    fun moveRight() {
        if (phase != RunPhase.RUNNING) return
        if (targetLane < 1) {
            val nextLane = targetLane + 1
            if (isSideBlocked(nextLane)) {
                handleSideGraze()
                return
            }
            targetLane = nextLane
            leanAngle = 0.32f
            onEvent(GameEvent.Swiped)
        }
    }

    fun jump() {
        if (phase != RunPhase.RUNNING || jetpackTimer > 0f) return
        val ground = currentGroundHeight(targetLane)
        if (playerY <= ground + 0.08f) {
            executeJump()
        } else {
            jumpBufferTimer = 0.14f
        }
    }

    private fun executeJump() {
        rollTimer = 0f
        velocityY = if (sneakersTimer > 0f) 7.65f else 5.85f
        jumpBufferTimer = 0f
        onEvent(GameEvent.Jumped)
        spawnDustBurst(laneX, playerY, Color(0xCCFFFFFF), 6)
    }

    fun slide() {
        if (phase != RunPhase.RUNNING || jetpackTimer > 0f) return
        rollTimer = 0.65f
        if (playerY > currentGroundHeight(targetLane) + 0.05f) {
            velocityY = minOf(velocityY, -14.5f)
        }
        onEvent(GameEvent.Slid)
    }

    fun activateHoverboard(): Boolean {
        if (phase != RunPhase.RUNNING) return false
        if (hoverboardTimer > 0f || hoverboardStock <= 0) return false
        hoverboardStock -= 1
        hoverboardTimer = hoverboardMax
        hoverboardsUsedInRun += 1
        onEvent(GameEvent.HoverboardActivated)
        spawnDustBurst(laneX, playerY + 0.1f, board.glowColor, 14)
        return true
    }

    fun revive(): Boolean {
        if (phase != RunPhase.CRASHED) return false
        revivesUsed += 1
        phase = RunPhase.RUNNING
        invulnerableTimer = 2.6f
        stumbleTimer = 0f
        screenShake = 0f
        playerY = 0f
        velocityY = 0f
        // Clear obstacles immediately ahead so revive is completely safe
        obstacles.removeAll { it.zFront < 28f && it.zBack > -4f }
        spawnDustBurst(laneX, 0.4f, Color(0xFF00E5FF), 20)
        return true
    }

    fun update(rawDt: Float) {
        if (phase != RunPhase.RUNNING) return
        val dt = rawDt.coerceIn(0.001f, 0.05f)

        // Ramp speed smoothly as player progresses
        speed = (BASE_SPEED + distanceWorld * 0.0095f).coerceAtMost(MAX_SPEED)
        val dz = speed * dt
        distanceWorld += dz

        val baseMult = profile.multiplierLevel.coerceAtLeast(1)
        val activeMult = if (doubleScoreTimer > 0f) baseMult * 2 else baseMult
        scoreFloat += dz * 1.6f * activeMult

        // Timers
        if (magnetTimer > 0f) magnetTimer = (magnetTimer - dt).coerceAtLeast(0f)
        if (jetpackTimer > 0f) jetpackTimer = (jetpackTimer - dt).coerceAtLeast(0f)
        if (sneakersTimer > 0f) sneakersTimer = (sneakersTimer - dt).coerceAtLeast(0f)
        if (doubleScoreTimer > 0f) doubleScoreTimer = (doubleScoreTimer - dt).coerceAtLeast(0f)
        if (hoverboardTimer > 0f) hoverboardTimer = (hoverboardTimer - dt).coerceAtLeast(0f)
        if (invulnerableTimer > 0f) invulnerableTimer = (invulnerableTimer - dt).coerceAtLeast(0f)
        if (stumbleTimer > 0f) stumbleTimer = (stumbleTimer - dt).coerceAtLeast(0f)
        if (rollTimer > 0f) rollTimer = (rollTimer - dt).coerceAtLeast(0f)
        if (jumpBufferTimer > 0f) jumpBufferTimer = (jumpBufferTimer - dt).coerceAtLeast(0f)
        if (screenShake > 0f) screenShake = (screenShake - dt * 2.8f).coerceAtLeast(0f)

        // Lane interpolation & lean decay
        val laneDiff = targetLane.toFloat() - laneX
        laneX += laneDiff * (dt * 18f).coerceAtMost(1f)
        leanAngle *= (1f - dt * 10f).coerceAtLeast(0f)
        runCycle += dt * (speed * 0.48f)

        // Vertical physics
        if (jetpackTimer > 0f) {
            val targetSkyY = 2.45f
            playerY += (targetSkyY - playerY) * (dt * 6f).coerceAtMost(1f)
            velocityY = 0f
            if (Random.nextFloat() < 0.6f) {
                particles += BurstParticle(
                    x = laneX + (Random.nextFloat() - 0.5f) * 0.14f,
                    y = playerY - 0.05f,
                    vx = (Random.nextFloat() - 0.5f) * 0.4f,
                    vy = -1.8f - Random.nextFloat(),
                    life = 0.25f,
                    maxLife = 0.25f,
                    color = if (Random.nextBoolean()) Color(0xFFFF6D00) else Color(0xFFFFD600),
                    radius = 6f
                )
            }
        } else {
            val ground = currentGroundHeight(targetLane)
            velocityY -= 17.5f * dt
            playerY += velocityY * dt
            if (playerY <= ground) {
                playerY = ground
                if (velocityY < -1f) {
                    spawnDustBurst(laneX, playerY, Color(0x88FFFFFF), 4)
                }
                velocityY = 0f
                if (jumpBufferTimer > 0f) {
                    executeJump()
                }
            }
        }

        // Advance world entities
        for (obs in obstacles) {
            val obsSpeed = if (obs.kind == ObstacleKind.MOVING_TRAIN) dz * 1.48f else dz
            obs.zFront -= obsSpeed
        }
        obstacles.removeAll { it.zBack < -10f }

        for (coin in coins) {
            coin.z -= dz
            if (!coin.collected && magnetTimer > 0f && coin.z in -1f..22f) {
                coin.laneX += (laneX - coin.laneX) * (dt * 11f).coerceAtMost(1f)
                coin.y += ((playerY + 0.35f) - coin.y) * (dt * 11f).coerceAtMost(1f)
                coin.z -= dz * 0.35f
            }
        }
        coins.removeAll { it.collected || it.z < -6f }

        for (pu in powerUps) {
            pu.z -= dz
        }
        powerUps.removeAll { it.collected || it.z < -6f }

        // Spawn ahead
        chunkSpawnCursorZ -= dz
        while (chunkSpawnCursorZ < HORIZON_Z) {
            spawnNextChunk()
        }

        // Update particles
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy -= 4f * dt
            p.life -= dt
            if (p.life <= 0f) pIter.remove()
        }

        // Coin & powerup collection
        checkCollections()

        // Obstacle collisions (skipped while flying on Jetpack or invulnerable)
        if (jetpackTimer <= 0f && invulnerableTimer <= 0f) {
            checkCollisions()
        }
    }

    private fun currentGroundHeight(lane: Int): Float {
        var highest = 0f
        for (obs in obstacles) {
            if (obs.lane != lane || !obs.hasRoof) continue
            if (obs.zFront <= 0.45f && obs.zBack >= -0.45f) {
                val roofH = when (obs.kind) {
                    ObstacleKind.RAMP_TRAIN -> {
                        val intoRamp = (0.3f - obs.zFront).coerceAtLeast(0f)
                        if (intoRamp < RAMP_LENGTH) {
                            (intoRamp / RAMP_LENGTH) * TRAIN_HEIGHT
                        } else {
                            TRAIN_HEIGHT
                        }
                    }
                    else -> TRAIN_HEIGHT
                }
                if (playerY >= roofH - 0.24f) {
                    highest = max(highest, roofH)
                }
            }
        }
        return highest
    }

    private fun isSideBlocked(nextLane: Int): Boolean {
        if (jetpackTimer > 0f) return false
        for (obs in obstacles) {
            if (obs.lane != nextLane) continue
            if (obs.zFront <= 0.45f && obs.zBack >= -0.35f) {
                val topY = when (obs.kind) {
                    ObstacleKind.LOW_BARRIER -> 0.38f
                    ObstacleKind.HIGH_BARRIER -> 1.02f
                    ObstacleKind.TALL_BARRIER -> 1.02f
                    ObstacleKind.PARKED_TRAIN,
                    ObstacleKind.MOVING_TRAIN -> TRAIN_HEIGHT
                    ObstacleKind.RAMP_TRAIN -> {
                        val into = (0.2f - obs.zFront).coerceAtLeast(0f)
                        if (into < RAMP_LENGTH) (into / RAMP_LENGTH) * TRAIN_HEIGHT else TRAIN_HEIGHT
                    }
                }
                val bottomY = if (obs.kind == ObstacleKind.HIGH_BARRIER) 0.44f else 0f
                val playerBottom = playerY
                val playerTop = playerY + if (rollTimer > 0f) 0.32f else 0.78f
                if (playerTop > bottomY + 0.08f && playerBottom < topY - 0.14f) {
                    return true
                }
            }
        }
        return false
    }

    private fun handleSideGraze() {
        screenShake = 0.45f
        if (hoverboardTimer > 0f) {
            // Hoverboard shrugs off side bumps cleanly
            spawnDustBurst(laneX, playerY + 0.3f, board.glowColor, 10)
            return
        }
        if (stumbleTimer > 0f) {
            triggerCrash("Tertangkap petugas stasiun setelah tersandung!")
        } else {
            stumbleTimer = 6.5f
            onEvent(GameEvent.Stumbled)
            spawnDustBurst(laneX, playerY + 0.3f, Color(0xFFFF5722), 10)
        }
    }

    private fun checkCollections() {
        val playerCenterY = playerY + if (rollTimer > 0f) 0.18f else 0.38f
        for (coin in coins) {
            if (coin.collected) continue
            if (abs(coin.z) < 0.95f && abs(coin.laneX - laneX) < 0.56f && abs(coin.y - playerCenterY) < 0.62f) {
                coin.collected = true
                runCoins += 1
                scoreFloat += 10f * profile.multiplierLevel
                onEvent(GameEvent.CoinCollected)
                spawnDustBurst(coin.laneX, coin.y, Color(0xFFFFD600), 4)
            }
        }
        for (pu in powerUps) {
            if (pu.collected) continue
            if (abs(pu.z) < 1.15f && abs(pu.lane.toFloat() - laneX) < 0.58f && abs(pu.y - playerCenterY) < 0.72f) {
                pu.collected = true
                powerUpsCollectedInRun += 1
                activatePowerUp(pu.kind)
                onEvent(GameEvent.PowerUpPicked(pu.kind))
                spawnDustBurst(pu.lane.toFloat(), pu.y, pu.kind.accentColor, 14)
            }
        }
    }

    private fun activatePowerUp(kind: PowerUpKind) {
        when (kind) {
            PowerUpKind.MAGNET -> magnetTimer = magnetMax
            PowerUpKind.SNEAKERS -> sneakersTimer = sneakersMax
            PowerUpKind.DOUBLE_SCORE -> doubleScoreTimer = doubleScoreMax
            PowerUpKind.JETPACK -> {
                jetpackTimer = jetpackMax
                rollTimer = 0f
                // Populate an exciting aerial coin trail ahead!
                var zCursor = 10f
                val skyLane = Random.nextInt(-1, 2)
                var currentLane = skyLane
                while (zCursor < speed * jetpackMax * 0.65f) {
                    if (Random.nextFloat() < 0.2f) {
                        currentLane = Random.nextInt(-1, 2)
                    }
                    coins += TrackCoin(nextId++, currentLane.toFloat(), 2.55f, zCursor)
                    zCursor += 2.3f
                }
            }
        }
    }

    private fun checkCollisions() {
        val pLane = targetLane
        val pBottom = playerY
        val pTop = playerY + if (rollTimer > 0f) 0.30f else 0.78f

        for (obs in obstacles) {
            if (obs.lane != pLane) continue
            // Check front/body overlap
            if (obs.zFront <= 0.52f && obs.zBack >= -0.35f) {
                when (obs.kind) {
                    ObstacleKind.LOW_BARRIER -> {
                        if (pBottom < 0.30f) {
                            handleObstacleImpact("Menabrak palang penghalang rel")
                            return
                        }
                    }
                    ObstacleKind.HIGH_BARRIER -> {
                        if (pTop > 0.44f && pBottom < 0.96f) {
                            handleObstacleImpact("Menabrak papan rambu gantung")
                            return
                        }
                    }
                    ObstacleKind.TALL_BARRIER -> {
                        if (pBottom < 0.92f) {
                            handleObstacleImpact("Menabrak pembatas tinggi rel")
                            return
                        }
                    }
                    ObstacleKind.PARKED_TRAIN,
                    ObstacleKind.MOVING_TRAIN -> {
                        if (pBottom < TRAIN_HEIGHT - 0.16f) {
                            val label = if (obs.kind == ObstacleKind.MOVING_TRAIN) {
                                "Tertabrak kereta ekspres yang melaju"
                            } else {
                                "Menabrak gerbong kereta berhenti"
                            }
                            handleObstacleImpact(label)
                            return
                        }
                    }
                    ObstacleKind.RAMP_TRAIN -> {
                        val into = (0.3f - obs.zFront).coerceAtLeast(0f)
                        if (into < RAMP_LENGTH) {
                            val rampY = (into / RAMP_LENGTH) * TRAIN_HEIGHT
                            if (pBottom < rampY - 0.25f) {
                                handleObstacleImpact("Tersandung di ujung tanjakan kereta")
                                return
                            }
                        } else if (pBottom < TRAIN_HEIGHT - 0.16f) {
                            handleObstacleImpact("Menabrak sisi gerbong kereta")
                            return
                        }
                    }
                }
            }
        }
    }

    private fun handleObstacleImpact(reason: String) {
        if (hoverboardTimer > 0f) {
            // Hoverboard absorbs the crash!
            hoverboardTimer = 0f
            invulnerableTimer = 1.6f
            screenShake = 0.7f
            obstacles.removeAll { it.zFront < 18f && it.zBack > -4f }
            onEvent(GameEvent.HoverboardShieldUsed)
            spawnDustBurst(laneX, playerY + 0.4f, board.glowColor, 26)
        } else {
            triggerCrash(reason)
        }
    }

    private fun triggerCrash(reason: String) {
        phase = RunPhase.CRASHED
        screenShake = 0.85f
        crashReason = reason
        onEvent(GameEvent.Crashed)
        spawnDustBurst(laneX, playerY + 0.4f, Color(0xFFFF3D57), 22)
    }

    private fun spawnNextChunk() {
        val baseZ = chunkSpawnCursorZ
        val pattern = Random.nextInt(7)
        val lanes = listOf(-1, 0, 1).shuffled()

        when (pattern) {
            0 -> {
                // Two parked/ramp trains + 1 open lane with barriers
                val openLane = lanes[0]
                val rampLane = lanes[1]
                val parkedLane = lanes[2]
                obstacles += TrackObstacle(nextId++, rampLane, baseZ, TRAIN_LENGTH, ObstacleKind.RAMP_TRAIN, Random.nextInt(4))
                obstacles += TrackObstacle(nextId++, parkedLane, baseZ + 2f, TRAIN_LENGTH, ObstacleKind.PARKED_TRAIN, Random.nextInt(4))
                // Roof coins on ramp train!
                for (i in 0 until 5) {
                    coins += TrackCoin(nextId++, rampLane.toFloat(), TRAIN_HEIGHT + 0.30f, baseZ + 6.5f + i * 2.1f)
                }
                // Low barrier on open lane with jumping coin arc
                obstacles += TrackObstacle(nextId++, openLane, baseZ + 6f, 0.8f, ObstacleKind.LOW_BARRIER)
                spawnJumpCoinArc(openLane, baseZ + 6f)
                chunkSpawnCursorZ += 26f
            }
            1 -> {
                // High & low alternating barriers across lanes
                obstacles += TrackObstacle(nextId++, lanes[0], baseZ, 0.8f, ObstacleKind.HIGH_BARRIER)
                obstacles += TrackObstacle(nextId++, lanes[1], baseZ + 2f, 0.8f, ObstacleKind.LOW_BARRIER)
                obstacles += TrackObstacle(nextId++, lanes[2], baseZ + 11f, 0.8f, ObstacleKind.HIGH_BARRIER)
                for (i in 0 until 5) {
                    coins += TrackCoin(nextId++, lanes[0].toFloat(), 0.22f, baseZ - 1f + i * 2.2f)
                }
                spawnJumpCoinArc(lanes[1], baseZ + 2f)
                chunkSpawnCursorZ += 22f
            }
            2 -> {
                // Oncoming Express Moving Train + safe side coin lines
                val trainLane = lanes[0]
                val coinLane = lanes[1]
                obstacles += TrackObstacle(nextId++, trainLane, baseZ + 12f, TRAIN_LENGTH, ObstacleKind.MOVING_TRAIN, Random.nextInt(4))
                if (Random.nextBoolean()) {
                    obstacles += TrackObstacle(nextId++, lanes[2], baseZ + 4f, 0.8f, ObstacleKind.LOW_BARRIER)
                }
                for (i in 0 until 6) {
                    coins += TrackCoin(nextId++, coinLane.toFloat(), 0.25f, baseZ + i * 2.3f)
                }
                chunkSpawnCursorZ += 26f
            }
            3 -> {
                // Slalom tall barriers
                obstacles += TrackObstacle(nextId++, lanes[0], baseZ, 0.9f, ObstacleKind.TALL_BARRIER)
                obstacles += TrackObstacle(nextId++, lanes[1], baseZ + 9f, 0.9f, ObstacleKind.TALL_BARRIER)
                for (i in 0 until 4) {
                    coins += TrackCoin(nextId++, lanes[2].toFloat(), 0.25f, baseZ + i * 2.4f)
                }
                chunkSpawnCursorZ += 21f
            }
            4 -> {
                // Double ramp trains! Roof hopping section
                obstacles += TrackObstacle(nextId++, lanes[0], baseZ, TRAIN_LENGTH, ObstacleKind.RAMP_TRAIN, Random.nextInt(4))
                obstacles += TrackObstacle(nextId++, lanes[1], baseZ + 19f, TRAIN_LENGTH, ObstacleKind.PARKED_TRAIN, Random.nextInt(4))
                for (i in 0 until 4) {
                    coins += TrackCoin(nextId++, lanes[0].toFloat(), TRAIN_HEIGHT + 0.30f, baseZ + 7f + i * 2.2f)
                    coins += TrackCoin(nextId++, lanes[1].toFloat(), TRAIN_HEIGHT + 0.30f, baseZ + 20f + i * 2.2f)
                }
                chunkSpawnCursorZ += 40f
            }
            5 -> {
                // Clean sprint coin wave
                val startLane = Random.nextInt(-1, 2)
                for (i in 0 until 7) {
                    val waveLane = ((startLane + 1 + i / 3) % 3) - 1
                    coins += TrackCoin(nextId++, waveLane.toFloat(), 0.25f, baseZ + i * 2.2f)
                }
                obstacles += TrackObstacle(nextId++, lanes[0], baseZ + 7f, 0.8f, ObstacleKind.HIGH_BARRIER)
                chunkSpawnCursorZ += 21f
            }
            else -> {
                // Moving train + parked train combo with 1 guaranteed clear lane
                val clearLane = lanes[0]
                obstacles += TrackObstacle(nextId++, lanes[1], baseZ + 10f, TRAIN_LENGTH, ObstacleKind.MOVING_TRAIN, Random.nextInt(4))
                obstacles += TrackObstacle(nextId++, lanes[2], baseZ, TRAIN_LENGTH, ObstacleKind.PARKED_TRAIN, Random.nextInt(4))
                for (i in 0 until 6) {
                    coins += TrackCoin(nextId++, clearLane.toFloat(), 0.25f, baseZ + i * 2.3f)
                }
                chunkSpawnCursorZ += 27f
            }
        }

        // Periodically spawn a Power-Up in an accessible lane
        chunksSincePowerUp++
        if (chunksSincePowerUp >= 5) {
            chunksSincePowerUp = 0
            val kind = PowerUpKind.entries[Random.nextInt(PowerUpKind.entries.size)]
            val lane = lanes[0]
            powerUps += TrackPowerUp(
                id = nextId++,
                lane = lane,
                y = 0.42f,
                z = baseZ + 3.5f,
                kind = kind
            )
        }
    }

    private fun spawnJumpCoinArc(lane: Int, centerZ: Float) {
        val offsets = listOf(-3.2f, -1.6f, 0f, 1.6f, 3.2f)
        val heights = listOf(0.28f, 0.68f, 0.92f, 0.68f, 0.28f)
        for (i in offsets.indices) {
            coins += TrackCoin(nextId++, lane.toFloat(), heights[i], centerZ + offsets[i])
        }
    }

    private fun spawnDustBurst(x: Float, y: Float, color: Color, count: Int) {
        repeat(count) {
            val angle = Random.nextFloat() * 6.28f
            val mag = 0.8f + Random.nextFloat() * 2.2f
            particles += BurstParticle(
                x = x,
                y = y,
                vx = kotlin.math.cos(angle) * mag,
                vy = abs(sin(angle)) * mag + 0.6f,
                life = 0.35f + Random.nextFloat() * 0.2f,
                maxLife = 0.55f,
                color = color,
                radius = 4f + Random.nextFloat() * 4f
            )
        }
    }

    fun snapshotHud(): HudSnapshot = HudSnapshot(
        phase = phase,
        score = scoreFloat.toInt(),
        runCoins = runCoins,
        distanceMeters = (distanceWorld * 0.55f).toInt(),
        multiplier = if (doubleScoreTimer > 0f) profile.multiplierLevel * 2 else profile.multiplierLevel,
        magnetRemaining = magnetTimer,
        magnetMax = magnetMax,
        jetpackRemaining = jetpackTimer,
        jetpackMax = jetpackMax,
        sneakersRemaining = sneakersTimer,
        sneakersMax = sneakersMax,
        doubleScoreRemaining = doubleScoreTimer,
        doubleScoreMax = doubleScoreMax,
        hoverboardRemaining = hoverboardTimer,
        hoverboardMax = hoverboardMax,
        hoverboardStock = hoverboardStock,
        chaserWarning = stumbleTimer > 0f,
        reviveCost = 100 * (revivesUsed + 1),
        revivesUsed = revivesUsed,
        hoverboardsUsedInRun = hoverboardsUsedInRun,
        powerUpsCollectedInRun = powerUpsCollectedInRun,
        crashReason = crashReason
    )

    fun snapshotRenderFrame(): RenderFrameState = RenderFrameState(
        distanceWorld = distanceWorld,
        speed = speed,
        laneX = laneX,
        playerY = playerY,
        isRolling = rollTimer > 0f,
        runCycle = runCycle,
        leanAngle = leanAngle,
        invulnerableTimer = invulnerableTimer,
        hoverboardTimer = hoverboardTimer,
        jetpackTimer = jetpackTimer,
        sneakersTimer = sneakersTimer,
        magnetTimer = magnetTimer,
        stumbleTimer = stumbleTimer,
        screenShake = screenShake,
        character = character,
        board = board,
        obstacles = obstacles.map { it.copy() },
        coins = coins.map { it.copy() },
        powerUps = powerUps.map { it.copy() },
        particles = particles.map { it.copy() }
    )
}
