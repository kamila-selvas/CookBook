package com.example.cookbook.domain.usecase

import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.UserPermissions
import com.example.cookbook.domain.model.UserRole
import com.example.cookbook.domain.repository.AuthRepository
import javax.inject.Inject

class GetUserPermissionsUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    operator fun invoke(): UserPermissions {
        val session = authRepository.getSession()
        return UserPermissions.forSession(
            role = session?.role,
            currentUserId = session?.userId,
            isAuthenticated = session != null
        )
    }

    operator fun invoke(recipe: Recipe?): UserPermissions {
        val session = authRepository.getSession()
        return UserPermissions.forRecipe(
            role = session?.role,
            currentUserId = session?.userId,
            recipe = recipe,
            isAuthenticated = session != null
        )
    }

    fun forRecipe(
        role: UserRole?,
        currentUserId: Int?,
        recipe: Recipe?
    ): UserPermissions {
        return UserPermissions.forRecipe(
            role = role,
            currentUserId = currentUserId,
            recipe = recipe,
            isAuthenticated = role != null
        )
    }

    fun getCurrentRole(): UserRole {
        return authRepository.getSession()?.role ?: UserRole.USER
    }

    fun getCurrentUserId(): Int? {
        return authRepository.getSession()?.userId
    }

    fun canCreateRecipe(): Boolean = invoke().canCreateRecipe

    fun canEditRecipe(recipe: Recipe?): Boolean = invoke(recipe).canEditRecipe

    fun canDeleteRecipe(recipe: Recipe?): Boolean = invoke(recipe).canDeleteRecipe

    fun unauthorizedModifyMessage(recipe: Recipe?, action: String): String {
        val session = authRepository.getSession()
        return when {
            session == null ->
                "Debes iniciar sesión para $action recetas."
            recipe == null ->
                "No se pudo verificar la propiedad de la receta para $action."
            recipe.usuarioId == null ->
                "Esta receta histórica no tiene propietario asignado. Solo un administrador puede ${action}la."
            else ->
                "No tienes permisos para $action esta receta porque pertenece a otro usuario."
        }
    }
}
