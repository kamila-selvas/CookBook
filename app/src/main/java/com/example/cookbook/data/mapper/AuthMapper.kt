package com.example.cookbook.data.mapper

import com.example.cookbook.data.dto.LoginResponseDto
import com.example.cookbook.domain.model.UserRole
import com.example.cookbook.domain.model.UserSession
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.Base64

fun LoginResponseDto.toDomain(email: String? = null): UserSession {
    val jwtPayload = decodeJwtPayload(accessToken)
    val extractedRole = extractRole(this, jwtPayload)
    val extractedUserId = extractUserId(this, jwtPayload)
    val extractedName = nombre?.takeIf { it.isNotBlank() }
        ?: usuario?.nombre?.takeIf { it.isNotBlank() }
        ?: extractStringClaim(jwtPayload, "nombre", "name")
    val extractedEmail = email?.takeIf { it.isNotBlank() }
        ?: correo?.takeIf { it.isNotBlank() }
        ?: usuario?.correo?.takeIf { it.isNotBlank() }
        ?: extractStringClaim(jwtPayload, "correo", "email")

    return UserSession(
        token = accessToken,
        tokenType = tokenType,
        email = extractedEmail,
        name = extractedName,
        role = extractedRole,
        userId = extractedUserId
    )
}

/**
 * Obtiene el rol del usuario de forma prioritaria y segura:
 * 1. Campo 'role' o 'rol' devuelto directamente en LoginResponseDto (o en usuario/user).
 * 2. Si no viene en el cuerpo, analiza el payload del JWT si contiene 'role' o 'rol'.
 * 3. Si no existe en ninguna fuente, asigna de forma segura UserRole.USER (principio de menor privilegio).
 */
private fun extractRole(dto: LoginResponseDto, jwtPayload: JsonObject?): UserRole {
    val directRole = dto.role?.takeIf { it.isNotBlank() }
        ?: dto.rol?.takeIf { it.isNotBlank() }
        ?: dto.usuario?.role?.takeIf { it.isNotBlank() }
        ?: dto.usuario?.rol?.takeIf { it.isNotBlank() }
    if (!directRole.isNullOrBlank()) {
        return UserRole.fromString(directRole)
    }

    val jwtRole = extractStringClaim(jwtPayload, "role", "rol")
    if (!jwtRole.isNullOrBlank()) {
        return UserRole.fromString(jwtRole)
    }

    return UserRole.USER
}

/**
 * Obtiene el ID del usuario de forma prioritaria:
 * 1. Campo user_id/usuario_id/userId/id del cuerpo de LoginResponseDto (o usuario.id).
 * 2. Claims del JWT ('user_id', 'usuario_id', 'userId', 'id', 'sub' numérico).
 * 3. null si no está presente.
 */
private fun extractUserId(dto: LoginResponseDto, jwtPayload: JsonObject?): Int? {
    val directId = dto.userId?.takeIf { it > 0 }
        ?: dto.usuario?.id?.takeIf { it > 0 }
    if (directId != null) {
        return directId
    }

    return extractIntClaim(jwtPayload, "user_id", "usuario_id", "userId", "id", "sub")
}

private fun decodeJwtPayload(accessToken: String): JsonObject? {
    return try {
        val parts = accessToken.split(".")
        if (parts.size < 2) return null
        val payloadBytes = Base64.getUrlDecoder().decode(parts[1])
        val parsed = JsonParser.parseString(String(payloadBytes, Charsets.UTF_8))
        if (parsed.isJsonObject) parsed.asJsonObject else null
    } catch (_: Exception) {
        null
    }
}

private fun extractStringClaim(json: JsonObject?, vararg keys: String): String? {
    if (json == null) return null
    for (key in keys) {
        val element = json.get(key) ?: continue
        if (element.isJsonPrimitive && element.asJsonPrimitive.isString) {
            val value = element.asString.trim()
            if (value.isNotEmpty()) return value
        }
    }
    return null
}

private fun extractIntClaim(json: JsonObject?, vararg keys: String): Int? {
    if (json == null) return null
    for (key in keys) {
        val element = json.get(key) ?: continue
        if (!element.isJsonPrimitive) continue
        val primitive = element.asJsonPrimitive
        val parsed = when {
            primitive.isNumber -> primitive.asInt
            primitive.isString -> primitive.asString.trim().toIntOrNull()
            else -> null
        }
        if (parsed != null && parsed > 0) {
            return parsed
        }
    }
    return null
}

