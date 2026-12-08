package com.example.cookbook.domain.usecase

import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.repository.RecipeRepository
import javax.inject.Inject

/**
 * Marca o desmarca una receta como favorita usando la operación dedicada de favoritos
 * (PATCH /api/recetas/{id}/favorito) sin modificar ni reenviar el contenido completo de la receta por PUT.
 */
class MarkFavoriteRecipeUseCase @Inject constructor(
    private val recipeRepository: RecipeRepository,
    private val getUserPermissionsUseCase: GetUserPermissionsUseCase? = null
) {
    suspend operator fun invoke(recipe: Recipe, isFavorite: Boolean = true): Result<Recipe> {
        return invoke(recipe.id, isFavorite)
    }

    suspend operator fun invoke(id: Int, recipe: Recipe, isFavorite: Boolean = true): Result<Recipe> {
        return invoke(id, isFavorite)
    }

    suspend operator fun invoke(id: Int, isFavorite: Boolean): Result<Recipe> {
        val permissions = getUserPermissionsUseCase?.invoke()
        if (permissions != null && !permissions.canToggleFavorite) {
            return Result.failure(
                SecurityException("Debes iniciar sesión para marcar recetas como favoritas.")
            )
        }
        return recipeRepository.markFavorite(id, isFavorite)
    }
}
