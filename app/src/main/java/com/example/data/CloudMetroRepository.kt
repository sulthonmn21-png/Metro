package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudMetroRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    private fun sanitizedDisplayName(rawName: String?): String {
        val trimmed = rawName?.trim().orEmpty()
        return if (trimmed.isEmpty()) "Pelari Metro" else trimmed.take(40)
    }

    fun observeProfile(userId: String): Flow<PlayerProfileEntity> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Sesi pengguna berubah." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    val model = snapshot.toObject(
                        CloudPlayerProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    model?.toLocalEntity() ?: PlayerProfileEntity()
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMissions(userId: String): Flow<List<MissionEntity>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Sesi pengguna berubah." }
        val path = "users/$uid/missions"
        emitAll(
            db.collection("users").document(uid).collection("missions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudMission::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toLocalEntity() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePersonalRuns(userId: String): Flow<List<CloudRunRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Sesi pengguna berubah." }
        val path = "users/$uid/runs"
        emitAll(
            db.collection("users").document(uid).collection("runs")
                .orderBy("score", Query.Direction.DESCENDING)
                .limit(15)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudRunRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeGlobalLeaderboard(): Flow<List<LeaderboardEntry>> = flow {
        val uid = requireUserId()
        val path = "leaderboard"
        emitAll(
            db.collection("leaderboard")
                .whereGreaterThanOrEqualTo("bestScore", 0L)
                .orderBy("bestScore", Query.Direction.DESCENDING)
                .limit(25)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LeaderboardEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserInitialized(userId: String, displayName: String?): Result<Unit> {
        val userDocPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna tidak cocok." }
            val safeName = sanitizedDisplayName(displayName)
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (!userSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "coins" to 150L,
                    "highScore" to 0L,
                    "totalRuns" to 0L,
                    "totalDistanceMeters" to 0L,
                    "multiplierLevel" to 1L,
                    "selectedCharacterId" to RunnerCharacter.RAKA.id,
                    "selectedBoardId" to HoverboardStyle.CLASSIC.id,
                    "ownedCharacters" to listOf(RunnerCharacter.RAKA.id),
                    "ownedBoards" to listOf(HoverboardStyle.CLASSIC.id),
                    "hoverboardCount" to 3L,
                    "magnetLevel" to 1L,
                    "jetpackLevel" to 1L,
                    "sneakersLevel" to 1L,
                    "doubleScoreLevel" to 1L,
                    "soundEnabled" to true,
                    "hapticsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(payload).await()
            }

            val missionsCol = userRef.collection("missions")
            val existingMissions = missionsCol.get().await()
            if (existingMissions.isEmpty) {
                val batch = db.batch()
                for (m in defaultMissions()) {
                    val mRef = missionsCol.document(m.id)
                    batch.set(
                        mRef,
                        mapOf(
                            "userId" to uid,
                            "title" to m.title,
                            "description" to m.description,
                            "type" to m.type,
                            "targetValue" to m.targetValue.toLong(),
                            "currentProgress" to 0L,
                            "rewardCoins" to m.rewardCoins.toLong(),
                            "claimed" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }

            val leaderboardRef = db.collection("leaderboard").document(uid)
            val lbSnap = leaderboardRef.get().await()
            if (!lbSnap.exists()) {
                leaderboardRef.set(
                    mapOf(
                        "userId" to uid,
                        "playerName" to safeName,
                        "bestScore" to 0L,
                        "bestDistanceMeters" to 0L,
                        "characterId" to RunnerCharacter.RAKA.id,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userDocPath)
            Result.failure(e)
        }
    }

    suspend fun recordCompletedRun(
        score: Int,
        coinsEarned: Int,
        distanceMeters: Int,
        hoverboardsUsed: Int,
        powerUpsCollected: Int,
        displayName: String?
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val safeScore = score.coerceIn(0, 100_000_000)
            val safeCoins = coinsEarned.coerceIn(0, 1_000_000)
            val safeDist = distanceMeters.coerceIn(0, 10_000_000)
            val safeName = sanitizedDisplayName(displayName)

            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val current = userRef.get().await()
                .toObject(CloudPlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: CloudPlayerProfile(userId = uid, displayName = safeName)

            val newHighScore = maxOf(current.highScore, safeScore.toLong())
            val newBestDist = maxOf(current.totalDistanceMeters + safeDist.toLong(), safeDist.toLong())

            userRef.update(
                mapOf(
                    "coins" to (current.coins + safeCoins.toLong()).coerceAtMost(100_000_000L),
                    "highScore" to newHighScore,
                    "totalRuns" to (current.totalRuns + 1L),
                    "totalDistanceMeters" to (current.totalDistanceMeters + safeDist.toLong()).coerceAtMost(100_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val runRef = userRef.collection("runs").document()
            path = runRef.path
            runRef.set(
                mapOf(
                    "userId" to uid,
                    "score" to safeScore.toLong(),
                    "coinsEarned" to safeCoins.toLong(),
                    "distanceMeters" to safeDist.toLong(),
                    "characterId" to RunnerCharacter.fromId(current.selectedCharacterId).id,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Update public global leaderboard if improved or missing
            val lbRef = db.collection("leaderboard").document(uid)
            path = lbRef.path
            val lbSnap = lbRef.get().await()
            if (!lbSnap.exists()) {
                lbRef.set(
                    mapOf(
                        "userId" to uid,
                        "playerName" to safeName,
                        "bestScore" to newHighScore,
                        "bestDistanceMeters" to safeDist.toLong(),
                        "characterId" to RunnerCharacter.fromId(current.selectedCharacterId).id,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val existingBest = lbSnap.getLong("bestScore") ?: 0L
                val existingBestDist = lbSnap.getLong("bestDistanceMeters") ?: 0L
                lbRef.update(
                    mapOf(
                        "playerName" to safeName,
                        "bestScore" to maxOf(existingBest, safeScore.toLong()),
                        "bestDistanceMeters" to maxOf(existingBestDist, safeDist.toLong()),
                        "characterId" to RunnerCharacter.fromId(current.selectedCharacterId).id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Update missions progress
            val missionsCol = userRef.collection("missions")
            path = missionsCol.path
            val missionDocs = missionsCol.get().await().toObjects(CloudMission::class.java)
            val batch = db.batch()
            var hasMissionUpdates = false
            for (m in missionDocs) {
                if (m.claimed || m.id.isBlank()) continue
                val typeEnum = MissionType.entries.firstOrNull { it.name == m.type } ?: continue
                val delta = when (typeEnum) {
                    MissionType.COLLECT_COINS -> safeCoins.toLong()
                    MissionType.RUN_DISTANCE -> safeDist.toLong()
                    MissionType.USE_HOVERBOARD -> hoverboardsUsed.toLong()
                    MissionType.COLLECT_POWERUPS -> powerUpsCollected.toLong()
                    MissionType.SCORE_SINGLE_RUN -> 0L
                }
                val nextProgress = if (typeEnum == MissionType.SCORE_SINGLE_RUN) {
                    maxOf(m.currentProgress, safeScore.toLong()).coerceAtMost(m.targetValue)
                } else {
                    (m.currentProgress + delta).coerceAtMost(m.targetValue)
                }
                if (nextProgress != m.currentProgress) {
                    hasMissionUpdates = true
                    batch.update(
                        missionsCol.document(m.id),
                        mapOf(
                            "currentProgress" to nextProgress,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            if (hasMissionUpdates) {
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun selectOrBuyCharacter(character: RunnerCharacter): Result<Boolean> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val current = userRef.get().await().toObject(CloudPlayerProfile::class.java)
                ?: return Result.success(false)
            val owned = current.ownedCharacters
            if (character.id in owned) {
                userRef.update(
                    mapOf(
                        "selectedCharacterId" to character.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(true)
            } else if (current.coins >= character.price) {
                val updatedOwned = (owned + character.id).distinct().take(4)
                userRef.update(
                    mapOf(
                        "coins" to (current.coins - character.price.toLong()),
                        "ownedCharacters" to updatedOwned,
                        "selectedCharacterId" to character.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(true)
            } else {
                Result.success(false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun selectOrBuyBoard(board: HoverboardStyle): Result<Boolean> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val current = userRef.get().await().toObject(CloudPlayerProfile::class.java)
                ?: return Result.success(false)
            val owned = current.ownedBoards
            if (board.id in owned) {
                userRef.update(
                    mapOf(
                        "selectedBoardId" to board.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(true)
            } else if (current.coins >= board.price) {
                val updatedOwned = (owned + board.id).distinct().take(4)
                userRef.update(
                    mapOf(
                        "coins" to (current.coins - board.price.toLong()),
                        "ownedBoards" to updatedOwned,
                        "selectedBoardId" to board.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(true)
            } else {
                Result.success(false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun buyHoverboardCharge(cost: Int = 75): Result<Boolean> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val current = userRef.get().await().toObject(CloudPlayerProfile::class.java)
                ?: return Result.success(false)
            if (current.coins < cost || current.hoverboardCount >= 9999L) {
                return Result.success(false)
            }
            userRef.update(
                mapOf(
                    "coins" to (current.coins - cost.toLong()),
                    "hoverboardCount" to (current.hoverboardCount + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun consumeHoverboard(): Result<Boolean> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val current = userRef.get().await().toObject(CloudPlayerProfile::class.java)
                ?: return Result.success(false)
            if (current.hoverboardCount <= 0L) return Result.success(false)
            userRef.update(
                mapOf(
                    "hoverboardCount" to (current.hoverboardCount - 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun spendCoinsForRevive(cost: Int): Result<Boolean> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val current = userRef.get().await().toObject(CloudPlayerProfile::class.java)
                ?: return Result.success(false)
            if (current.coins < cost) return Result.success(false)
            userRef.update(
                mapOf(
                    "coins" to (current.coins - cost.toLong()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun upgradePowerUp(kind: PowerUpKind): Result<Boolean> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val current = userRef.get().await().toObject(CloudPlayerProfile::class.java)
                ?: return Result.success(false)
            val level = when (kind) {
                PowerUpKind.MAGNET -> current.magnetLevel.toInt()
                PowerUpKind.JETPACK -> current.jetpackLevel.toInt()
                PowerUpKind.SNEAKERS -> current.sneakersLevel.toInt()
                PowerUpKind.DOUBLE_SCORE -> current.doubleScoreLevel.toInt()
            }
            val cost = kind.upgradeCost(level)
            if (level >= 5 || cost <= 0 || current.coins < cost) {
                return Result.success(false)
            }
            val fieldName = when (kind) {
                PowerUpKind.MAGNET -> "magnetLevel"
                PowerUpKind.JETPACK -> "jetpackLevel"
                PowerUpKind.SNEAKERS -> "sneakersLevel"
                PowerUpKind.DOUBLE_SCORE -> "doubleScoreLevel"
            }
            userRef.update(
                mapOf(
                    "coins" to (current.coins - cost.toLong()),
                    fieldName to (level + 1).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun claimMission(missionId: String): Result<Boolean> {
        var path = "users"
        return try {
            val uid = requireUserId()
            require(missionId.isNotBlank())
            val userRef = db.collection("users").document(uid)
            val missionRef = userRef.collection("missions").document(missionId)
            path = missionRef.path
            val mission = missionRef.get().await().toObject(CloudMission::class.java)
                ?: return Result.success(false)
            if (mission.claimed || mission.currentProgress < mission.targetValue) {
                return Result.success(false)
            }
            val user = userRef.get().await().toObject(CloudPlayerProfile::class.java)
                ?: return Result.success(false)

            val batch = db.batch()
            batch.update(
                missionRef,
                mapOf(
                    "claimed" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "coins" to (user.coins + mission.rewardCoins).coerceAtMost(100_000_000L),
                    "multiplierLevel" to (user.multiplierLevel + 1L).coerceAtMost(15L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleSound(currentEnabled: Boolean): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            userRef.update(
                mapOf(
                    "soundEnabled" to !currentEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleHaptics(currentEnabled: Boolean): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            userRef.update(
                mapOf(
                    "hapticsEnabled" to !currentEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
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
