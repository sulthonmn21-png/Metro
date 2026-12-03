package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudPlayerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Pelari Metro",
    val coins: Long = 150L,
    val highScore: Long = 0L,
    val totalRuns: Long = 0L,
    val totalDistanceMeters: Long = 0L,
    val multiplierLevel: Long = 1L,
    val selectedCharacterId: String = RunnerCharacter.RAKA.id,
    val selectedBoardId: String = HoverboardStyle.CLASSIC.id,
    val ownedCharacters: List<String> = listOf(RunnerCharacter.RAKA.id),
    val ownedBoards: List<String> = listOf(HoverboardStyle.CLASSIC.id),
    val hoverboardCount: Long = 3L,
    val magnetLevel: Long = 1L,
    val jetpackLevel: Long = 1L,
    val sneakersLevel: Long = 1L,
    val doubleScoreLevel: Long = 1L,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toLocalEntity(): PlayerProfileEntity = PlayerProfileEntity(
        id = 1,
        coins = coins.toInt(),
        highScore = highScore.toInt(),
        totalRuns = totalRuns.toInt(),
        totalDistanceMeters = totalDistanceMeters.toInt(),
        multiplierLevel = multiplierLevel.toInt().coerceIn(1, 15),
        selectedCharacterId = RunnerCharacter.fromId(selectedCharacterId).id,
        selectedBoardId = HoverboardStyle.fromId(selectedBoardId).id,
        ownedCharactersCsv = ownedCharacters.ifEmpty { listOf(RunnerCharacter.RAKA.id) }.joinToString(","),
        ownedBoardsCsv = ownedBoards.ifEmpty { listOf(HoverboardStyle.CLASSIC.id) }.joinToString(","),
        hoverboardCount = hoverboardCount.toInt().coerceAtLeast(0),
        magnetLevel = magnetLevel.toInt().coerceIn(1, 5),
        jetpackLevel = jetpackLevel.toInt().coerceIn(1, 5),
        sneakersLevel = sneakersLevel.toInt().coerceIn(1, 5),
        doubleScoreLevel = doubleScoreLevel.toInt().coerceIn(1, 5),
        soundEnabled = soundEnabled,
        hapticsEnabled = hapticsEnabled
    )
}

@Keep
@IgnoreExtraProperties
data class CloudMission(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val type: String = MissionType.COLLECT_COINS.name,
    val targetValue: Long = 100L,
    val currentProgress: Long = 0L,
    val rewardCoins: Long = 100L,
    val claimed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toLocalEntity(): MissionEntity = MissionEntity(
        id = id,
        title = title,
        description = description,
        type = MissionType.entries.firstOrNull { it.name == type }?.name ?: MissionType.COLLECT_COINS.name,
        targetValue = targetValue.toInt().coerceAtLeast(1),
        currentProgress = currentProgress.toInt().coerceAtLeast(0),
        rewardCoins = rewardCoins.toInt().coerceAtLeast(1),
        isClaimed = claimed
    )
}

@Keep
@IgnoreExtraProperties
data class CloudRunRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val score: Long = 0L,
    val coinsEarned: Long = 0L,
    val distanceMeters: Long = 0L,
    val characterId: String = RunnerCharacter.RAKA.id,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val playerName: String = "Pelari Metro",
    val bestScore: Long = 0L,
    val bestDistanceMeters: Long = 0L,
    val characterId: String = RunnerCharacter.RAKA.id,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
