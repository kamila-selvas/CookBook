package com.example.cookbook

import com.example.cookbook.data.dto.RecipeDto
import com.example.cookbook.data.local.RecipeEntity
import com.example.cookbook.data.mapper.entitiesToDomain
import com.example.cookbook.data.mapper.toDomain
import com.example.cookbook.data.mapper.toEntities
import com.example.cookbook.data.mapper.toEntity
import com.example.cookbook.data.mapper.toRequestDto
import com.example.cookbook.domain.model.Recipe
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeMapperTest {

    @Test
    fun recipeDto_toDomain_mapsAllFieldsCorrectly() {
        val dto = RecipeDto(
            id = 101,
            nombre = "Pasta Carbonara",
            descripcion = "Receta clásica italiana",
            ingredientes = "Pasta, Huevo, Panceta, Queso Pecorino, Pimienta",
            instrucciones = "1. Cocinar la pasta. 2. Mezclar huevos y queso. 3. Dorar panceta y mezclar.",
            categoria = "Almuerzo",
            imagenUrl = "http://example.com/pasta.jpg",
            tiempoPreparacion = 25,
            porciones = 2,
            esFavorita = true,
            usuarioId = 3
        )

        val domainModel = dto.toDomain()

        assertEquals(101, domainModel.id)
        assertEquals("Pasta Carbonara", domainModel.nombre)
        assertEquals("Receta clásica italiana", domainModel.descripcion)
        assertEquals("Pasta, Huevo, Panceta, Queso Pecorino, Pimienta", domainModel.ingredientes)
        assertEquals("1. Cocinar la pasta. 2. Mezclar huevos y queso. 3. Dorar panceta y mezclar.", domainModel.instrucciones)
        assertEquals("Almuerzo", domainModel.categoria)
        assertEquals("http://example.com/pasta.jpg", domainModel.imagenUrl)
        assertEquals(25, domainModel.tiempoPreparacion)
        assertEquals(2, domainModel.porciones)
        assertTrue(domainModel.esFavorita)
        assertEquals(3, domainModel.usuarioId)
    }

    @Test
    fun recipeDto_toDomain_acceptsNullUsuarioIdForHistoricalRecipes() {
        val dto = RecipeDto(
            id = 55,
            nombre = "Receta Histórica",
            ingredientes = "Maíz, Agua",
            instrucciones = "Cocer",
            usuarioId = null
        )

        val domainModel = dto.toDomain()

        assertEquals(55, domainModel.id)
        assertNull(domainModel.usuarioId)
    }

    @Test
    fun recipeDto_gsonDeserialization_mapsUsuarioIdNullAndMissing() {
        val gson = Gson()

        val jsonWithOwner = """
            {
              "id": 10,
              "nombre": "Chilaquiles",
              "ingredientes": "Totopos, Salsa",
              "instrucciones": "Servir",
              "usuario_id": 7
            }
        """.trimIndent()

        val jsonWithNullOwner = """
            {
              "id": 11,
              "nombre": "Mole antiguo",
              "ingredientes": "Chiles, Chocolate",
              "instrucciones": "Moler",
              "usuario_id": null
            }
        """.trimIndent()

        val jsonWithoutOwnerField = """
            {
              "id": 12,
              "nombre": "Tamales",
              "ingredientes": "Masa, Hoja",
              "instrucciones": "Cocer al vapor"
            }
        """.trimIndent()

        val dtoWithOwner = gson.fromJson(jsonWithOwner, RecipeDto::class.java)
        val dtoWithNull = gson.fromJson(jsonWithNullOwner, RecipeDto::class.java)
        val dtoWithoutField = gson.fromJson(jsonWithoutOwnerField, RecipeDto::class.java)

        assertEquals(7, dtoWithOwner.usuarioId)
        assertNull(dtoWithNull.usuarioId)
        assertNull(dtoWithoutField.usuarioId)
    }

    @Test
    fun recipeMappers_preserveUsuarioIdAndNullAcrossEntityAndDomain() {
        val dtoWithOwner = RecipeDto(
            id = 1,
            nombre = "Tacos",
            ingredientes = "Tortilla, Carne",
            instrucciones = "Asar",
            usuarioId = 42
        )
        val dtoHistorical = RecipeDto(
            id = 2,
            nombre = "Sopa histórica",
            ingredientes = "Verduras",
            instrucciones = "Hervir",
            usuarioId = null
        )

        val entities: List<RecipeEntity> = listOf(dtoWithOwner, dtoHistorical).toEntities()
        assertEquals(42, entities[0].usuarioId)
        assertNull(entities[1].usuarioId)

        val domainFromEntities = entities.entitiesToDomain()
        assertEquals(42, domainFromEntities[0].usuarioId)
        assertNull(domainFromEntities[1].usuarioId)

        val reMappedEntities = domainFromEntities.map { it.toEntity() }
        assertEquals(42, reMappedEntities[0].usuarioId)
        assertNull(reMappedEntities[1].usuarioId)
    }

    @Test
    fun recipe_toRequestDto_trimsAndMapsFieldsCorrectly() {
        val recipe = Recipe(
            id = 0,
            nombre = "  Ensalada César  ",
            descripcion = "  Lechuga fresca con aderezo  ",
            ingredientes = "  Lechuga, Pollo, Queso, Crutones  ",
            instrucciones = "  Mezclar todo en un bowl  ",
            categoria = "  Cena  ",
            imagenUrl = "  http://example.com/ensalada.jpg  ",
            tiempoPreparacion = 15,
            porciones = 1,
            esFavorita = false
        )

        val requestDto = recipe.toRequestDto()

        assertEquals("Ensalada César", requestDto.nombre)
        assertEquals("Lechuga fresca con aderezo", requestDto.descripcion)
        assertEquals("Lechuga, Pollo, Queso, Crutones", requestDto.ingredientes)
        assertEquals("Mezclar todo en un bowl", requestDto.instrucciones)
        assertEquals("Cena", requestDto.categoria)
        assertEquals("http://example.com/ensalada.jpg", requestDto.imagenUrl)
        assertEquals(15, requestDto.tiempoPreparacion)
        assertEquals(1, requestDto.porciones)
        assertEquals(false, requestDto.esFavorita)
    }

    @Test
    fun recipeDtoList_toDomain_mapsAllItems() {
        val dtoList = listOf(
            RecipeDto(id = 1, nombre = "Receta 1", ingredientes = "Ing 1", instrucciones = "Inst 1"),
            RecipeDto(id = 2, nombre = "Receta 2", ingredientes = "Ing 2", instrucciones = "Inst 2")
        )

        val domainList = dtoList.toDomain()

        assertEquals(2, domainList.size)
        assertEquals(1, domainList[0].id)
        assertEquals(2, domainList[1].id)
    }
}
