package com.example.cookbook.data.repository

import com.example.cookbook.data.api.ApiException
import com.example.cookbook.data.api.NetworkErrorMapper
import com.example.cookbook.data.api.RecipeApiService
import com.example.cookbook.data.dto.FavoriteRecipeRequestDto
import com.example.cookbook.data.local.RecipeDao
import com.example.cookbook.data.mapper.entitiesToDomain
import com.example.cookbook.data.mapper.toDomain
import com.example.cookbook.data.mapper.toEntities
import com.example.cookbook.data.mapper.toEntity
import com.example.cookbook.data.mapper.toRequestDto
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.ResourceResult
import com.example.cookbook.domain.repository.RecipeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RecipeRepositoryImpl @Inject constructor(
    private val recipeApiService: RecipeApiService,
    private val recipeDao: RecipeDao
) : RecipeRepository {

    override fun observeRecipes(): Flow<List<Recipe>> {
        return recipeDao.observeAll().map { entities ->
            entities.entitiesToDomain()
        }
    }

    override fun observeRecipeById(id: Int): Flow<Recipe?> {
        return recipeDao.observeById(id).map { entity ->
            entity?.toDomain()
        }
    }

    override suspend fun refresh(): ResourceResult<Unit> {
        return try {
            val remoteDtos = recipeApiService.getRecipes()
            val existingById = recipeDao.getAll().associateBy { it.id }
            val remoteEntities = remoteDtos.map { dto ->
                val existing = existingById[dto.id]
                val preservedDuration = preserveLocalDurationIfMatching(existing, dto.tiempoPreparacion)
                dto.toEntity(duracionSegundos = preservedDuration)
            }

            recipeDao.upsertAll(remoteEntities)

            // Borra de Room las recetas que ya no vengan del servidor
            val remoteIds = remoteEntities.map { it.id }.toSet()
            val currentLocal = recipeDao.getAll()
            currentLocal.filter { it.id !in remoteIds }.forEach { obsolete ->
                recipeDao.deleteById(obsolete.id)
            }

            ResourceResult.Success(Unit)
        } catch (e: SocketTimeoutException) {
            ResourceResult.NetworkError("Tiempo de espera agotado al conectar. Mostrando recetas guardadas localmente.")
        } catch (e: IOException) {
            ResourceResult.NetworkError("Sin conexión a internet. Mostrando recetas guardadas localmente.")
        } catch (e: HttpException) {
            when (e.code()) {
                401 -> ResourceResult.Unauthorized
                else -> ResourceResult.ServerError(
                    e.code(),
                    NetworkErrorMapper.mapThrowable(e, NetworkErrorMapper.Context.RECIPE_GENERAL).message
                )
            }
        } catch (e: Exception) {
            ResourceResult.UnknownError(
                NetworkErrorMapper.mapThrowable(e, NetworkErrorMapper.Context.RECIPE_GENERAL).message
            )
        }
    }

    override suspend fun getRecipes(): Result<List<Recipe>> {
        refresh()
        val cached = recipeDao.getAll().entitiesToDomain()
        return Result.success(cached)
    }

    override suspend fun getRecipeById(id: Int): Result<Recipe> {
        return try {
            val remoteDto = recipeApiService.getRecipeById(id)
            val existing = recipeDao.getById(id)
            val preservedDuration = preserveLocalDurationIfMatching(existing, remoteDto.tiempoPreparacion)
            val entity = remoteDto.toEntity(duracionSegundos = preservedDuration)
            recipeDao.upsert(entity)
            Result.success(entity.toDomain())
        } catch (e: Exception) {
            if (e is HttpException && (e.code() == 401 || e.code() == 403)) {
                return Result.failure(NetworkErrorMapper.mapThrowable(e, NetworkErrorMapper.Context.RECIPE_GENERAL))
            }
            val local = recipeDao.getById(id)
            if (local != null) {
                Result.success(local.toDomain())
            } else {
                Result.failure(NetworkErrorMapper.mapThrowable(e, NetworkErrorMapper.Context.RECIPE_GENERAL))
            }
        }
    }

    override suspend fun createRecipe(recipe: Recipe): Result<Recipe> {
        return try {
            val responseDto = recipeApiService.createRecipe(recipe.toRequestDto())
            val savedEntity = responseDto.toEntity(duracionSegundos = recipe.duracionSegundos)
            recipeDao.upsert(savedEntity)
            Result.success(savedEntity.toDomain())
        } catch (e: Exception) {
            Result.failure(NetworkErrorMapper.mapThrowable(e, NetworkErrorMapper.Context.RECIPE_GENERAL))
        }
    }

    override suspend fun updateRecipe(id: Int, recipe: Recipe): Result<Recipe> {
        return try {
            val responseDto = recipeApiService.updateRecipe(id, recipe.toRequestDto())
            val updatedEntity = responseDto.toEntity(duracionSegundos = recipe.duracionSegundos)
            recipeDao.upsert(updatedEntity)
            Result.success(updatedEntity.toDomain())
        } catch (e: Exception) {
            Result.failure(NetworkErrorMapper.mapThrowable(e, NetworkErrorMapper.Context.RECIPE_GENERAL))
        }
    }

    override suspend fun markFavorite(id: Int, isFavorite: Boolean): Result<Recipe> {
        return try {
            val responseDto = recipeApiService.markFavorite(
                recipeId = id,
                request = FavoriteRecipeRequestDto(esFavorita = isFavorite)
            )
            val resolvedFavorite = responseDto.esFavorita ?: isFavorite
            val existingLocal = recipeDao.getById(id)
            val updatedEntity = if (existingLocal != null) {
                existingLocal.copy(esFavorita = resolvedFavorite)
            } else {
                recipeApiService.getRecipeById(id).toEntity().copy(esFavorita = resolvedFavorite)
            }
            recipeDao.upsert(updatedEntity)
            Result.success(updatedEntity.toDomain())
        } catch (e: Exception) {
            Result.failure(NetworkErrorMapper.mapThrowable(e, NetworkErrorMapper.Context.RECIPE_FAVORITE))
        }
    }

    override suspend fun deleteRecipe(id: Int): Result<Unit> {
        return try {
            val response = recipeApiService.deleteRecipe(id)
            if (response.isSuccessful) {
                recipeDao.deleteById(id)
                Result.success(Unit)
            } else {
                val rawBody = try {
                    response.errorBody()?.string()
                } catch (_: Exception) {
                    null
                }
                val message = NetworkErrorMapper.parseHttpError(
                    code = response.code(),
                    errorBody = rawBody,
                    context = NetworkErrorMapper.Context.RECIPE_GENERAL
                )
                Result.failure(ApiException(statusCode = response.code(), message = message))
            }
        } catch (e: Exception) {
            Result.failure(NetworkErrorMapper.mapThrowable(e, NetworkErrorMapper.Context.RECIPE_GENERAL))
        }
    }

    override suspend fun clearLocalData() {
        recipeDao.clear()
    }

    private fun preserveLocalDurationIfMatching(
        existing: com.example.cookbook.data.local.RecipeEntity?,
        remoteMinutes: Int?
    ): Long? {
        if (existing?.duracionSegundos == null) return null
        return if (existing.tiempoPreparacion == remoteMinutes) {
            existing.duracionSegundos
        } else {
            null
        }
    }
}
