package com.example.cookbook.ui.recipes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cookbook.data.api.ApiException
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.RecipeDurationUtils
import com.example.cookbook.domain.model.RecipeDurationValidation
import com.example.cookbook.domain.usecase.CreateRecipeUseCase
import com.example.cookbook.domain.usecase.GetRecipeByIdUseCase
import com.example.cookbook.domain.usecase.GetUserPermissionsUseCase
import com.example.cookbook.domain.usecase.UpdateRecipeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RecipeFormUiState(
    val id: Int? = null,
    val nombre: String = "",
    val descripcion: String = "",
    val ingredientes: String = "",
    val instrucciones: String = "",
    val categoria: String = "",
    val imagenUrl: String = "",
    val horas: String = "",
    val minutos: String = "",
    val segundos: String = "",
    val porciones: String = "",
    val esFavorita: Boolean = false,
    val loadedRecipeUsuarioId: Int? = null,
    val isLoadingRecipe: Boolean = false,
    val isSaving: Boolean = false,
    val isSuccess: Boolean = false,
    val isAuthorized: Boolean = true,
    val unauthorizedMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class RecipeFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getRecipeByIdUseCase: GetRecipeByIdUseCase,
    private val createRecipeUseCase: CreateRecipeUseCase,
    private val updateRecipeUseCase: UpdateRecipeUseCase,
    private val getUserPermissionsUseCase: GetUserPermissionsUseCase? = null
) : ViewModel() {

    private val recipeId: Int? = savedStateHandle.get<Int>("recipeId")?.takeIf { it > 0 }

    private val _uiState = MutableStateFlow(RecipeFormUiState(id = recipeId))
    val uiState: StateFlow<RecipeFormUiState> = _uiState.asStateFlow()

    init {
        if (recipeId != null && recipeId > 0) {
            loadExistingRecipe(recipeId)
        } else {
            val canCreate = getUserPermissionsUseCase?.canCreateRecipe() ?: true
            if (!canCreate) {
                _uiState.update {
                    it.copy(
                        isAuthorized = false,
                        unauthorizedMessage = "No tienes permisos para crear recetas. Inicia sesión nuevamente."
                    )
                }
            }
        }
    }

    private fun loadExistingRecipe(id: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRecipe = true, errorMessage = null) }
            val result = getRecipeByIdUseCase(id)
            result.fold(
                onSuccess = { recipe ->
                    val canEdit = getUserPermissionsUseCase?.canEditRecipe(recipe) ?: true
                    if (!canEdit) {
                        val deniedMessage = getUserPermissionsUseCase?.unauthorizedModifyMessage(recipe, "editar")
                            ?: "No tienes permisos para editar esta receta."
                        _uiState.update { current ->
                            current.copy(
                                isLoadingRecipe = false,
                                loadedRecipeUsuarioId = recipe.usuarioId,
                                isAuthorized = false,
                                unauthorizedMessage = deniedMessage,
                                errorMessage = null
                            )
                        }
                        return@fold
                    }
                    val totalSeconds = recipe.effectiveDurationSeconds()
                    val parts = totalSeconds?.let { RecipeDurationUtils.fromTotalSeconds(it) }
                    _uiState.update { current ->
                        current.copy(
                            isLoadingRecipe = false,
                            nombre = recipe.nombre,
                            descripcion = recipe.descripcion ?: "",
                            ingredientes = recipe.ingredientes,
                            instrucciones = recipe.instrucciones,
                            categoria = recipe.categoria ?: "",
                            imagenUrl = recipe.imagenUrl ?: "",
                            horas = parts?.hours?.toString() ?: "",
                            minutos = parts?.minutes?.toString() ?: "",
                            segundos = parts?.seconds?.toString() ?: "",
                            porciones = recipe.porciones?.toString() ?: "",
                            esFavorita = recipe.esFavorita,
                            loadedRecipeUsuarioId = recipe.usuarioId,
                            isAuthorized = true,
                            unauthorizedMessage = null,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    val isForbidden = error is ApiException && error.statusCode == 403
                    _uiState.update {
                        it.copy(
                            isLoadingRecipe = false,
                            isAuthorized = if (isForbidden) false else it.isAuthorized,
                            unauthorizedMessage = if (isForbidden) error.message else it.unauthorizedMessage,
                            errorMessage = if (isForbidden) null else (error.message ?: "No se pudo cargar la receta para editar.")
                        )
                    }
                }
            )
        }
    }

    fun onNombreChange(value: String) {
        _uiState.update { it.copy(nombre = value, errorMessage = null) }
    }

    fun onDescripcionChange(value: String) {
        _uiState.update { it.copy(descripcion = value, errorMessage = null) }
    }

    fun onIngredientesChange(value: String) {
        _uiState.update { it.copy(ingredientes = value, errorMessage = null) }
    }

    fun onInstruccionesChange(value: String) {
        _uiState.update { it.copy(instrucciones = value, errorMessage = null) }
    }

    fun onCategoriaChange(value: String) {
        _uiState.update { it.copy(categoria = value, errorMessage = null) }
    }

    fun onImagenUrlChange(value: String) {
        _uiState.update { it.copy(imagenUrl = value, errorMessage = null) }
    }

    fun onHorasChange(value: String) {
        if (value.length <= 3 && (value.isEmpty() || value.all { it.isDigit() })) {
            _uiState.update { it.copy(horas = value, errorMessage = null) }
        }
    }

    fun onMinutosChange(value: String) {
        if (value.length <= 3 && (value.isEmpty() || value.all { it.isDigit() })) {
            _uiState.update { it.copy(minutos = value, errorMessage = null) }
        }
    }

    fun onSegundosChange(value: String) {
        if (value.length <= 3 && (value.isEmpty() || value.all { it.isDigit() })) {
            _uiState.update { it.copy(segundos = value, errorMessage = null) }
        }
    }

    fun onPorcionesChange(value: String) {
        if (value.isEmpty() || value.all { it.isDigit() }) {
            _uiState.update { it.copy(porciones = value, errorMessage = null) }
        }
    }

    fun onFavoritaChange(value: Boolean) {
        _uiState.update { it.copy(esFavorita = value) }
    }

    fun saveRecipe() {
        val state = _uiState.value
        if (!state.isAuthorized) {
            _uiState.update {
                it.copy(errorMessage = state.unauthorizedMessage ?: "No tienes permisos para realizar esta acción.")
            }
            return
        }
        if (recipeId != null && recipeId > 0) {
            if (state.isLoadingRecipe) {
                _uiState.update { it.copy(errorMessage = "Espera a que la receta termine de cargar.") }
                return
            }
            if (getUserPermissionsUseCase != null) {
                val targetSnapshot = Recipe(
                    id = recipeId,
                    nombre = state.nombre,
                    ingredientes = state.ingredientes,
                    instrucciones = state.instrucciones,
                    usuarioId = state.loadedRecipeUsuarioId
                )
                if (!getUserPermissionsUseCase.canEditRecipe(targetSnapshot)) {
                    val deniedMessage = getUserPermissionsUseCase.unauthorizedModifyMessage(targetSnapshot, "editar")
                    _uiState.update {
                        it.copy(
                            isAuthorized = false,
                            unauthorizedMessage = deniedMessage,
                            errorMessage = deniedMessage
                        )
                    }
                    return
                }
            }
        } else if (getUserPermissionsUseCase != null && !getUserPermissionsUseCase.canCreateRecipe()) {
            val deniedMessage = "No tienes permisos para crear recetas. Inicia sesión nuevamente."
            _uiState.update {
                it.copy(
                    isAuthorized = false,
                    unauthorizedMessage = deniedMessage,
                    errorMessage = deniedMessage
                )
            }
            return
        }

        val nombre = state.nombre.trim()
        val ingredientes = state.ingredientes.trim()
        val instrucciones = state.instrucciones.trim()

        if (nombre.isBlank()) {
            _uiState.update { it.copy(errorMessage = "El nombre de la receta es obligatorio.") }
            return
        }
        if (ingredientes.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Debes ingresar al menos un ingrediente.") }
            return
        }
        if (instrucciones.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Debes ingresar las instrucciones de preparación.") }
            return
        }

        val durationValidation = RecipeDurationUtils.validateAndComputeTotalSeconds(
            hoursText = state.horas,
            minutesText = state.minutos,
            secondsText = state.segundos
        )
        val totalSeconds = when (durationValidation) {
            is RecipeDurationValidation.Invalid -> {
                _uiState.update { it.copy(errorMessage = durationValidation.message) }
                return
            }
            is RecipeDurationValidation.Valid -> durationValidation.totalSeconds
        }

        val tiempoMinutosBackend = RecipeDurationUtils.toBackendMinutes(totalSeconds)
        val porciones = state.porciones.toIntOrNull()

        val recipeToSave = Recipe(
            id = recipeId ?: 0,
            nombre = nombre,
            descripcion = state.descripcion.trim().ifBlank { null },
            ingredientes = ingredientes,
            instrucciones = instrucciones,
            categoria = state.categoria.trim().ifBlank { null },
            imagenUrl = state.imagenUrl.trim().ifBlank { null },
            tiempoPreparacion = tiempoMinutosBackend,
            duracionSegundos = totalSeconds,
            porciones = porciones,
            esFavorita = state.esFavorita,
            usuarioId = if (recipeId != null && recipeId > 0) state.loadedRecipeUsuarioId else getUserPermissionsUseCase?.getCurrentUserId()
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = if (recipeId != null && recipeId > 0) {
                updateRecipeUseCase(recipeId, recipeToSave)
            } else {
                createRecipeUseCase(recipeToSave)
            }

            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, isSuccess = true) }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.message ?: "No se pudo guardar la receta."
                        )
                    }
                }
            )
        }
    }
}
