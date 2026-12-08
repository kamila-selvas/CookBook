package com.example.cookbook.ui.recipes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cookbook.data.api.ApiException
import com.example.cookbook.domain.model.HapticEffect
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.UserPermissions
import com.example.cookbook.domain.usecase.DeleteRecipeUseCase
import com.example.cookbook.domain.usecase.GetRecipeByIdUseCase
import com.example.cookbook.domain.usecase.GetUserPermissionsUseCase
import com.example.cookbook.domain.usecase.MarkFavoriteRecipeUseCase
import com.example.cookbook.domain.usecase.ObserveRecipeByIdUseCase
import com.example.cookbook.domain.usecase.PerformHapticUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RecipeDetailUiState(
    val isLoading: Boolean = true,
    val recipe: Recipe? = null,
    val errorMessage: String? = null,
    val isOfflineWarning: Boolean = false,
    val isDeleting: Boolean = false,
    val isDeleted: Boolean = false,
    val deleteErrorMessage: String? = null,
    val favoriteErrorMessage: String? = null,
    val authorizationNotice: String? = null,
    val permissions: UserPermissions = UserPermissions.fromRole(null)
)

@HiltViewModel
class RecipeDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val observeRecipeByIdUseCase: ObserveRecipeByIdUseCase,
    private val getRecipeByIdUseCase: GetRecipeByIdUseCase,
    private val deleteRecipeUseCase: DeleteRecipeUseCase,
    private val markFavoriteRecipeUseCase: MarkFavoriteRecipeUseCase,
    private val performHapticUseCase: PerformHapticUseCase,
    private val getUserPermissionsUseCase: GetUserPermissionsUseCase? = null
) : ViewModel() {

    private val recipeId: Int = savedStateHandle.get<Int>("recipeId") ?: 0

    private val _uiState = MutableStateFlow(
        RecipeDetailUiState(permissions = getUserPermissionsUseCase?.invoke() ?: UserPermissions.fromRole(null))
    )
    val uiState: StateFlow<RecipeDetailUiState> = _uiState.asStateFlow()

    init {
        observeCachedRecipe()
        loadRecipe()
    }

    private fun observeCachedRecipe() {
        viewModelScope.launch {
            observeRecipeByIdUseCase(recipeId).collect { cached ->
                if (cached != null) {
                    val updatedPermissions = computePermissions(cached)
                    _uiState.update { current ->
                        current.copy(
                            recipe = cached,
                            isLoading = false,
                            permissions = updatedPermissions,
                            authorizationNotice = buildAuthorizationNotice(cached, updatedPermissions)
                        )
                    }
                }
            }
        }
    }

    fun loadRecipe() {
        viewModelScope.launch {
            val hasLocal = _uiState.value.recipe != null
            if (!hasLocal) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null, isOfflineWarning = false) }
            }

            val result = getRecipeByIdUseCase(recipeId)
            result.fold(
                onSuccess = { recipe ->
                    val updatedPermissions = computePermissions(recipe)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            recipe = recipe,
                            errorMessage = null,
                            isOfflineWarning = false,
                            permissions = updatedPermissions,
                            authorizationNotice = buildAuthorizationNotice(recipe, updatedPermissions)
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { current ->
                        if (current.recipe != null) {
                            val updatedPermissions = computePermissions(current.recipe)
                            val isNetworkFailure = error !is ApiException || error.isNetworkError
                            current.copy(
                                isLoading = false,
                                isOfflineWarning = isNetworkFailure,
                                deleteErrorMessage = if (!isNetworkFailure) error.message else current.deleteErrorMessage,
                                permissions = updatedPermissions,
                                authorizationNotice = buildAuthorizationNotice(current.recipe, updatedPermissions)
                            )
                        } else {
                            current.copy(
                                isLoading = false,
                                errorMessage = error.message ?: "No se pudo cargar la receta."
                            )
                        }
                    }
                }
            )
        }
    }

    fun toggleFavorite() {
        val current = _uiState.value.recipe ?: return
        if (getUserPermissionsUseCase != null) {
            val permissions = getUserPermissionsUseCase.invoke(current)
            if (!permissions.canToggleFavorite) {
                _uiState.update {
                    it.copy(favoriteErrorMessage = "Debes iniciar sesión para marcar recetas como favoritas.")
                }
                return
            }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(favoriteErrorMessage = null) }
            val newStatus = !current.esFavorita
            val result = markFavoriteRecipeUseCase(current, newStatus)
            result.fold(
                onSuccess = { updatedRecipe ->
                    val updatedPermissions = computePermissions(updatedRecipe)
                    _uiState.update {
                        it.copy(
                            recipe = updatedRecipe,
                            favoriteErrorMessage = null,
                            permissions = updatedPermissions,
                            authorizationNotice = buildAuthorizationNotice(updatedRecipe, updatedPermissions)
                        )
                    }
                    performHapticUseCase(HapticEffect.LIGHT_CLICK)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            favoriteErrorMessage = error.message
                                ?: "No se pudo actualizar el estado de favorito."
                        )
                    }
                }
            )
        }
    }

    fun clearFavoriteError() {
        _uiState.update { it.copy(favoriteErrorMessage = null) }
    }

    fun onUnauthorizedEditAttempt() {
        val current = _uiState.value.recipe
        val message = getUserPermissionsUseCase?.unauthorizedModifyMessage(current, "editar")
            ?: "No tienes permisos para editar esta receta."
        _uiState.update { it.copy(deleteErrorMessage = message) }
    }

    fun deleteRecipe() {
        val currentRecipe = _uiState.value.recipe
        if (getUserPermissionsUseCase != null) {
            val currentPermissions = getUserPermissionsUseCase.invoke(currentRecipe)
            if (!currentPermissions.canDeleteRecipe) {
                _uiState.update {
                    it.copy(
                        isDeleting = false,
                        permissions = currentPermissions,
                        deleteErrorMessage = getUserPermissionsUseCase.unauthorizedModifyMessage(
                            currentRecipe,
                            "eliminar"
                        )
                    )
                }
                return
            }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isDeleting = true, deleteErrorMessage = null) }
            val result = deleteRecipeUseCase(recipeId)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isDeleting = false, isDeleted = true) }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isDeleting = false,
                            deleteErrorMessage = error.message ?: "No se pudo eliminar la receta."
                        )
                    }
                }
            )
        }
    }

    private fun computePermissions(recipe: Recipe?): UserPermissions {
        return getUserPermissionsUseCase?.invoke(recipe) ?: _uiState.value.permissions
    }

    private fun buildAuthorizationNotice(recipe: Recipe, permissions: UserPermissions): String? {
        if (getUserPermissionsUseCase == null) return null
        if (permissions.canEditRecipe || permissions.canDeleteRecipe) return null
        return if (recipe.usuarioId == null) {
            "Receta histórica sin propietario: solo un administrador puede editarla o eliminarla."
        } else {
            "Solo el autor de esta receta o un administrador puede editarla o eliminarla."
        }
    }
}
