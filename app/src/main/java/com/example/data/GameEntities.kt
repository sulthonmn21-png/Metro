package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "player_profile")
data class PlayerProfileEntity(
    @PrimaryKey val id: Int = 1,
    val coins: Int = 150,
    val highScore: Int = 0,
    val totalRuns: Int = 0,
    val totalDistanceMeters: Int = 0,
    val multiplierLevel: Int = 1,
    val selectedCharacterId: String = RunnerCharacter.RAKA.id,
    val selectedBoardId: String = HoverboardStyle.CLASSIC.id,
    val ownedCharactersCsv: String = RunnerCharacter.RAKA.id,
    val ownedBoardsCsv: String = HoverboardStyle.CLASSIC.id,
    val hoverboardCount: Int = 3,
    val magnetLevel: Int = 1,
    val jetpackLevel: Int = 1,
    val sneakersLevel: Int = 1,
    val doubleScoreLevel: Int = 1,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true
) {
    val ownedCharacters: Set<String>
        get() = ownedCharactersCsv.split(",").filter { it.isNotBlank() }.toSet()

    val ownedBoards: Set<String>
        get() = ownedBoardsCsv.split(",").filter { it.isNotBlank() }.toSet()
}

@Entity(tableName = "run_history")
data class RunRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val score: Int,
    val coinsEarned: Int,
    val distanceMeters: Int,
    val characterId: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class MissionType {
    COLLECT_COINS,
    RUN_DISTANCE,
    USE_HOVERBOARD,
    COLLECT_POWERUPS,
    SCORE_SINGLE_RUN
}

@Entity(tableName = "missions")
data class MissionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val type: String,
    val targetValue: Int,
    val currentProgress: Int = 0,
    val rewardCoins: Int,
    val isClaimed: Boolean = false
)
