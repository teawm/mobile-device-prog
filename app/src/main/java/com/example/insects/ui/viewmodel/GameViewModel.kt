package com.example.insects.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.insects.GameRepository
import com.example.insects.GameSessionEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val KEY_SCORE = "game_score"
private const val KEY_TIME_LEFT = "game_time_left"
private const val KEY_HITS = "game_hits"
private const val KEY_MISSES = "game_misses"
private const val KEY_IS_RUNNING = "game_is_running"
private const val KEY_STARTED_AT = "game_started_at"
private const val KEY_IS_BONUS_ACTIVE = "game_is_bonus_active"
private const val KEY_NEXT_BONUS_TIME = "game_next_bonus_time"
private const val KEY_NEXT_GOLD_BUG_TIME = "game_next_gold_bug_time"
private const val KEY_IS_BONUS_ON_SCREEN = "game_is_bonus_on_screen"
private const val KEY_IS_GOLD_BUG_ON_SCREEN = "game_is_gold_bug_on_screen"

class GameViewModel(
    private val repository: GameRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private var timerJob: Job? = null
    private var bonusDisableJob: Job? = null

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _uiState = MutableStateFlow(
        GameState(
            score = savedStateHandle.get<Int>(KEY_SCORE) ?: 0,
            timeLeft = savedStateHandle.get<Int>(KEY_TIME_LEFT) ?: 60,
            hits = savedStateHandle.get<Int>(KEY_HITS) ?: 0,
            misses = savedStateHandle.get<Int>(KEY_MISSES) ?: 0,
            isRunning = savedStateHandle.get<Boolean>(KEY_IS_RUNNING) ?: false,
            gameStartedAt = savedStateHandle.get<Long>(KEY_STARTED_AT) ?: 0L,
            isBonusActive = savedStateHandle.get<Boolean>(KEY_IS_BONUS_ACTIVE) ?: false,
            nextBonusTime = savedStateHandle.get<Long>(KEY_NEXT_BONUS_TIME) ?: 0L,
            nextGoldBugTime = savedStateHandle.get<Long>(KEY_NEXT_GOLD_BUG_TIME) ?: 0L,
            isBonusOnScreen = savedStateHandle.get<Boolean>(KEY_IS_BONUS_ON_SCREEN) ?: false,
            isGoldBugOnScreen = savedStateHandle.get<Boolean>(KEY_IS_GOLD_BUG_ON_SCREEN) ?: false
        )
    )
    val uiState: StateFlow<GameState> = _uiState.asStateFlow()

    private fun updateState(update: GameState.() -> GameState) {
        val newState = _uiState.value.update()
        _uiState.value = newState

        savedStateHandle[KEY_SCORE] = newState.score
        savedStateHandle[KEY_TIME_LEFT] = newState.timeLeft
        savedStateHandle[KEY_HITS] = newState.hits
        savedStateHandle[KEY_MISSES] = newState.misses
        savedStateHandle[KEY_IS_RUNNING] = newState.isRunning
        savedStateHandle[KEY_STARTED_AT] = newState.gameStartedAt
        savedStateHandle[KEY_IS_BONUS_ACTIVE] = newState.isBonusActive
        savedStateHandle[KEY_NEXT_BONUS_TIME] = newState.nextBonusTime
        savedStateHandle[KEY_NEXT_GOLD_BUG_TIME] = newState.nextGoldBugTime
        savedStateHandle[KEY_IS_BONUS_ON_SCREEN] = newState.isBonusOnScreen
        savedStateHandle[KEY_IS_GOLD_BUG_ON_SCREEN] = newState.isGoldBugOnScreen
    }

    fun startGame(playerId: Int, duration: Int, speed: Int, maxBugs: Int, difficulty: Int) {
        if (_uiState.value.isRunning) return

        val now = System.currentTimeMillis()
        updateState {
            copy(
                score = 0, timeLeft = duration, hits = 0, misses = 0,
                isRunning = true, gameStartedAt = now, isBonusActive = false,
                nextBonusTime = now + 15000, nextGoldBugTime = now + 20000,
                isBonusOnScreen = false, isGoldBugOnScreen = false
            )
        }

        timerJob = viewModelScope.launch {
            while (isActive && _uiState.value.timeLeft > 0) {
                delay(1000)
                updateState { copy(timeLeft = timeLeft - 1) }
            }
            if (_uiState.value.timeLeft <= 0) stopGame(playerId, difficulty)
        }
    }

    fun stopGame(playerId: Int, difficulty: Int) {
        if (!_uiState.value.isRunning) return
        timerJob?.cancel()
        bonusDisableJob?.cancel()

        val currentState = _uiState.value
        updateState { copy(isRunning = false) }

        viewModelScope.launch {
            val duration = ((System.currentTimeMillis() - currentState.gameStartedAt) / 1000).toInt()
            val session = GameSessionEntity(
                playerId = playerId, score = currentState.score, difficulty = "LEVEL_$difficulty",
                hits = currentState.hits, misses = currentState.misses,
                durationSeconds = duration, timestamp = System.currentTimeMillis()
            )
            val existingSession = repository.getSessionByPlayerAndDifficulty(playerId, session.difficulty)
            val isNewRecord = existingSession == null || session.score > existingSession.score

            repository.insertOrUpdateSession(session)

            _toastMessage.value = if (isNewRecord) "🏆 Новый рекорд! Счет: ${currentState.score}"
            else "Результат сохранен! Счет: ${currentState.score}"
        }
    }

    fun clearToast() { _toastMessage.value = null }

    fun addScore(points: Int) { updateState { copy(score = score + points) } }
    fun registerHit() { updateState { copy(hits = hits + 1) } }
    fun registerMiss() { updateState { copy(misses = misses + 1) } }

    fun activateBonus() {
        updateState { copy(isBonusActive = true) }
        bonusDisableJob?.cancel()
        bonusDisableJob = viewModelScope.launch {
            delay(5000)
            deactivateBonus()
        }
    }

    fun deactivateBonus() { updateState { copy(isBonusActive = false) } }

    fun updateNextBonusTime(time: Long) { updateState { copy(nextBonusTime = time) } }
    fun updateNextGoldBugTime(time: Long) { updateState { copy(nextGoldBugTime = time) } }

    fun setBonusOnScreen(isOnScreen: Boolean) { updateState { copy(isBonusOnScreen = isOnScreen) } }
    fun setGoldBugOnScreen(isOnScreen: Boolean) { updateState { copy(isGoldBugOnScreen = isOnScreen) } }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        bonusDisableJob?.cancel()
    }
}

data class GameState(
    val score: Int, val timeLeft: Int, val hits: Int, val misses: Int,
    val isRunning: Boolean, val gameStartedAt: Long, val isBonusActive: Boolean,
    val nextBonusTime: Long, val nextGoldBugTime: Long,
    val isBonusOnScreen: Boolean, val isGoldBugOnScreen: Boolean
)