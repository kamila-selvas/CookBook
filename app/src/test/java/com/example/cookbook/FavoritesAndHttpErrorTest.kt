package com.example.cookbook

import android.content.SharedPreferences
import androidx.lifecycle.SavedStateHandle
import com.example.cookbook.data.api.ApiException
import com.example.cookbook.data.api.AuthInterceptor
import com.example.cookbook.data.api.NetworkErrorMapper
import com.example.cookbook.data.dto.RecipeDto
import com.example.cookbook.data.local.RecipeEntity
import com.example.cookbook.data.local.SessionManager
import com.example.cookbook.data.repository.RecipeRepositoryImpl
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.ResourceResult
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
import com.example.cookbook.domain.usecase.ObserveRecipesUseCase
import com.example.cookbook.domain.usecase.ObserveRecipeByIdUseCase
import com.example.cookbook.domain.usecase.ObserveShakeUseCase
import com.example.cookbook.domain.usecase.PerformHapticUseCase
import com.example.cookbook.domain.usecase.RefreshRecipesUseCase
import com.example.cookbook.domain.usecase.UpdateRecipeUseCase
import com.example.cookbook.ui.recipes.RecipeDetailViewModel
import com.example.cookbook.ui.recipes.RecipeFormViewModel
import com.example.cookbook.ui.recipes.RecipeListEvent
import com.example.cookbook.ui.recipes.RecipeListViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class FavoritesAndHttpErrorTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeDao: FakeRecipeDao
    private lateinit var fakeApi: FakeRecipeApiService
    private lateinit var repository: RecipeRepositoryImpl

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private var clearRequested = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor {
                if (key != null) pending[key] = value
                return this
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = this
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
                if (key != null) pending[key] = value
                return this
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = this
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = this
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = this
            override fun remove(key: String?): SharedPreferences.Editor {
                if (key != null) pending[key] = null
                return this
            }

            override fun clear(): SharedPreferences.Editor {
                clearRequested = true
                return this
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearRequested) data.clear()
                pending.forEach { (k, v) ->
                    if (v == null) data.remove(k) else data[k] = v
                }
            }
        }
    }

    private fun createSessionManager(): SessionManager {
        return SessionManager(InMemorySharedPreferences())
    }

    private fun createInterceptorChain(url: String, responseCode: Int): Interceptor.Chain {
        val request = Request.Builder().url(url).build()
        return object : Interceptor.Chain {
            override fun request(): Request = request
            override fun proceed(request: Request): Response {
                return Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(responseCode)
                    .message("HTTP $responseCode")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }

            override fun connection(): Connection? = null
            override fun call(): okhttp3.Call = throw UnsupportedOperationException()
            override fun connectTimeoutMillis(): Int = 1000
            override fun withConnectTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
            override fun readTimeoutMillis(): Int = 1000
            override fun withReadTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
            override fun writeTimeoutMillis(): Int = 1000
            override fun withWriteTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        }
    }

    private class StubAuthRepository(private val session: UserSession?) : AuthRepository {
        override suspend fun register(nombre: String, correo: String, password: String): Result<String> = Result.success("ok")
        override suspend fun login(correo: String, password: String): Result<UserSession> = Result.success(session!!)
        override fun logout() {}
        override fun isLoggedIn(): Boolean = session != null
        override fun getSession(): UserSession? = session
        override fun observeSessionExpired(): Flow<Unit> = emptyFlow()
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeDao = FakeRecipeDao()
        fakeApi = FakeRecipeApiService()
        repository = RecipeRepositoryImpl(fakeApi, fakeDao)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun markFavorite_andUnmarkFavorite_useDedicatedEndpointWithoutCallingPutOrAlterOtherFields() = runBlocking {
        val initialEntity = RecipeEntity(
            id = 15,
            nombre = "Mole Poblano",
            descripcion = "Receta tradicional",
            ingredientes = "Chiles, Chocolate, Pollo",
            instrucciones = "Moler y guisar",
            categoria = "Almuerzo",
            tiempoPreparacion = 90,
            porciones = 6,
            esFavorita = false,
            usuarioId = 99
        )
        fakeDao.upsert(initialEntity)
        fakeApi.remoteRecipes.add(
            RecipeDto(
                id = 15,
                nombre = "Mole Poblano",
                descripcion = "Receta tradicional",
                ingredientes = "Chiles, Chocolate, Pollo",
                instrucciones = "Moler y guisar",
                categoria = "Almuerzo",
                tiempoPreparacion = 90,
                porciones = 6,
                esFavorita = false,
                usuarioId = 99
            )
        )

        val useCase = MarkFavoriteRecipeUseCase(repository)

        // Marcar como favorita
        val markResult = useCase(id = 15, isFavorite = true)
        assertTrue(markResult.isSuccess)
        assertTrue(markResult.getOrNull()?.esFavorita == true)
        assertEquals(1, fakeApi.markFavoriteCallCount)
        assertEquals(0, fakeApi.updateRecipeCallCount)
        assertEquals("Mole Poblano", fakeDao.getById(15)?.nombre)
        assertEquals(99, fakeDao.getById(15)?.usuarioId)

        // Quitar de favoritos
        val unmarkResult = useCase(id = 15, isFavorite = false)
        assertTrue(unmarkResult.isSuccess)
        assertFalse(unmarkResult.getOrNull()?.esFavorita ?: true)
        assertEquals(2, fakeApi.markFavoriteCallCount)
        assertEquals(0, fakeApi.updateRecipeCallCount)
        assertEquals("Chiles, Chocolate, Pollo", fakeDao.getById(15)?.ingredientes)
    }

    @Test
    fun authInterceptor_on401_clearsSessionAndEmitsExpiredEvent() = runTest {
        val sessionManager = createSessionManager()
        sessionManager.saveSession(
            token = "valid_jwt",
            email = "user@cookbook.com",
            role = "USER",
            userId = 7
        )
        val interceptor = AuthInterceptor(sessionManager)

        var expiredEmitted = false
        val job = launch {
            sessionManager.sessionExpiredEvents.first()
            expiredEmitted = true
        }
        runCurrent()

        interceptor.intercept(createInterceptorChain("http://localhost:8000/api/recetas/", 401))
        runCurrent()

        assertFalse(sessionManager.isLoggedIn())
        assertNull(sessionManager.getAuthToken())
        assertNull(sessionManager.getUserId())
        assertTrue(expiredEmitted)
        job.cancel()
    }

    @Test
    fun authInterceptor_on403_keepsSessionActiveAndDoesNotEmitExpiredEvent() = runTest {
        val sessionManager = createSessionManager()
        sessionManager.saveSession(
            token = "valid_jwt",
            email = "user@cookbook.com",
            role = "USER",
            userId = 7
        )
        val interceptor = AuthInterceptor(sessionManager)

        var expiredEmitted = false
        val job = launch {
            sessionManager.sessionExpiredEvents.first()
            expiredEmitted = true
        }
        runCurrent()

        interceptor.intercept(createInterceptorChain("http://localhost:8000/api/recetas/99", 403))
        runCurrent()

        assertTrue(sessionManager.isLoggedIn())
        assertEquals("valid_jwt", sessionManager.getAuthToken())
        assertEquals(7, sessionManager.getUserId())
        assertEquals("USER", sessionManager.getUserRole())
        assertFalse(expiredEmitted)
        job.cancel()
    }

    @Test
    fun repository_handles401_403_networkError_andTimeoutProperly() = runBlocking {
        fakeApi.shouldThrowHttpError = 401
        val refresh401 = repository.refresh()
        assertTrue(refresh401 is ResourceResult.Unauthorized)

        fakeApi.shouldThrowHttpError = 403
        val refresh403 = repository.refresh()
        assertTrue(refresh403 is ResourceResult.ServerError)
        assertEquals(403, (refresh403 as ResourceResult.ServerError).code)

        val update403 = repository.updateRecipe(
            20,
            Recipe(id = 20, nombre = "X", ingredientes = "Y", instrucciones = "Z")
        )
        assertTrue(update403.isFailure)
        val ex403 = update403.exceptionOrNull() as ApiException
        assertEquals(403, ex403.statusCode)
        assertTrue(ex403.message.contains("permisos", ignoreCase = true))

        val delete403 = repository.deleteRecipe(20)
        assertTrue(delete403.isFailure)
        assertEquals(403, (delete403.exceptionOrNull() as ApiException).statusCode)

        fakeApi.shouldThrowHttpError = null
        fakeApi.shouldThrowNetworkError = true
        val favNetworkErr = repository.markFavorite(20, true)
        assertTrue(favNetworkErr.isFailure)
        assertTrue((favNetworkErr.exceptionOrNull() as ApiException).isNetworkError)

        fakeApi.shouldThrowNetworkError = false
        fakeApi.shouldThrowTimeoutError = true
        val favTimeoutErr = repository.markFavorite(20, true)
        assertTrue(favTimeoutErr.isFailure)
        val timeoutEx = favTimeoutErr.exceptionOrNull() as ApiException
        assertTrue(timeoutEx.isTimeout)
        assertTrue(timeoutEx.message.contains("Tiempo de espera", ignoreCase = true))
    }

    @Test
    fun recipeDetailViewModel_surfacesFavoriteErrorWithoutChangingLocalFavoriteState() = runTest {
        val fakeRepo = FakeRecipeRepository().apply {
            recipesToReturn = listOf(
                Recipe(
                    id = 42,
                    nombre = "Sopa Azteca",
                    ingredientes = "Tortilla, Jitomate",
                    instrucciones = "Freír y servir",
                    esFavorita = false,
                    usuarioId = 99
                )
            )
            favoriteErrorToThrow = ApiException(
                statusCode = 404,
                message = "El servidor aún no habilita PATCH /favorito (Código 404)."
            )
        }
        val permUseCase = GetUserPermissionsUseCase(
            StubAuthRepository(UserSession(token = "t", role = UserRole.USER, userId = 7))
        )
        val vm = RecipeDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to 42)),
            observeRecipeByIdUseCase = ObserveRecipeByIdUseCase(fakeRepo),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRepo),
            deleteRecipeUseCase = DeleteRecipeUseCase(fakeRepo, permUseCase),
            markFavoriteRecipeUseCase = MarkFavoriteRecipeUseCase(fakeRepo, permUseCase),
            performHapticUseCase = PerformHapticUseCase(FakeHapticRepository()),
            getUserPermissionsUseCase = permUseCase
        )
        runCurrent()

        vm.toggleFavorite()
        runCurrent()

        assertFalse(vm.uiState.value.recipe?.esFavorita ?: true)
        assertEquals("El servidor aún no habilita PATCH /favorito (Código 404).", vm.uiState.value.favoriteErrorMessage)
    }

    @Test
    fun recipeListViewModel_showsServerErrorMessageInsteadOfOfflineWarningOn403() = runTest {
        val fakeRepo = FakeRecipeRepository().apply {
            recipesToReturn = listOf(
                Recipe(id = 1, nombre = "Taco", ingredientes = "Tortilla", instrucciones = "Calentar")
            )
            refreshResultToReturn = ResourceResult.ServerError(403, "No tienes permisos suficientes.")
        }
        val authRepo = StubAuthRepository(UserSession(token = "t", role = UserRole.USER, userId = 7))
        val vm = RecipeListViewModel(
            observeRecipesUseCase = ObserveRecipesUseCase(fakeRepo),
            refreshRecipesUseCase = RefreshRecipesUseCase(fakeRepo),
            logoutUseCase = LogoutUseCase(authRepo, fakeRepo),
            getRandomRecipeUseCase = GetRandomRecipeUseCase(fakeRepo),
            observeShakeUseCase = ObserveShakeUseCase(FakeShakeRepository()),
            performHapticUseCase = PerformHapticUseCase(FakeHapticRepository()),
            getUserPermissionsUseCase = GetUserPermissionsUseCase(authRepo)
        )

        val events = mutableListOf<RecipeListEvent>()
        val job = launch {
            vm.events.collect { events.add(it) }
        }

        runCurrent()

        assertFalse(vm.uiState.value.isOfflineWarning)
        assertTrue(events.any { it is RecipeListEvent.ShowMessage && it.message == "No tienes permisos suficientes." })
        job.cancel()
    }

    @Test
    fun recipeFormViewModel_surfaces403ErrorWhenEditingOtherUsersRecipeFromServer() = runTest {
        val fakeRepo = FakeRecipeRepository().apply {
            recipesToReturn = listOf(
                Recipe(id = 50, nombre = "Receta", ingredientes = "Ing", instrucciones = "Inst", usuarioId = 7)
            )
            updateErrorToThrow = ApiException(
                statusCode = 403,
                message = "No tienes permisos para modificar esta receta."
            )
        }
        val permUseCase = GetUserPermissionsUseCase(
            StubAuthRepository(UserSession(token = "t", role = UserRole.USER, userId = 7))
        )
        val vm = RecipeFormViewModel(
            savedStateHandle = SavedStateHandle(mapOf("recipeId" to 50)),
            getRecipeByIdUseCase = GetRecipeByIdUseCase(fakeRepo),
            createRecipeUseCase = CreateRecipeUseCase(fakeRepo, permUseCase),
            updateRecipeUseCase = UpdateRecipeUseCase(fakeRepo, permUseCase),
            getUserPermissionsUseCase = permUseCase
        )
        runCurrent()

        vm.saveRecipe()
        runCurrent()

        assertFalse(vm.uiState.value.isSuccess)
        assertEquals("No tienes permisos para modificar esta receta.", vm.uiState.value.errorMessage)
    }

    @Test
    fun networkErrorMapper_mapsUnexpectedHttpCodeAndTimeoutCorrectly() {
        val unexpected502 = NetworkErrorMapper.parseHttpError(502, null)
        assertTrue(unexpected502.contains("502"))

        val timeoutEx = NetworkErrorMapper.mapThrowable(SocketTimeoutException("Read timed out"))
        assertTrue(timeoutEx.isTimeout)
        assertTrue(timeoutEx.isNetworkError)
    }
}
