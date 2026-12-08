package com.example.cookbook

import androidx.lifecycle.SavedStateHandle
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.UserRole
import com.example.cookbook.domain.model.UserSession
import com.example.cookbook.domain.repository.AuthRepository
import com.example.cookbook.domain.usecase.CreateRecipeUseCase
import com.example.cookbook.domain.usecase.DeleteRecipeUseCase
import com.example.cookbook.domain.usecase.GetRandomRecipeUseCase
import com.example.cookbook.domain.usecase.GetRecipeByIdUseCase
import com.example.cookbook.domain.usecase.GetUserPermissionsUseCase
import com.example.cookbook.domain.usecase.LogoutUseCase
import com.example.cookbook.domain.usecase.MarkFavoriteRecipeUseCase
import com.example.cookbook.domain.usecase.ObserveRecipeByIdUseCase
import com.example.cookbook.domain.usecase.ObserveRecipesUseCase
import com.example.cookbook.domain.usecase.ObserveShakeUseCase
import com.example.cookbook.domain.usecase.PerformHapticUseCase
import com.example.cookbook.domain.usecase.RefreshRecipesUseCase
import com.example.cookbook.domain.usecase.UpdateRecipeUseCase
import com.example.cookbook.ui.recipes.RecipeDetailViewModel
import com.example.cookbook.ui.recipes.RecipeFormViewModel
import com.example.cookbook.ui.recipes.RecipeListViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PermissionsAndAuthorizationTest {

    private class ConfigurableAuthRepository(
        var currentSession: UserSession?
    ) : AuthRepository {
        override suspend fun register(nombre: String, correo: String, password: String): Result<String> =
            Result.success("ok")

        override suspend fun login(correo: String, password: String): Result<UserSession> =
            Result.success(currentSession ?: UserSession(token = "t"))

        override fun logout() {
            currentSession = null
        }

        override fun isLoggedIn(): Boolean = currentSession != null
        override fun getSession(): UserSession? = currentSession
        override fun observeSessionExpired(): Flow<Unit> = emptyFlow()
    }

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRecipeRepo: FakeRecipeRepository
    private lateinit var fakeHapticRepo: FakeHapticRepository
    private lateinit var fakeShakeRepo: FakeShakeRepository

    private val adminSession = UserSession(
        token = "admin_token",
        email = "admin@cookbook.com",
        role = UserRole.ADMIN,
        userId = 3
    )
    private val user7Session = UserSession(
        token = "user7_token",
        email = "user7@cookbook.com",
        role = UserRole.USER,
        userId = 7
    )

    private val recipeOwnedBy7 = Recipe(
        id = 10,
        nombre = "Chilaquiles de Usuario 7",
        ingredientes = "Totopos, Salsa",
        instrucciones = "Servir",
        usuarioId = 7
    )
    private val recipeOwnedBy99 = Recipe(
        id = 20,
        nombre = "Pozole de Usuario 99",
        ingredientes = "Maíz, Carne",
        instrucciones = "Hervir",
        usuarioId = 99
    )
    private val historicalRecipeNoOwner = Recipe(
        id = 30,
        nombre = "Receta Histórica",
        ingredientes = "Frijoles, Sal",
        instrucciones = "Cocer",
        usuarioId = null
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRecipeRepo = FakeRecipeRepository().apply {
            recipesToReturn = listOf(recipeOwnedBy7, recipeOwnedBy99, historicalRecipeNoOwner)
        }
        fakeHapticRepo = FakeHapticRepository()
        fakeShakeRepo = FakeShakeRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun admin_hasFullPermissions_forAnyAndHistoricalRecipes() {
        val useCase = GetUserPermissionsUseCase(ConfigurableAuthRepository(adminSession))

        val sessionPerms = useCase()
        assertTrue(sessionPerms.canViewRecipes)
        assertTrue(sessionPerms.canCreateRecipe)
        assertTrue(sessionPerms.canAccessAdminFeatures)
        assertTrue(sessionPerms.canToggleFavorite)

        listOf(recipeOwnedBy7, recipeOwnedBy99, historicalRecipeNoOwner).forEach { recipe ->
            val perms = useCase(recipe)
            assertTrue(perms.canEditRecipe)
            assertTrue(perms.canDeleteRecipe)
            assertTrue(perms.canToggleFavorite)
        }
    }

    @Test
    fun userOwner_canCreateEditDeleteOwn_andCannotAccessAdmin() {
        val useCase = GetUserPermissionsUseCase(ConfigurableAuthRepository(user7Session))

        val sessionPerms = useCase()
        assertTrue(sessionPerms.canViewRecipes)
        assertTrue(sessionPerms.canCreateRecipe)
        assertTrue(sessionPerms.canToggleFavorite)
        assertFalse(sessionPerms.canAccessAdminFeatures)

        val ownPerms = useCase(recipeOwnedBy7)
        assertTrue(ownPerms.canEditRecipe)
        assertTrue(ownPerms.canDeleteRecipe)
        assertTrue(ownPerms.canToggleFavorite)
        assertFalse(ownPerms.canAccessAdminFeatures)
    }

    @Test
    fun userNonOwner_andHistoricalRecipes_denyEditAndDelete() {
        val useCase = GetUserPermissionsUseCase(ConfigurableAuthRepository(user7Session))

        val otherPerms = useCase(recipeOwnedBy99)
        assertTrue(otherPerms.canCreateRecipe)
        assertTrue(otherPerms.canToggleFavorite)
        assertFalse(otherPerms.canEditRecipe)
        assertFalse(otherPerms.canDeleteRecipe)

        val historicalPerms = useCase(historicalRecipeNoOwner)
        assertTrue(historicalPerms.canToggleFavorite)
        assertFalse(historicalPerms.canEditRecipe)
        assertFalse(historicalPerms.canDeleteRecipe)
    }

    @Test
    fun userWithoutUserId_cannotEditOrDeleteAnyRecipe() {
        val sessionWithoutId = user7Session.copy(userId = null)
        val useCase = GetUserPermissionsUseCase(ConfigurableAuthRepository(sessionWithoutId))

        assertFalse(useCase(recipeOwnedBy7).canEditRecipe)
        assertFalse(useCase(recipeOwnedBy7).canDeleteRecipe)
        assertFalse(useCase(historicalRecipeNoOwner).canEditRecipe)
    }

    @Test
    fun unauthenticatedSession_deniesAllMutationPermissions() {
        val useCase = GetUserPermissionsUseCase(ConfigurableAuthRepository(null))

        val perms = useCase(recipeOwnedBy7)
        assertFalse(perms.canCreateRecipe)
        assertFalse(perms.canEditRecipe)
        assertFalse(perms.canDeleteRecipe)
        assertFalse(perms.canToggleFavorite)
        assertFalse(perms.canAccessAdminFeatures)
    }

    @Test
    fun useCases_enforceOwnershipAndAdminRules() = runTest {
        val authRepo = ConfigurableAuthRepository(user7Session)
        val permUseCase = GetUserPermissionsUseCase(authRepo)
        val createUseCase = CreateRecipeUseCase(fakeRecipeRepo, permUseCase)
        val updateUseCase = UpdateRecipeUseCase(fakeRecipeRepo, permUseCase)
        val deleteUseCase = DeleteRecipeUseCase(fakeRecipeRepo, permUseCase)

        // USER puede crear
        val createResult = createUseCase(
            Recipe(id = 40, nombre = "Nueva", ingredientes = "Agua", instrucciones = "Hervir", usuarioId = 7)
        )
        assertTrue(createResult.isSuccess)

        // USER puede editar su propia receta
        val updateOwnResult = updateUseCase(10, recipeOwnedBy7.copy(nombre = "Chilaquiles Verdes"))
        assertTrue(updateOwnResult.isSuccess)

        // USER NO puede editar ni eliminar receta ajena
        val updateOtherResult = updateUseCase(20, recipeOwnedBy99.copy(nombre = "Hack"))
        assertTrue(updateOtherResult.isFailure)
        assertTrue(updateOtherResult.exceptionOrNull() is SecurityException)
        assertEquals("Pozole de Usuario 99", fakeRecipeRepo.getRecipeById(20).getOrNull()?.nombre)

        val deleteOtherResult = deleteUseCase(20)
        assertTrue(deleteOtherResult.isFailure)
        assertNotNull(fakeRecipeRepo.getRecipeById(20).getOrNull())

        // USER NO puede editar ni eliminar receta histórica sin propietario
        val updateHistoricalResult = updateUseCase(30, historicalRecipeNoOwner.copy(nombre = "Hack"))
        assertTrue(updateHistoricalResult.isFailure)
        val deleteHistoricalResult = deleteUseCase(30)
        assertTrue(deleteHistoricalResult.isFailure)

        // ADMIN SÍ puede editar y eliminar receta ajena e histórica
        authRepo.currentSession = adminSession
        assertTrue(updateUseCase(20, recipeOwnedBy99.copy(nombre = "Pozole Editado Admin")).isSuccess)
        assertTrue(deleteUseCase(30).isSuccess)
        assertTrue(fakeRecipeRepo.getRecipeById(30).isFailure)
    }

    @Test
    fun recipeListViewModel_allowsCreateForBothAdminAndUser() = runTest {
        val authRepo = ConfigurableAuthRepository(user7Session)
        val permUseCase = GetUserPermissionsUseCase(authRepo)
        val listVmUser = RecipeListViewModel(
            observeRecipesUseCase = ObserveRecipesUseCase(fakeRecipeRepo),
            refreshRecipesUseCase = RefreshRecipesUseCase(fakeRecipeRepo),
            logoutUseCase = LogoutUseCase(authRepo, fakeRecipeRepo),
            getRandomRecipeUseCase = GetRandomRecipeUseCase(fakeRecipeRepo),
            observeShakeUseCase = ObserveShakeUseCase(fakeShakeRepo),
            performHapticUseCase = PerformHapticUseCase(fakeHapticRepo),
            getUserPermissionsUseCase = permUseCase
        )
        runCurrent()
        assertTrue(listVmUser.uiState.value.permissions.canCreateRecipe)
        assertFalse(listVmUser.uiState.value.permissions.canAccessAdminFeatures)

        authRepo.currentSession = adminSession
        listVmUser.refreshRecipes(isManual = false)
        runCurrent()
        assertTrue(listVmUser.uiState.value.permissions.canCreateRecipe)
        assertTrue(listVmUser.uiState.value.permissions.canAccessAdminFeatures)
    }

    @Test
    fun recipeDetailViewModel_computesRecipePermissionsAndBlocksUnauthorizedDelete() = runTest {
        val authRepo = ConfigurableAuthRepository(user7Session)
        val permUseCase = GetUserPermissionsUseCase(authRepo)

        // USER viendo receta ajena
        val detailOtherVm = RecipeDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to 20)),
            observeRecipeByIdUseCase = ObserveRecipeByIdUseCase(fakeRecipeRepo),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRecipeRepo),
            deleteRecipeUseCase = DeleteRecipeUseCase(fakeRecipeRepo, permUseCase),
            markFavoriteRecipeUseCase = MarkFavoriteRecipeUseCase(fakeRecipeRepo),
            performHapticUseCase = PerformHapticUseCase(fakeHapticRepo),
            getUserPermissionsUseCase = permUseCase
        )
        runCurrent()

        assertFalse(detailOtherVm.uiState.value.permissions.canEditRecipe)
        assertFalse(detailOtherVm.uiState.value.permissions.canDeleteRecipe)
        assertTrue(detailOtherVm.uiState.value.permissions.canToggleFavorite)
        assertNotNull(detailOtherVm.uiState.value.authorizationNotice)

        detailOtherVm.deleteRecipe()
        runCurrent()
        assertFalse(detailOtherVm.uiState.value.isDeleted)
        assertNotNull(detailOtherVm.uiState.value.deleteErrorMessage)
        assertNotNull(fakeRecipeRepo.getRecipeById(20).getOrNull())

        // USER viendo receta histórica sin propietario
        val detailHistoricalVm = RecipeDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to 30)),
            observeRecipeByIdUseCase = ObserveRecipeByIdUseCase(fakeRecipeRepo),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRecipeRepo),
            deleteRecipeUseCase = DeleteRecipeUseCase(fakeRecipeRepo, permUseCase),
            markFavoriteRecipeUseCase = MarkFavoriteRecipeUseCase(fakeRecipeRepo),
            performHapticUseCase = PerformHapticUseCase(fakeHapticRepo),
            getUserPermissionsUseCase = permUseCase
        )
        runCurrent()
        assertFalse(detailHistoricalVm.uiState.value.permissions.canEditRecipe)
        assertFalse(detailHistoricalVm.uiState.value.permissions.canDeleteRecipe)
        assertTrue(detailHistoricalVm.uiState.value.authorizationNotice?.contains("histórica") == true)

        // ADMIN viendo receta histórica
        authRepo.currentSession = adminSession
        val detailAdminVm = RecipeDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to 30)),
            observeRecipeByIdUseCase = ObserveRecipeByIdUseCase(fakeRecipeRepo),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRecipeRepo),
            deleteRecipeUseCase = DeleteRecipeUseCase(fakeRecipeRepo, permUseCase),
            markFavoriteRecipeUseCase = MarkFavoriteRecipeUseCase(fakeRecipeRepo),
            performHapticUseCase = PerformHapticUseCase(fakeHapticRepo),
            getUserPermissionsUseCase = permUseCase
        )
        runCurrent()
        assertTrue(detailAdminVm.uiState.value.permissions.canEditRecipe)
        assertTrue(detailAdminVm.uiState.value.permissions.canDeleteRecipe)
        assertNull(detailAdminVm.uiState.value.authorizationNotice)
    }

    @Test
    fun recipeFormViewModel_blocksDirectNavigationToRecipeEditWhenUnauthorized() = runTest {
        val authRepo = ConfigurableAuthRepository(user7Session)
        val permUseCase = GetUserPermissionsUseCase(authRepo)

        // USER intentando abrir RecipeEdit en receta ajena (id = 20)
        val formOtherVm = RecipeFormViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to 20)),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRecipeRepo),
            createRecipeUseCase = CreateRecipeUseCase(fakeRecipeRepo, permUseCase),
            updateRecipeUseCase = UpdateRecipeUseCase(fakeRecipeRepo, permUseCase),
            getUserPermissionsUseCase = permUseCase
        )
        runCurrent()

        assertFalse(formOtherVm.uiState.value.isAuthorized)
        assertNotNull(formOtherVm.uiState.value.unauthorizedMessage)
        formOtherVm.saveRecipe()
        runCurrent()
        assertFalse(formOtherVm.uiState.value.isSuccess)
        assertEquals("Pozole de Usuario 99", fakeRecipeRepo.getRecipeById(20).getOrNull()?.nombre)

        // USER intentando abrir RecipeEdit en receta histórica (id = 30)
        val formHistoricalVm = RecipeFormViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to 30)),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRecipeRepo),
            createRecipeUseCase = CreateRecipeUseCase(fakeRecipeRepo, permUseCase),
            updateRecipeUseCase = UpdateRecipeUseCase(fakeRecipeRepo, permUseCase),
            getUserPermissionsUseCase = permUseCase
        )
        runCurrent()
        assertFalse(formHistoricalVm.uiState.value.isAuthorized)
        assertTrue(formHistoricalVm.uiState.value.unauthorizedMessage?.contains("histórica") == true)

        // USER propietario abriendo RecipeEdit en su receta (id = 10)
        val formOwnerVm = RecipeFormViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to 10)),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRecipeRepo),
            createRecipeUseCase = CreateRecipeUseCase(fakeRecipeRepo, permUseCase),
            updateRecipeUseCase = UpdateRecipeUseCase(fakeRecipeRepo, permUseCase),
            getUserPermissionsUseCase = permUseCase
        )
        runCurrent()
        assertTrue(formOwnerVm.uiState.value.isAuthorized)
        formOwnerVm.onNombreChange("Chilaquiles Editados")
        formOwnerVm.saveRecipe()
        runCurrent()
        assertTrue(formOwnerVm.uiState.value.isSuccess)
        assertEquals("Chilaquiles Editados", fakeRecipeRepo.getRecipeById(10).getOrNull()?.nombre)

        // ADMIN abriendo RecipeEdit en receta ajena (id = 20)
        authRepo.currentSession = adminSession
        val formAdminVm = RecipeFormViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to 20)),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRecipeRepo),
            createRecipeUseCase = CreateRecipeUseCase(fakeRecipeRepo, permUseCase),
            updateRecipeUseCase = UpdateRecipeUseCase(fakeRecipeRepo, permUseCase),
            getUserPermissionsUseCase = permUseCase
        )
        runCurrent()
        assertTrue(formAdminVm.uiState.value.isAuthorized)
        formAdminVm.onNombreChange("Pozole Admin")
        formAdminVm.saveRecipe()
        runCurrent()
        assertTrue(formAdminVm.uiState.value.isSuccess)
        assertEquals("Pozole Admin", fakeRecipeRepo.getRecipeById(20).getOrNull()?.nombre)
    }
}
