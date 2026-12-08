package com.example.cookbook.domain.usecase

import com.example.cookbook.domain.model.UserRole
import com.example.cookbook.domain.repository.RecipeRepository
import kotlinx.coroutines.flow.firstOrNull
import javax.inject.Inject

class DeleteRecipeUseCase @Inject constructor(
    private val recipeRepository: RecipeRepository,
    private val getUserPermissionsUseCase: GetUserPermissionsUseCase? = null
) {
    suspend operator fun invoke(id: Int): Result<Unit> {
        if (getUserPermissionsUseCase != null) {
            val sessionPermissions = getUserPermissionsUseCase.invoke()
            if (!sessionPermissions.canViewRecipes) {
                return Result.failure(
                    SecurityException("Debes iniciar sesión para eliminar recetas.")
                )
            }
            if (sessionPermissions.role != UserRole.ADMIN) {
                val existingRecipe = recipeRepository.observeRecipeById(id).firstOrNull()
                    ?: recipeRepository.getRecipeById(id).getOrNull()
                val recipePermissions = getUserPermissionsUseCase.invoke(existingRecipe)
                if (!recipePermissions.canDeleteRecipe) {
                    return Result.failure(
                        SecurityException(
                            getUserPermissionsUseCase.unauthorizedModifyMessage(existingRecipe, "eliminar")
                        )
                    )
                }
            }
        }
        return recipeRepository.deleteRecipe(id)
    }
}
