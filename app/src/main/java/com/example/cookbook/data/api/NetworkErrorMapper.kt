package com.example.cookbook.data.api

import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Excepción tipada para distinguir errores HTTP, de conectividad y de timeout
 * sin acoplar la capa de repositorio con detalles de Retrofit.
 */
class ApiException(
    val statusCode: Int? = null,
    val isNetworkError: Boolean = false,
    val isTimeout: Boolean = false,
    override val message: String,
    cause: Throwable? = null
) : Exception(message, cause)

object NetworkErrorMapper {

    enum class Context {
        AUTH_LOGIN,
        AUTH_REGISTER,
        RECIPE_GENERAL,
        RECIPE_FAVORITE
    }

    fun mapThrowable(throwable: Throwable, context: Context = Context.RECIPE_GENERAL): ApiException {
        return when (throwable) {
            is ApiException -> throwable
            is HttpException -> {
                val code = throwable.code()
                val rawBody = try {
                    throwable.response()?.errorBody()?.string()
                } catch (_: Exception) {
                    null
                }
                ApiException(
                    statusCode = code,
                    message = parseHttpError(code, rawBody, context),
                    cause = throwable
                )
            }
            is SocketTimeoutException -> ApiException(
                isNetworkError = true,
                isTimeout = true,
                message = "Tiempo de espera agotado al conectar con el servidor. Intenta nuevamente.",
                cause = throwable
            )
            is IOException -> ApiException(
                isNetworkError = true,
                message = when (context) {
                    Context.AUTH_LOGIN, Context.AUTH_REGISTER ->
                        "Error de conexión. Verifica el acceso a la red de tu dispositivo."
                    Context.RECIPE_FAVORITE ->
                        "Error de red. No se pudo actualizar el estado de favorita."
                    Context.RECIPE_GENERAL ->
                        "Sin conexión con el servidor. Verifica tu acceso a internet."
                },
                cause = throwable
            )
            is JsonParseException -> ApiException(
                message = "El servidor devolvió una respuesta inesperada. Intenta más tarde.",
                cause = throwable
            )
            else -> ApiException(
                message = throwable.message?.takeIf { it.isNotBlank() }
                    ?: "Ocurrió un error inesperado al comunicarse con el servidor.",
                cause = throwable
            )
        }
    }

    fun parseHttpError(
        code: Int,
        errorBody: String?,
        context: Context = Context.RECIPE_GENERAL
    ): String {
        val serverDetail = extractDetailMessage(errorBody)
        if (!serverDetail.isNullOrBlank()) {
            // Para 401 y 403 en recetas mantenemos mensajes claros y consistentes si el servidor devuelve textos técnicos en inglés
            if (code == 401 && context != Context.AUTH_LOGIN) {
                return "Tu sesión ha expirado o no estás autenticado. Inicia sesión nuevamente."
            }
            if (code == 403) {
                return serverDetail
            }
            return serverDetail
        }

        return when (code) {
            400 -> "Datos incorrectos. Revisa la información enviada."
            401 -> when (context) {
                Context.AUTH_LOGIN -> "Correo o contraseña incorrectos."
                else -> "Tu sesión ha expirado o no estás autenticado. Inicia sesión nuevamente."
            }
            403 -> "No tienes permisos suficientes para realizar esta acción."
            404 -> when (context) {
                Context.AUTH_LOGIN, Context.AUTH_REGISTER -> "Servicio o usuario no encontrado."
                Context.RECIPE_FAVORITE ->
                    "No se pudo actualizar favorito: la receta no existe o el servidor aún no habilita PATCH /favorito (Código 404)."
                Context.RECIPE_GENERAL -> "Receta no encontrada."
            }
            405, 501 -> when (context) {
                Context.RECIPE_FAVORITE ->
                    "El servidor aún no implementa el endpoint independiente de favoritos (Código $code)."
                else -> "Operación no soportada por el servidor (Código $code)."
            }
            409 -> "El correo electrónico ya está registrado."
            422 -> when (context) {
                Context.AUTH_LOGIN, Context.AUTH_REGISTER ->
                    "Error de validación. Revisa el formato de correo o contraseña."
                else -> "Los datos enviados no son válidos."
            }
            500 -> "Error interno en el servidor. Intenta de nuevo más tarde."
            502, 503, 504 -> "El servidor no está disponible temporalmente (Código $code). Intenta más tarde."
            else -> "Respuesta inesperada del servidor (Código $code)."
        }
    }

    private fun extractDetailMessage(errorBody: String?): String? {
        if (errorBody.isNullOrBlank()) return null
        return try {
            val parsed = JsonParser.parseString(errorBody)
            if (!parsed.isJsonObject) return null
            val obj = parsed.asJsonObject
            for (key in listOf("detail", "mensaje", "message")) {
                val elem = obj.get(key)
                if (elem != null && elem.isJsonPrimitive && elem.asJsonPrimitive.isString) {
                    val value = elem.asString.trim()
                    if (value.isNotEmpty()) return value
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
