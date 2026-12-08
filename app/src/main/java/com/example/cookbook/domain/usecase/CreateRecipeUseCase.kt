package com.example.cookbook.domain.usecase

import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.repository.RecipeRepository
import javax.inject.Inject

class CreateRecipeUseCase @Inject constructor(
    private val recipeRepository: RecipeRepository,
    private val getUserPermissionsUseCase: GetUserPermissionsUseCase? = null
) {
    suspend operator fun invoke(recipe: Recipe): Result<Recipe> {
        val permissions = getUserPermissionsUseCase?.invoke()
        if (permissions != null && !permissions.canCreateRecipe) {
            return Result.failure(
                SecurityException("No tienes permisos para crear recetas. Inicia sesión nuevamente.")
            )
        }
        return recipeRepository.createRecipe(recipe)
    }
}
