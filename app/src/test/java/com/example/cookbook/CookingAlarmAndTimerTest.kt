package com.example.cookbook

import androidx.lifecycle.SavedStateHandle
import com.example.cookbook.data.alarm.CookingTimerStateStore
import com.example.cookbook.data.alarm.TimerKeyValueStore
import com.example.cookbook.domain.model.HapticEffect
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.repository.ActiveCookingTimer
import com.example.cookbook.domain.usecase.GetRecipeByIdUseCase
import com.example.cookbook.domain.usecase.IsHapticAvailableUseCase
import com.example.cookbook.domain.usecase.PerformHapticUseCase
import com.example.cookbook.domain.usecase.StartCookingTimerUseCase
import com.example.cookbook.ui.recipes.CookingModeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CookingAlarmAndTimerTest {

    private val testDispatcher = StandardTestDispatcher()

    private class InMemoryTimerKeyValueStore : TimerKeyValueStore {
        private val strings = mutableMapOf<String, String>()
        private val longs = mutableMapOf<String, Long>()

        override fun getString(key: String): String? = strings[key]
        override fun putString(key: String, value: String) {
            strings[key] = value
        }
        override fun remove(key: String) {
            strings.remove(key)
        }
        override fun getAllKeys(): Set<String> = strings.keys.toSet()
        override fun getLong(key: String, defaultValue: Long): Long = longs[key] ?: defaultValue
        override fun putLong(key: String, value: Long) {
            longs[key] = value
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun timer_usesFullHoursMinutesSecondsDuration_andFiresAlarmWithRecipeAndStepOnce() = runTest {
        val fakeRecipeRepo = FakeRecipeRepository().apply {
            recipesToReturn = listOf(
                Recipe(
                    id = 42,
                    nombre = "Caldo Tlalpeño",
                    ingredientes = "Pollo, Chipotle",
                    instrucciones = "Paso 1: Sofreír verduras\nPaso 2: Cocer caldo",
                    tiempoPreparacion = 135,
                    duracionSegundos = 8130L // 2 h 15 min 30 s
                )
            )
        }
        val fakeHapticRepo = FakeHapticRepository(isAvailable = true)
        val fakeAlarmRepo = FakeCookingAlarmRepository(
            onAlarmFired = { fakeHapticRepo.performHaptic(HapticEffect.TIMER_DONE) }
        )

        val vm = CookingModeViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to 42)),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRecipeRepo),
            startCookingTimerUseCase = StartCookingTimerUseCase(PerformHapticUseCase(fakeHapticRepo)),
            isHapticAvailableUseCase = IsHapticAvailableUseCase(fakeHapticRepo),
            performHapticUseCase = PerformHapticUseCase(fakeHapticRepo),
            cookingAlarmRepository = fakeAlarmRepo
        )
        runCurrent()

        assertEquals(8130L, vm.uiState.value.initialDurationSeconds)
        assertEquals(8130L, vm.uiState.value.remainingSeconds)
        assertEquals(2, vm.uiState.value.steps.size)

        vm.nextStep()
        assertEquals(1, vm.uiState.value.currentStepIndex)

        fakeHapticRepo.clear()
        vm.startTimer()
        runCurrent()

        assertEquals(1, fakeAlarmRepo.scheduledCalls.size)
        val scheduled = fakeAlarmRepo.scheduledCalls.single()
        assertEquals("Caldo Tlalpeño", scheduled.recipeName)
        assertTrue(scheduled.stepLabel.contains("Paso 2"))
        assertEquals(8130L, scheduled.durationSeconds)

        advanceTimeBy(8130_000L)
        runCurrent()

        assertTrue(vm.uiState.value.isFinished)
        assertEquals(0L, vm.uiState.value.remainingSeconds)
        assertEquals(1, fakeAlarmRepo.firedCalls.size)
        assertEquals(1, fakeHapticRepo.performedEffects.count { it == HapticEffect.TIMER_DONE })

        // Simula recepción tardía del mismo alarmToken desde AlarmManager: no debe duplicar alarma
        val duplicateResult = fakeAlarmRepo.triggerAlarmIfNotFired(
            recipeId = 42,
            recipeName = scheduled.recipeName,
            stepLabel = scheduled.stepLabel,
            alarmToken = scheduled.alarmToken
        )
        assertFalse(duplicateResult)
        assertEquals(1, fakeAlarmRepo.firedCalls.size)
        assertEquals(1, fakeHapticRepo.performedEffects.count { it == HapticEffect.TIMER_DONE })
    }

    @Test
    fun cancellingOrPausingTimer_cancelsAlarmAndPreventsTrigger() = runTest {
        val fakeRecipeRepo = FakeRecipeRepository().apply {
            recipesToReturn = listOf(
                Recipe(
                    id = 7,
                    nombre = "Huevo tibio",
                    ingredientes = "Huevo, Agua",
                    instrucciones = "Hervir 30 segundos",
                    tiempoPreparacion = 1,
                    duracionSegundos = 30L
                )
            )
        }
        val fakeHapticRepo = FakeHapticRepository(isAvailable = true)
        val fakeAlarmRepo = FakeCookingAlarmRepository(
            onAlarmFired = { fakeHapticRepo.performHaptic(HapticEffect.TIMER_DONE) }
        )

        val vm = CookingModeViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to 7)),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRecipeRepo),
            startCookingTimerUseCase = StartCookingTimerUseCase(PerformHapticUseCase(fakeHapticRepo)),
            isHapticAvailableUseCase = IsHapticAvailableUseCase(fakeHapticRepo),
            performHapticUseCase = PerformHapticUseCase(fakeHapticRepo),
            cookingAlarmRepository = fakeAlarmRepo
        )
        runCurrent()

        assertEquals(30L, vm.uiState.value.remainingSeconds)
        vm.startTimer()
        runCurrent()
        val token = fakeAlarmRepo.scheduledCalls.single().alarmToken

        advanceTimeBy(10_000L)
        runCurrent()
        assertEquals(20L, vm.uiState.value.remainingSeconds)

        // Cancelar con resetTimer
        vm.resetTimer()
        runCurrent()

        assertFalse(vm.uiState.value.isRunning)
        assertEquals(30L, vm.uiState.value.remainingSeconds)
        assertTrue(fakeAlarmRepo.cancelledRecipeIds.contains(7))
        assertNull(fakeAlarmRepo.getActiveTimer(7))

        advanceTimeBy(30_000L)
        runCurrent()

        assertEquals(0, fakeAlarmRepo.firedCalls.size)
        assertFalse(fakeAlarmRepo.triggerAlarmIfNotFired(7, "Huevo tibio", "Paso 1", token))
    }

    @Test
    fun stateStore_preventsDuplicateAndCancelledAndReplacedAlarms() {
        val store = CookingTimerStateStore(InMemoryTimerKeyValueStore())

        val firstTimer = ActiveCookingTimer(
            recipeId = 10,
            recipeName = "Pasta",
            stepLabel = "Paso 1",
            alarmToken = 1001L,
            totalDurationSeconds = 60L,
            triggerAtEpochMillis = 999_999L
        )
        store.saveActiveTimer(firstTimer)

        // Reemplazado por un nuevo temporizador
        val secondTimer = firstTimer.copy(alarmToken = 1002L)
        store.saveActiveTimer(secondTimer)

        // El token antiguo ya no debe disparar
        assertFalse(store.tryConsumeAlarmToken(10, 1001L))
        // El token vigente dispara exactamente una vez
        assertTrue(store.tryConsumeAlarmToken(10, 1002L))
        // Un segundo intento del mismo token se bloquea
        assertFalse(store.tryConsumeAlarmToken(10, 1002L))

        // Cancelar bloquea el token incluso antes de disparar
        val thirdTimer = firstTimer.copy(alarmToken = 1003L)
        store.saveActiveTimer(thirdTimer)
        store.cancelActiveTimer(10)
        assertNull(store.getActiveTimer(10))
        assertFalse(store.tryConsumeAlarmToken(10, 1003L))
    }
}
