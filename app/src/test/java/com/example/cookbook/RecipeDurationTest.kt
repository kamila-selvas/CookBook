package com.example.cookbook

import androidx.lifecycle.SavedStateHandle
import com.example.cookbook.data.dto.RecipeDto
import com.example.cookbook.data.local.RecipeEntity
import com.example.cookbook.data.mapper.toRequestDto
import com.example.cookbook.data.repository.RecipeRepositoryImpl
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.RecipeDurationParts
import com.example.cookbook.domain.model.RecipeDurationUtils
import com.example.cookbook.domain.model.RecipeDurationValidation
import com.example.cookbook.domain.usecase.CreateRecipeUseCase
import com.example.cookbook.domain.usecase.GetRecipeByIdUseCase
import com.example.cookbook.domain.usecase.UpdateRecipeUseCase
import com.example.cookbook.ui.recipes.RecipeFormViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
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
class RecipeDurationTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun toTotalSeconds_handlesZeroSecondsMinutesHoursAndCombinations() {
        assertEquals(0L, RecipeDurationUtils.toTotalSeconds(0, 0, 0))
        assertEquals(30L, RecipeDurationUtils.toTotalSeconds(0, 0, 30))
        assertEquals(900L, RecipeDurationUtils.toTotalSeconds(0, 15, 0))
        assertEquals(3600L, RecipeDurationUtils.toTotalSeconds(1, 0, 0))
        assertEquals(4800L, RecipeDurationUtils.toTotalSeconds(1, 20, 0))
        assertEquals(8130L, RecipeDurationUtils.toTotalSeconds(2, 15, 30))
    }

    @Test
    fun toTotalSeconds_usesLongAndPreventsIntOverflow() {
        val hugeHours = 700_000L // 700_000 * 3600 > Int.MAX_VALUE
        val total = RecipeDurationUtils.toTotalSeconds(hugeHours, 30L, 45L)
        assertEquals(2_520_001_845L, total)
        assertTrue(total > Int.MAX_VALUE.toLong())
    }

    @Test
    fun fromTotalSeconds_decomposesCorrectly() {
        assertEquals(RecipeDurationParts(0, 0, 0), RecipeDurationUtils.fromTotalSeconds(0L))
        assertEquals(RecipeDurationParts(0, 0, 30), RecipeDurationUtils.fromTotalSeconds(30L))
        assertEquals(RecipeDurationParts(0, 15, 0), RecipeDurationUtils.fromTotalSeconds(900L))
        assertEquals(RecipeDurationParts(1, 20, 0), RecipeDurationUtils.fromTotalSeconds(4800L))
        assertEquals(RecipeDurationParts(2, 15, 30), RecipeDurationUtils.fromTotalSeconds(8130L))
    }

    @Test
    fun formatReadable_and_formatTimerDisplay_formatAllCasesClearly() {
        assertEquals("0 s", RecipeDurationUtils.formatReadable(0L))
        assertEquals("30 s", RecipeDurationUtils.formatReadable(30L))
        assertEquals("15 min", RecipeDurationUtils.formatReadable(900L))
        assertEquals("1 h 20 min", RecipeDurationUtils.formatReadable(4800L))
        assertEquals("2 h 15 min 30 s", RecipeDurationUtils.formatReadable(8130L))
        assertEquals("1 h", RecipeDurationUtils.formatReadable(3600L))

        assertEquals("00:00", RecipeDurationUtils.formatTimerDisplay(0L))
        assertEquals("00:30", RecipeDurationUtils.formatTimerDisplay(30L))
        assertEquals("15:00", RecipeDurationUtils.formatTimerDisplay(900L))
        assertEquals("01:20:00", RecipeDurationUtils.formatTimerDisplay(4800L))
        assertEquals("02:15:30", RecipeDurationUtils.formatTimerDisplay(8130L))
    }

    @Test
    fun validateAndComputeTotalSeconds_rejectsNegativeAndOutOfRangeValues() {
        assertEquals(
            RecipeDurationValidation.Valid(null),
            RecipeDurationUtils.validateAndComputeTotalSeconds("", "", "")
        )
        assertEquals(
            RecipeDurationValidation.Valid(0L),
            RecipeDurationUtils.validateAndComputeTotalSeconds("0", "0", "0")
        )
        assertEquals(
            RecipeDurationValidation.Valid(8130L),
            RecipeDurationUtils.validateAndComputeTotalSeconds("2", "15", "30")
        )

        assertTrue(RecipeDurationUtils.validateAndComputeTotalSeconds("-1", "0", "0") is RecipeDurationValidation.Invalid)
        assertTrue(RecipeDurationUtils.validateAndComputeTotalSeconds("0", "-5", "0") is RecipeDurationValidation.Invalid)
        assertTrue(RecipeDurationUtils.validateAndComputeTotalSeconds("0", "0", "-1") is RecipeDurationValidation.Invalid)
        assertTrue(RecipeDurationUtils.validateAndComputeTotalSeconds("100", "0", "0") is RecipeDurationValidation.Invalid)
        assertTrue(RecipeDurationUtils.validateAndComputeTotalSeconds("0", "60", "0") is RecipeDurationValidation.Invalid)
        assertTrue(RecipeDurationUtils.validateAndComputeTotalSeconds("0", "0", "60") is RecipeDurationValidation.Invalid)
        assertTrue(RecipeDurationUtils.validateAndComputeTotalSeconds("abc", "0", "0") is RecipeDurationValidation.Invalid)
    }

    @Test
    fun backendCompatibility_toBackendMinutesAndRepositoryPreserveLocalSeconds() = runBlocking {
        assertNull(RecipeDurationUtils.toBackendMinutes(null))
        assertEquals(0, RecipeDurationUtils.toBackendMinutes(0L))
        assertEquals(1, RecipeDurationUtils.toBackendMinutes(30L))
        assertEquals(15, RecipeDurationUtils.toBackendMinutes(900L))
        assertEquals(135, RecipeDurationUtils.toBackendMinutes(8130L))

        val recipe = Recipe(
            id = 0,
            nombre = "Caldo lento",
            ingredientes = "Agua, Verduras",
            instrucciones = "1. Hervir",
            duracionSegundos = 8130L
        )
        val requestDto = recipe.toRequestDto()
        assertEquals(135, requestDto.tiempoPreparacion)

        val fakeDao = FakeRecipeDao()
        val fakeApi = FakeRecipeApiService()
        val repo = RecipeRepositoryImpl(fakeApi, fakeDao)

        val created = repo.createRecipe(recipe).getOrThrow()
        assertEquals(8130L, created.duracionSegundos)
        assertEquals(135, created.tiempoPreparacion)

        // Al refrescar desde el backend (que solo devuelve tiempo_preparacion=135), conserva los segundos exactos
        repo.refresh()
        val refreshed = repo.getRecipeById(created.id).getOrThrow()
        assertEquals(8130L, refreshed.duracionSegundos)

        // Si en el backend otro cliente cambia tiempo_preparacion, se actualiza correctamente
        fakeApi.remoteRecipes[0] = RecipeDto(
            id = created.id,
            nombre = created.nombre,
            ingredientes = created.ingredientes,
            instrucciones = created.instrucciones,
            tiempoPreparacion = 45
        )
        repo.refresh()
        val remoteChanged = repo.getRecipeById(created.id).getOrThrow()
        assertEquals(45, remoteChanged.tiempoPreparacion)
        assertEquals(45 * 60L, remoteChanged.effectiveDurationSeconds())
    }

    @Test
    fun legacyRecipeWithoutDuracionSegundos_fallsBackToTiempoPreparacionInMinutes() {
        val legacy = Recipe(
            id = 5,
            nombre = "Pozole",
            ingredientes = "Maíz",
            instrucciones = "Cocer",
            tiempoPreparacion = 90,
            duracionSegundos = null
        )
        assertEquals(5400L, legacy.effectiveDurationSeconds())
        assertEquals("1 h 30 min", RecipeDurationUtils.formatReadable(legacy.effectiveDurationSeconds()!!))
    }

    @Test
    fun recipeFormViewModel_savesAndLoadsHoursMinutesSecondsAndRejectsInvalidMinutes() = runTest {
        val fakeRepo = FakeRecipeRepository()
        val createVm = RecipeFormViewModel(
            savedStateHandle = SavedStateHandle(),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRepo),
            createRecipeUseCase = CreateRecipeUseCase(fakeRepo),
            updateRecipeUseCase = UpdateRecipeUseCase(fakeRepo)
        )
        runCurrent()

        createVm.onNombreChange("Té rápido")
        createVm.onIngredientesChange("Agua, Té")
        createVm.onInstruccionesChange("Infusionar")
        createVm.onHorasChange("2")
        createVm.onMinutosChange("75") // inválido (> 59)
        createVm.onSegundosChange("30")
        createVm.saveRecipe()
        runCurrent()

        assertFalse(createVm.uiState.value.isSuccess)
        assertTrue(createVm.uiState.value.errorMessage?.contains("59") == true)

        createVm.onMinutosChange("15")
        createVm.saveRecipe()
        runCurrent()

        assertTrue(createVm.uiState.value.isSuccess)
        val saved = fakeRepo.recipesToReturn.first().copy(id = 99)
        fakeRepo.recipesToReturn = listOf(saved)
        assertEquals(8130L, saved.duracionSegundos)
        assertEquals(135, saved.tiempoPreparacion)

        // Editar receta cargada descompone 8130L en 2 h, 15 min, 30 s
        val editVm = RecipeFormViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to saved.id)),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRepo),
            createRecipeUseCase = CreateRecipeUseCase(fakeRepo),
            updateRecipeUseCase = UpdateRecipeUseCase(fakeRepo)
        )
        runCurrent()

        assertEquals("2", editVm.uiState.value.horas)
        assertEquals("15", editVm.uiState.value.minutos)
        assertEquals("30", editVm.uiState.value.segundos)
    }
}
