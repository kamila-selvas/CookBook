package com.example.cookbook.domain.model

data class Recipe(
    val id: Int = 0,
    val nombre: String,
    val descripcion: String? = null,
    val ingredientes: String,
    val instrucciones: String,
    val categoria: String? = null,
    val imagenUrl: String? = null,
    val tiempoPreparacion: Int? = null,
    val duracionSegundos: Long? = null,
    val porciones: Int? = null,
    val esFavorita: Boolean = false,
    val usuarioId: Int? = null
) {
    fun effectiveDurationSeconds(): Long? {
        return when {
            duracionSegundos != null -> duracionSegundos.coerceAtLeast(0L)
            tiempoPreparacion != null -> (tiempoPreparacion.toLong() * 60L).coerceAtLeast(0L)
            else -> null
        }
    }
}
