package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.data.HoverboardStyle
import com.example.data.PowerUpKind
import com.example.data.RunnerCharacter

enum class RunPhase {
    RUNNING,
    PAUSED,
    CRASHED
}

enum class ObstacleKind {
    LOW_BARRIER,
    HIGH_BARRIER,
    TALL_BARRIER,
    PARKED_TRAIN,
    RAMP_TRAIN,
    MOVING_TRAIN
}

data class TrackObstacle(
    val id: Long,
    val lane: Int, // -1, 0, 1
    var zFront: Float,
    val length: Float,
    val kind: ObstacleKind,
    val colorIndex: Int = 0
) {
    val zBack: Float get() = zFront + length
    val hasRoof: Boolean
        get() = kind == ObstacleKind.PARKED_TRAIN ||
            kind == ObstacleKind.RAMP_TRAIN ||
            kind == ObstacleKind.MOVING_TRAIN
}

data class TrackCoin(
    val id: Long,
    var laneX: Float,
    var y: Float,
    var z: Float,
    var collected: Boolean = false
)

data class TrackPowerUp(
    val id: Long,
    val lane: Int,
    var y: Float,
    var z: Float,
    val kind: PowerUpKind,
    var collected: Boolean = false
)

data class BurstParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val maxLife: Float,
    val color: Color,
    val radius: Float
)

data class HudSnapshot(
    val phase: RunPhase = RunPhase.RUNNING,
    val score: Int = 0,
    val runCoins: Int = 0,
    val distanceMeters: Int = 0,
    val multiplier: Int = 1,
    val magnetRemaining: Float = 0f,
    val magnetMax: Float = 1f,
    val jetpackRemaining: Float = 0f,
    val jetpackMax: Float = 1f,
    val sneakersRemaining: Float = 0f,
    val sneakersMax: Float = 1f,
    val doubleScoreRemaining: Float = 0f,
    val doubleScoreMax: Float = 1f,
    val hoverboardRemaining: Float = 0f,
    val hoverboardMax: Float = 22f,
    val hoverboardStock: Int = 0,
    val chaserWarning: Boolean = false,
    val reviveCost: Int = 100,
    val revivesUsed: Int = 0,
    val hoverboardsUsedInRun: Int = 0,
    val powerUpsCollectedInRun: Int = 0,
    val crashReason: String = ""
)

data class RenderFrameState(
    val distanceWorld: Float,
    val speed: Float,
    val laneX: Float,
    val playerY: Float,
    val isRolling: Boolean,
    val runCycle: Float,
    val leanAngle: Float,
    val invulnerableTimer: Float,
    val hoverboardTimer: Float,
    val jetpackTimer: Float,
    val sneakersTimer: Float,
    val magnetTimer: Float,
    val stumbleTimer: Float,
    val screenShake: Float,
    val character: RunnerCharacter,
    val board: HoverboardStyle,
    val obstacles: List<TrackObstacle>,
    val coins: List<TrackCoin>,
    val powerUps: List<TrackPowerUp>,
    val particles: List<BurstParticle>
)

sealed interface GameEvent {
    data object CoinCollected : GameEvent
    data object Jumped : GameEvent
    data object Slid : GameEvent
    data object Swiped : GameEvent
    data class PowerUpPicked(val kind: PowerUpKind) : GameEvent
    data object HoverboardActivated : GameEvent
    data object HoverboardShieldUsed : GameEvent
    data object Stumbled : GameEvent
    data object Crashed : GameEvent
}
