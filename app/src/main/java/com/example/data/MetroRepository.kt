package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MetroRepository(private val dao: GameDao) {
    val profile: Flow<PlayerProfileEntity> = dao.observeProfile().map { it ?: PlayerProfileEntity() }
    val topRuns: Flow<List<RunRecordEntity>> = dao.observeTopRuns()
    val missions: Flow<List<MissionEntity>> = dao.observeMissions()

    suspend fun ensureInitialized() {
        if (dao.getProfileOnce() == null) {
            dao.upsertProfile(PlayerProfileEntity())
        }
        if (dao.getMissionsOnce().isEmpty()) {
            dao.upsertMissions(defaultMissions())
        }
    }

    suspend fun recordCompletedRun(
        score: Int,
        coinsEarned: Int,
        distanceMeters: Int,
        hoverboardsUsed: Int,
        powerUpsCollected: Int
    ) {
        ensureInitialized()
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        val updated = current.copy(
            coins = current.coins + coinsEarned,
            highScore = maxOf(current.highScore, score),
            totalRuns = current.totalRuns + 1,
            totalDistanceMeters = current.totalDistanceMeters + distanceMeters
        )
        dao.upsertProfile(updated)
        dao.insertRun(
            RunRecordEntity(
                score = score,
                coinsEarned = coinsEarned,
                distanceMeters = distanceMeters,
                characterId = current.selectedCharacterId
            )
        )

        val currentMissions = dao.getMissionsOnce()
        val updatedMissions = currentMissions.map { mission ->
            if (mission.isClaimed) {
                mission
            } else {
                val delta = when (MissionType.valueOf(mission.type)) {
                    MissionType.COLLECT_COINS -> coinsEarned
                    MissionType.RUN_DISTANCE -> distanceMeters
                    MissionType.USE_HOVERBOARD -> hoverboardsUsed
                    MissionType.COLLECT_POWERUPS -> powerUpsCollected
                    MissionType.SCORE_SINGLE_RUN -> 0
                }
                val nextProgress = if (mission.type == MissionType.SCORE_SINGLE_RUN.name) {
                    maxOf(mission.currentProgress, score).coerceAtMost(mission.targetValue)
                } else {
                    (mission.currentProgress + delta).coerceAtMost(mission.targetValue)
                }
                mission.copy(currentProgress = nextProgress)
            }
        }
        dao.upsertMissions(updatedMissions)
    }

    suspend fun selectOrBuyCharacter(character: RunnerCharacter): Boolean {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        val owned = current.ownedCharacters
        return if (character.id in owned) {
            dao.upsertProfile(current.copy(selectedCharacterId = character.id))
            true
        } else if (current.coins >= character.price) {
            val nextOwned = (owned + character.id).joinToString(",")
            dao.upsertProfile(
                current.copy(
                    coins = current.coins - character.price,
                    ownedCharactersCsv = nextOwned,
                    selectedCharacterId = character.id
                )
            )
            true
        } else {
            false
        }
    }

    suspend fun selectOrBuyBoard(board: HoverboardStyle): Boolean {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        val owned = current.ownedBoards
        return if (board.id in owned) {
            dao.upsertProfile(current.copy(selectedBoardId = board.id))
            true
        } else if (current.coins >= board.price) {
            val nextOwned = (owned + board.id).joinToString(",")
            dao.upsertProfile(
                current.copy(
                    coins = current.coins - board.price,
                    ownedBoardsCsv = nextOwned,
                    selectedBoardId = board.id
                )
            )
            true
        } else {
            false
        }
    }

    suspend fun buyHoverboardCharge(cost: Int = 75): Boolean {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        if (current.coins < cost) return false
        dao.upsertProfile(
            current.copy(
                coins = current.coins - cost,
                hoverboardCount = current.hoverboardCount + 1
            )
        )
        return true
    }

    suspend fun consumeHoverboard(): Boolean {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        if (current.hoverboardCount <= 0) return false
        dao.upsertProfile(current.copy(hoverboardCount = current.hoverboardCount - 1))
        return true
    }

    suspend fun spendCoinsForRevive(cost: Int): Boolean {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        if (current.coins < cost) return false
        dao.upsertProfile(current.copy(coins = current.coins - cost))
        return true
    }

    suspend fun upgradePowerUp(kind: PowerUpKind): Boolean {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        val level = when (kind) {
            PowerUpKind.MAGNET -> current.magnetLevel
            PowerUpKind.JETPACK -> current.jetpackLevel
            PowerUpKind.SNEAKERS -> current.sneakersLevel
            PowerUpKind.DOUBLE_SCORE -> current.doubleScoreLevel
        }
        val cost = kind.upgradeCost(level)
        if (level >= 5 || cost <= 0 || current.coins < cost) return false

        val updated = when (kind) {
            PowerUpKind.MAGNET -> current.copy(coins = current.coins - cost, magnetLevel = level + 1)
            PowerUpKind.JETPACK -> current.copy(coins = current.coins - cost, jetpackLevel = level + 1)
            PowerUpKind.SNEAKERS -> current.copy(coins = current.coins - cost, sneakersLevel = level + 1)
            PowerUpKind.DOUBLE_SCORE -> current.copy(coins = current.coins - cost, doubleScoreLevel = level + 1)
        }
        dao.upsertProfile(updated)
        return true
    }

    suspend fun claimMission(missionId: String): Boolean {
        val missionsList = dao.getMissionsOnce()
        val target = missionsList.firstOrNull { it.id == missionId } ?: return false
        if (target.isClaimed || target.currentProgress < target.targetValue) return false

        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        dao.upsertProfile(
            current.copy(
                coins = current.coins + target.rewardCoins,
                multiplierLevel = (current.multiplierLevel + 1).coerceAtMost(15)
            )
        )
        val updated = missionsList.map {
            if (it.id == missionId) it.copy(isClaimed = true) else it
        }
        dao.upsertMissions(updated)
        return true
    }

    suspend fun toggleSound() {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        dao.upsertProfile(current.copy(soundEnabled = !current.soundEnabled))
    }

    suspend fun toggleHaptics() {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        dao.upsertProfile(current.copy(hapticsEnabled = !current.hapticsEnabled))
    }

    private fun defaultMissions(): List<MissionEntity> = listOf(
        MissionEntity(
            id = "m_coins_100",
            title = "Pemburu Koin Pemula",
            description = "Kumpulkan 100 koin emas di rel metro",
            type = MissionType.COLLECT_COINS.name,
            targetValue = 100,
            rewardCoins = 120
        ),
        MissionEntity(
            id = "m_dist_500",
            title = "Pelari Lintas Stasiun",
            description = "Tempuh jarak total 500 meter",
            type = MissionType.RUN_DISTANCE.name,
            targetValue = 500,
            rewardCoins = 150
        ),
        MissionEntity(
            id = "m_board_2",
            title = "Aksi Papan Seluncur",
            description = "Aktifkan Hoverboard sebanyak 2 kali",
            type = MissionType.USE_HOVERBOARD.name,
            targetValue = 2,
            rewardCoins = 140
        ),
        MissionEntity(
            id = "m_power_4",
            title = "Kolektor Power-Up",
            description = "Ambil 4 item Magnet, Jetpack, Sepatu, atau 2x",
            type = MissionType.COLLECT_POWERUPS.name,
            targetValue = 4,
            rewardCoins = 180
        ),
        MissionEntity(
            id = "m_score_2500",
            title = "Raja Rel Kota",
            description = "Capai skor 2.500 dalam satu kali lari",
            type = MissionType.SCORE_SINGLE_RUN.name,
            targetValue = 2500,
            rewardCoins = 250
        ),
        MissionEntity(
            id = "m_dist_2000",
            title = "Maraton Ekspres",
            description = "Tempuh jarak akumulasi 2.000 meter",
            type = MissionType.RUN_DISTANCE.name,
            targetValue = 2000,
            rewardCoins = 320
        )
    )
}
