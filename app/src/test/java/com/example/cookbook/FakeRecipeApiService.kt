package com.example.cookbook

import com.example.cookbook.data.api.RecipeApiService
import com.example.cookbook.data.dto.FavoriteRecipeRequestDto
import com.example.cookbook.data.dto.FavoriteRecipeResponseDto
import com.example.cookbook.data.dto.RecipeDto
import com.example.cookbook.data.dto.RecipeRequestDto
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

class FakeRecipeApiService : RecipeApiService {
    val remoteRecipes: MutableList<RecipeDto> = mutableListOf()
    var shouldThrowNetworkError: Boolean = false
    var shouldThrowTimeoutError: Boolean = false
    var shouldThrowHttpError: Int? = null
    var errorBodyJson: String = "{}"
    var updateRecipeCallCount: Int = 0
    var markFavoriteCallCount: Int = 0

    override suspend fun getRecipes(): List<RecipeDto> {
        maybeThrowConfiguredErrors()
        return remoteRecipes
    }

    override suspend fun getRecipeById(recipeId: Int): RecipeDto {
        maybeThrowConfiguredErrors()
        return remoteRecipes.find { it.id == recipeId } ?: throw IOException("Not found")
    }

    override suspend fun createRecipe(recipe: RecipeRequestDto): RecipeDto {
        maybeThrowConfiguredErrors()
        val newId = (remoteRecipes.maxOfOrNull { it.id } ?: 0) + 1
        val created = RecipeDto(
            id = newId,
            nombre = recipe.nombre,
            descripcion = recipe.descripcion,
            ingredientes = recipe.ingredientes,
            instrucciones = recipe.instrucciones,
            categoria = recipe.categoria,
            imagenUrl = recipe.imagenUrl,
            tiempoPreparacion = recipe.tiempoPreparacion,
            porciones = recipe.porciones,
            esFavorita = recipe.esFavorita
        )
        remoteRecipes.add(created)
        return created
    }

    override suspend fun updateRecipe(recipeId: Int, recipe: RecipeRequestDto): RecipeDto {
        updateRecipeCallCount++
        maybeThrowConfiguredErrors()
        val index = remoteRecipes.indexOfFirst { it.id == recipeId }
        val existingOwner = if (index >= 0) remoteRecipes[index].usuarioId else null
        val updated = RecipeDto(
            id = recipeId,
            nombre = recipe.nombre,
            descripcion = recipe.descripcion,
            ingredientes = recipe.ingredientes,
            instrucciones = recipe.instrucciones,
            categoria = recipe.categoria,
            imagenUrl = recipe.imagenUrl,
            tiempoPreparacion = recipe.tiempoPreparacion,
            porciones = recipe.porciones,
            esFavorita = recipe.esFavorita,
            usuarioId = existingOwner
        )
        if (index >= 0) {
            remoteRecipes[index] = updated
        } else {
            remoteRecipes.add(updated)
        }
        return updated
    }

    override suspend fun deleteRecipe(recipeId: Int): Response<Unit> {
        if (shouldThrowTimeoutError) throw SocketTimeoutException("Timeout")
        if (shouldThrowNetworkError) throw IOException("Network unreachable")
        shouldThrowHttpError?.let { code ->
            return Response.error(code, errorBodyJson.toResponseBody(null))
        }
        remoteRecipes.removeAll { it.id == recipeId }
        return Response.success(Unit)
    }

    override suspend fun markFavorite(
        recipeId: Int,
        request: FavoriteRecipeRequestDto
    ): FavoriteRecipeResponseDto {
        markFavoriteCallCount++
        maybeThrowConfiguredErrors()
        val index = remoteRecipes.indexOfFirst { it.id == recipeId }
        if (index >= 0) {
            remoteRecipes[index] = remoteRecipes[index].copy(esFavorita = request.esFavorita)
        }
        return FavoriteRecipeResponseDto(
            id = recipeId,
            esFavorita = request.esFavorita
        )
    }

    private fun maybeThrowConfiguredErrors() {
        if (shouldThrowTimeoutError) {
            throw SocketTimeoutException("Timeout")
        }
        if (shouldThrowNetworkError) {
            throw IOException("Network unreachable")
        }
        shouldThrowHttpError?.let { code ->
            val errorResponse = Response.error<Any>(code, errorBodyJson.toResponseBody(null))
            throw HttpException(errorResponse)
        }
    }
}
