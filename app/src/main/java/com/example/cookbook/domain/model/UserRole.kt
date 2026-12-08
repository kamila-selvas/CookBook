package com.example.cookbook.domain.model

enum class UserRole(val value: String) {
    ADMIN("ADMIN"),
    USER("USER");

    companion object {
        fun fromString(roleStr: String?): UserRole {
            if (roleStr.isNullOrBlank()) return USER
            return entries.firstOrNull { it.name.equals(roleStr.trim(), ignoreCase = true) } ?: USER
        }
    }
}

data class UserPermissions(
    val role: UserRole = UserRole.USER,
    val currentUserId: Int? = null,
    val canViewRecipes: Boolean = true,
    val canCreateRecipe: Boolean = false,
    val canEditRecipe: Boolean = false,
    val canDeleteRecipe: Boolean = false,
    val canToggleFavorite: Boolean = false,
    val canAccessAdminFeatures: Boolean = false
) {
    companion object {
        fun forSession(
            role: UserRole?,
            currentUserId: Int? = null,
            isAuthenticated: Boolean = role != null
        ): UserPermissions {
            if (!isAuthenticated || role == null) {
                return UserPermissions(
                    role = UserRole.USER,
                    currentUserId = null,
                    canViewRecipes = false,
                    canCreateRecipe = false,
                    canEditRecipe = false,
                    canDeleteRecipe = false,
                    canToggleFavorite = false,
                    canAccessAdminFeatures = false
                )
            }
            return when (role) {
                UserRole.ADMIN -> UserPermissions(
                    role = UserRole.ADMIN,
                    currentUserId = currentUserId,
                    canViewRecipes = true,
                    canCreateRecipe = true,
                    canEditRecipe = true,
                    canDeleteRecipe = true,
                    canToggleFavorite = true,
                    canAccessAdminFeatures = true
                )
                UserRole.USER -> UserPermissions(
                    role = UserRole.USER,
                    currentUserId = currentUserId,
                    canViewRecipes = true,
                    canCreateRecipe = true,
                    canEditRecipe = false,
                    canDeleteRecipe = false,
                    canToggleFavorite = true,
                    canAccessAdminFeatures = false
                )
            }
        }

        fun forRecipe(
            role: UserRole?,
            currentUserId: Int?,
            recipe: Recipe?,
            isAuthenticated: Boolean = role != null
        ): UserPermissions {
            if (!isAuthenticated || role == null) {
                return forSession(role = null, currentUserId = null, isAuthenticated = false)
            }
            val canModifyRecipe = when (role) {
                UserRole.ADMIN -> true
                UserRole.USER -> {
                    val recipeOwnerId = recipe?.usuarioId
                    currentUserId != null &&
                        currentUserId > 0 &&
                        recipeOwnerId != null &&
                        recipeOwnerId == currentUserId
                }
            }
            return UserPermissions(
                role = role,
                currentUserId = currentUserId,
                canViewRecipes = true,
                canCreateRecipe = true,
                canEditRecipe = canModifyRecipe,
                canDeleteRecipe = canModifyRecipe,
                canToggleFavorite = true,
                canAccessAdminFeatures = (role == UserRole.ADMIN)
            )
        }

        fun fromRole(role: UserRole?): UserPermissions {
            return forSession(role = role, currentUserId = null, isAuthenticated = role != null)
        }
    }
}
