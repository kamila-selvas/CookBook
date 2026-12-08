package com.example.cookbook.ui.recipes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cookbook.domain.model.HapticEffect
import com.example.cookbook.domain.model.RecipeDurationUtils
import com.example.cookbook.domain.repository.CookingAlarmRepository
import com.example.cookbook.domain.usecase.GetRecipeByIdUseCase
import com.example.cookbook.domain.usecase.IsHapticAvailableUseCase
import com.example.cookbook.domain.usecase.PerformHapticUseCase
import com.example.cookbook.domain.usecase.StartCookingTimerUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

data class CookingModeUiState(
    val recipeName: String = "",
    val steps: List<String> = emptyList(),
    val currentStepIndex: Int = 0,
    val initialMinutes: Int = 15,
    val initialDurationSeconds: Long = 15L * 60L,
    val remainingSeconds: Long = 15L * 60L,
    val isRunning: Boolean = false,
    val isFinished: Boolean = false,
    val isVibrationAvailable: Boolean = true,
    val canScheduleExactAlarms: Boolean = true,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
) {
    val currentStepText: String
        get() = steps.getOrNull(currentStepIndex).orEmpty()

    val currentStepNotificationLabel: String
        get() = if (steps.isEmpty()) {
            "Paso 1: Preparación general"
        } else {
            "Paso ${currentStepIndex + 1} de ${steps.size}: ${steps[currentStepIndex]}"
        }
}

@HiltViewModel
class CookingModeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getRecipeByIdUseCase: GetRecipeByIdUseCase,
    private val startCookingTimerUseCase: StartCookingTimerUseCase,
    private val isHapticAvailableUseCase: IsHapticAvailableUseCase,
    private val performHapticUseCase: PerformHapticUseCase,
    private val cookingAlarmRepository: CookingAlarmRepository? = null
) : ViewModel() {

    private val recipeId: Int = savedStateHandle.get<Int>("recipeId") ?: 0
    private var timerJob: Job? = null
    private var activeAlarmToken: Long = 0L

    private val _uiState = MutableStateFlow(
        CookingModeUiState(
            isVibrationAvailable = isHapticAvailableUseCase(),
            canScheduleExactAlarms = cookingAlarmRepository?.canScheduleExactAlarms() ?: true
        )
    )
    val uiState: StateFlow<CookingModeUiState> = _uiState.asStateFlow()

    init {
        loadRecipe()
    }

    fun refreshAlarmCapability() {
        _uiState.update {
            it.copy(canScheduleExactAlarms = cookingAlarmRepository?.canScheduleExactAlarms() ?: true)
        }
    }

    fun loadRecipe() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = getRecipeByIdUseCase(recipeId)
            result.fold(
                onSuccess = { recipe ->
                    val parsedSteps = parseRecipeSteps(recipe.instrucciones)
                    val defaultSeconds = recipe.effectiveDurationSeconds()?.takeIf { it > 0L }
                        ?: (DEFAULT_MINUTES * 60L)
                    val boundedDefault = defaultSeconds.coerceAtMost(RecipeDurationUtils.MAX_COOKING_DURATION_SECONDS)
                    val activeTimer = cookingAlarmRepository?.getActiveTimer(recipeId)

                    if (activeTimer != null) {
                        val diffMillis = activeTimer.triggerAtEpochMillis - System.currentTimeMillis()
                        val remainingFromWallClock = if (diffMillis > 0L) (diffMillis + 999L) / 1000L else 0L
                        if (remainingFromWallClock > 0L) {
                            activeAlarmToken = activeTimer.alarmToken
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    recipeName = recipe.nombre,
                                    steps = parsedSteps,
                                    initialMinutes = (activeTimer.totalDurationSeconds / 60L).toInt(),
                                    initialDurationSeconds = activeTimer.totalDurationSeconds,
                                    remainingSeconds = remainingFromWallClock,
                                    isRunning = true,
                                    isFinished = false,
                                    canScheduleExactAlarms = cookingAlarmRepository?.canScheduleExactAlarms() ?: true
                                )
                            }
                            startCountdownTicker(remainingFromWallClock, activeTimer.alarmToken)
                            return@fold
                        } else {
                            cookingAlarmRepository?.triggerAlarmIfNotFired(
                                recipeId = activeTimer.recipeId,
                                recipeName = activeTimer.recipeName,
                                stepLabel = activeTimer.stepLabel,
                                alarmToken = activeTimer.alarmToken
                            )
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    recipeName = recipe.nombre,
                                    steps = parsedSteps,
                                    initialMinutes = (boundedDefault / 60L).toInt(),
                                    initialDurationSeconds = boundedDefault,
                                    remainingSeconds = 0L,
                                    isRunning = false,
                                    isFinished = true,
                                    canScheduleExactAlarms = cookingAlarmRepository?.canScheduleExactAlarms() ?: true
                                )
                            }
                            return@fold
                        }
                    }

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            recipeName = recipe.nombre,
                            steps = parsedSteps,
                            initialMinutes = (boundedDefault / 60L).toInt(),
                            initialDurationSeconds = boundedDefault,
                            remainingSeconds = boundedDefault,
                            isRunning = false,
                            isFinished = false,
                            canScheduleExactAlarms = cookingAlarmRepository?.canScheduleExactAlarms() ?: true
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "No se pudo cargar la receta."
                        )
                    }
                }
            )
        }
    }

    fun previousStep() {
        _uiState.update { current ->
            if (current.currentStepIndex > 0) {
                current.copy(currentStepIndex = current.currentStepIndex - 1)
            } else {
                current
            }
        }
        performHapticUseCase(HapticEffect.LIGHT_CLICK)
    }

    fun nextStep() {
        _uiState.update { current ->
            if (current.currentStepIndex + 1 < current.steps.size) {
                current.copy(currentStepIndex = current.currentStepIndex + 1)
            } else {
                current
            }
        }
        performHapticUseCase(HapticEffect.LIGHT_CLICK)
    }

    fun incrementMinutes() {
        if (_uiState.value.isRunning) return
        _uiState.update { current ->
            val newSeconds = (current.initialDurationSeconds + 60L)
                .coerceAtMost(RecipeDurationUtils.MAX_COOKING_DURATION_SECONDS)
            current.copy(
                initialMinutes = (newSeconds / 60L).toInt(),
                initialDurationSeconds = newSeconds,
                remainingSeconds = newSeconds,
                isFinished = false
            )
        }
        performHapticUseCase(HapticEffect.LIGHT_CLICK)
    }

    fun decrementMinutes() {
        if (_uiState.value.isRunning) return
        _uiState.update { current ->
            val minAllowed = if (current.initialDurationSeconds >= 60L) 60L else current.initialDurationSeconds
            val newSeconds = (current.initialDurationSeconds - 60L).coerceAtLeast(minAllowed)
            current.copy(
                initialMinutes = (newSeconds / 60L).toInt(),
                initialDurationSeconds = newSeconds,
                remainingSeconds = newSeconds,
                isFinished = false
            )
        }
        performHapticUseCase(HapticEffect.LIGHT_CLICK)
    }

    fun startTimer() {
        val current = _uiState.value
        if (current.isRunning) return

        val seconds = if (current.isFinished || current.remainingSeconds <= 0L) {
            current.initialDurationSeconds
        } else {
            current.remainingSeconds
        }.coerceAtLeast(1L)

        val alarmToken = nextAlarmToken()
        activeAlarmToken = alarmToken

        cookingAlarmRepository?.scheduleTimerAlarm(
            recipeId = recipeId,
            recipeName = current.recipeName.ifBlank { "Receta CookBook" },
            stepLabel = current.currentStepNotificationLabel,
            durationSeconds = seconds,
            alarmToken = alarmToken
        )

        startCountdownTicker(seconds, alarmToken)
        performHapticUseCase(HapticEffect.LIGHT_CLICK)
    }

    fun pauseTimer() {
        timerJob?.cancel()
        timerJob = null
        activeAlarmToken = 0L
        cookingAlarmRepository?.cancelTimerAlarm(recipeId)
        _uiState.update { it.copy(isRunning = false) }
        performHapticUseCase(HapticEffect.LIGHT_CLICK)
    }

    fun resetTimer() {
        timerJob?.cancel()
        timerJob = null
        activeAlarmToken = 0L
        cookingAlarmRepository?.cancelTimerAlarm(recipeId)
        _uiState.update { current ->
            current.copy(
                isRunning = false,
                isFinished = false,
                remainingSeconds = current.initialDurationSeconds
            )
        }
        performHapticUseCase(HapticEffect.LIGHT_CLICK)
    }

    private fun startCountdownTicker(seconds: Long, alarmToken: Long) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRunning = true,
                    isFinished = false,
                    remainingSeconds = seconds
                )
            }
            val delegateHapticToAlarmRepo = cookingAlarmRepository != null
            startCookingTimerUseCase.fromDurationSeconds(
                totalSeconds = seconds,
                triggerHapticAtZero = !delegateHapticToAlarmRepo
            ).collect { sec ->
                _uiState.update { current ->
                    current.copy(
                        remainingSeconds = sec,
                        isRunning = sec > 0L,
                        isFinished = sec == 0L
                    )
                }
                if (sec == 0L && activeAlarmToken == alarmToken) {
                    val snapshot = _uiState.value
                    cookingAlarmRepository?.triggerAlarmIfNotFired(
                        recipeId = recipeId,
                        recipeName = snapshot.recipeName.ifBlank { "Receta CookBook" },
                        stepLabel = snapshot.currentStepNotificationLabel,
                        alarmToken = alarmToken
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Solo detiene la corrutina de UI; la alarma en AlarmManager sigue activa si el temporizador corre.
        timerJob?.cancel()
        timerJob = null
    }

    companion object {
        private const val DEFAULT_MINUTES = 15L
        private val tokenCounter = AtomicLong(0L)

        internal fun nextAlarmToken(): Long {
            val base = System.currentTimeMillis().coerceAtLeast(1L)
            return base + tokenCounter.incrementAndGet()
        }

        internal fun parseRecipeSteps(instrucciones: String): List<String> {
            return instrucciones
                .lines()
                .map { it.trim() }
                .filter { it.isNotBlank() }
        }
    }
}
