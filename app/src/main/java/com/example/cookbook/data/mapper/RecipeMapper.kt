package com.example.cookbook.data.mapper

import com.example.cookbook.data.dto.RecipeDto
import com.example.cookbook.data.dto.RecipeRequestDto
import com.example.cookbook.data.local.RecipeEntity
import com.example.cookbook.domain.model.Recipe
import com.example.cookbook.domain.model.RecipeDurationUtils

fun RecipeDto.toDomain(duracionSegundos: Long? = null): Recipe {
    return Recipe(
        id = id,
        nombre = nombre,
        descripcion = descripcion,
        ingredientes = ingredientes,
        instrucciones = instrucciones,
        categoria = categoria,
        imagenUrl = imagenUrl,
        tiempoPreparacion = tiempoPreparacion,
        duracionSegundos = duracionSegundos,
        porciones = porciones,
        esFavorita = esFavorita,
        usuarioId = usuarioId
    )
}

fun List<RecipeDto>.toDomain(): List<Recipe> {
    return map { it.toDomain() }
}

fun RecipeDto.toEntity(duracionSegundos: Long? = null): RecipeEntity {
    return RecipeEntity(
        id = id,
        nombre = nombre,
        descripcion = descripcion,
        ingredientes = ingredientes,
        instrucciones = instrucciones,
        categoria = categoria,
        imagenUrl = imagenUrl,
        tiempoPreparacion = tiempoPreparacion,
        duracionSegundos = duracionSegundos,
        porciones = porciones,
        esFavorita = esFavorita,
        usuarioId = usuarioId
    )
}

fun List<RecipeDto>.toEntities(): List<RecipeEntity> {
    return map { it.toEntity() }
}

fun RecipeEntity.toDomain(): Recipe {
    return Recipe(
        id = id,
        nombre = nombre,
        descripcion = descripcion,
        ingredientes = ingredientes,
        instrucciones = instrucciones,
        categoria = categoria,
        imagenUrl = imagenUrl,
        tiempoPreparacion = tiempoPreparacion,
        duracionSegundos = duracionSegundos,
        porciones = porciones,
        esFavorita = esFavorita,
        usuarioId = usuarioId
    )
}

fun List<RecipeEntity>.entitiesToDomain(): List<Recipe> {
    return map { it.toDomain() }
}

fun Recipe.toEntity(): RecipeEntity {
    return RecipeEntity(
        id = id,
        nombre = nombre,
        descripcion = descripcion,
        ingredientes = ingredientes,
        instrucciones = instrucciones,
        categoria = categoria,
        imagenUrl = imagenUrl,
        tiempoPreparacion = tiempoPreparacion,
        duracionSegundos = duracionSegundos,
        porciones = porciones,
        esFavorita = esFavorita,
        usuarioId = usuarioId
    )
}

fun Recipe.toRequestDto(): RecipeRequestDto {
    val resolvedMinutes = duracionSegundos?.let { RecipeDurationUtils.toBackendMinutes(it) }
        ?: tiempoPreparacion
    return RecipeRequestDto(
        nombre = nombre.trim(),
        descripcion = descripcion?.trim(),
        ingredientes = ingredientes.trim(),
        instrucciones = instrucciones.trim(),
        categoria = categoria?.trim(),
        imagenUrl = imagenUrl?.trim(),
        tiempoPreparacion = resolvedMinutes,
        porciones = porciones,
        esFavorita = esFavorita
    )
}
