package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SoundFxPlayer
import com.example.data.CloudMetroRepository
import com.example.data.CloudRunRecord
import com.example.data.HoverboardStyle
import com.example.data.LeaderboardEntry
import com.example.data.MissionEntity
import com.example.data.PlayerProfileEntity
import com.example.data.PowerUpKind
import com.example.data.RunnerCharacter
import com.example.game.GameEvent
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class MetroViewModel(
    private val repository: CloudMetroRepository,
    private val currentUserId: String,
    private val currentUserDisplayName: String?,
    val soundFx: SoundFxPlayer
) : ViewModel() {

    private val _initError = MutableStateFlow<String?>(null)
    val initError: StateFlow<String?> = _initError.asStateFlow()

    val profileState: StateFlow<UiState<PlayerProfileEntity>> = repository.observeProfile(currentUserId)
        .map<PlayerProfileEntity, UiState<PlayerProfileEntity>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing profile", root)
            emit(UiState.Error(root.message ?: "Gagal memuat profil cloud"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val missionsState: StateFlow<UiState<List<MissionEntity>>> = repository.observeMissions(currentUserId)
        .map<List<MissionEntity>, UiState<List<MissionEntity>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing missions", root)
            emit(UiState.Error(root.message ?: "Gagal memuat misi"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val personalRunsState: StateFlow<UiState<List<CloudRunRecord>>> = repository.observePersonalRuns(currentUserId)
        .map<List<CloudRunRecord>, UiState<List<CloudRunRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing personal runs", root)
            emit(UiState.Error(root.message ?: "Gagal memuat riwayat lari"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> = repository.observeGlobalLeaderboard()
        .map<List<LeaderboardEntry>, UiState<List<LeaderboardEntry>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing global leaderboard", root)
            emit(UiState.Error(root.message ?: "Gagal memuat papan peringkat global"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val toastMessage = _toastMessage.asSharedFlow()

    init {
        viewModelScope.launch {
            val res = repository.ensureUserInitialized(currentUserId, currentUserDisplayName)
            res.onFailure { err ->
                _initError.value = err.localizedMessage ?: "Gagal sinkronisasi awal ke cloud"
            }
        }
        viewModelScope.launch {
            profileState.collect { state ->
                if (state is UiState.Success) {
                    soundFx.enabled = state.data.soundEnabled
                }
            }
        }
    }

    fun retryInitialization() {
        viewModelScope.launch {
            _initError.value = null
            val res = repository.ensureUserInitialized(currentUserId, currentUserDisplayName)
            res.onFailure { err ->
                _initError.value = err.localizedMessage ?: "Gagal menyambungkan ke cloud"
            }
        }
    }

    fun handleGameEvent(event: GameEvent) {
        when (event) {
            GameEvent.CoinCollected -> soundFx.playCoin()
            GameEvent.Jumped -> soundFx.playJump()
            GameEvent.Slid -> soundFx.playSlide()
            GameEvent.Swiped -> soundFx.playSwipe()
            is GameEvent.PowerUpPicked -> soundFx.playPowerUp()
            GameEvent.HoverboardActivated -> {
                soundFx.playHoverboard()
                viewModelScope.launch {
                    repository.consumeHoverboard()
                }
            }
            GameEvent.HoverboardShieldUsed -> soundFx.playCrash()
            GameEvent.Stumbled -> soundFx.playCrash()
            GameEvent.Crashed -> soundFx.playCrash()
        }
    }

    fun saveCompletedRun(
        score: Int,
        coinsEarned: Int,
        distanceMeters: Int,
        hoverboardsUsed: Int,
        powerUpsCollected: Int
    ) {
        viewModelScope.launch {
            repository.recordCompletedRun(
                score = score,
                coinsEarned = coinsEarned,
                distanceMeters = distanceMeters,
                hoverboardsUsed = hoverboardsUsed,
                powerUpsCollected = powerUpsCollected,
                displayName = currentUserDisplayName
            ).onFailure {
                _toastMessage.tryEmit("Skor gagal tersimpan ke cloud, periksa koneksi.")
            }
        }
    }

    suspend fun trySpendCoinsForRevive(cost: Int): Boolean {
        val result = repository.spendCoinsForRevive(cost)
        val ok = result.getOrDefault(false)
        if (!ok) {
            _toastMessage.tryEmit("Koin tidak cukup ($cost koin dibutuhkan)")
        }
        return ok
    }

    fun selectOrBuyCharacter(character: RunnerCharacter) {
        viewModelScope.launch {
            repository.selectOrBuyCharacter(character)
                .onSuccess { ok ->
                    if (!ok) _toastMessage.tryEmit("Koin belum cukup untuk ${character.displayName}")
                }
                .onFailure {
                    _toastMessage.tryEmit("Gagal memperbarui karakter di cloud")
                }
        }
    }

    fun selectOrBuyBoard(board: HoverboardStyle) {
        viewModelScope.launch {
            repository.selectOrBuyBoard(board)
                .onSuccess { ok ->
                    if (!ok) _toastMessage.tryEmit("Koin belum cukup untuk ${board.displayName}")
                }
                .onFailure {
                    _toastMessage.tryEmit("Gagal memperbarui hoverboard di cloud")
                }
        }
    }

    fun buyHoverboardCharge() {
        viewModelScope.launch {
            repository.buyHoverboardCharge(75)
                .onSuccess { ok ->
                    _toastMessage.tryEmit(
                        if (ok) "+1 Hoverboard ditambahkan!" else "Koin belum cukup (butuh 75 koin)"
                    )
                }
                .onFailure {
                    _toastMessage.tryEmit("Gagal membeli hoverboard")
                }
        }
    }

    fun upgradePowerUp(kind: PowerUpKind) {
        viewModelScope.launch {
            repository.upgradePowerUp(kind)
                .onSuccess { ok ->
                    if (!ok) _toastMessage.tryEmit("Koin belum cukup atau level sudah maksimal")
                }
                .onFailure {
                    _toastMessage.tryEmit("Gagal meningkatkan power-up")
                }
        }
    }

    fun claimMission(missionId: String) {
        viewModelScope.launch {
            repository.claimMission(missionId)
                .onSuccess { ok ->
                    if (ok) {
                        soundFx.playPowerUp()
                        _toastMessage.tryEmit("Hadiah diklaim! Pengganda skor naik +1x")
                    }
                }
                .onFailure {
                    _toastMessage.tryEmit("Gagal mengklaim misi")
                }
        }
    }

    fun toggleSound() {
        val current = (profileState.value as? UiState.Success)?.data?.soundEnabled ?: true
        viewModelScope.launch { repository.toggleSound(current) }
    }

    fun toggleHaptics() {
        val current = (profileState.value as? UiState.Success)?.data?.hapticsEnabled ?: true
        viewModelScope.launch { repository.toggleHaptics(current) }
    }

    private companion object {
        const val TAG = "MetroVM"
    }
}
