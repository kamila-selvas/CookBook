package com.example.cookbook

import com.example.cookbook.data.dto.LoginResponseDto
import com.example.cookbook.data.dto.LoginUserDto
import com.example.cookbook.data.mapper.toDomain
import com.example.cookbook.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class AuthMapperTest {

    @Test
    fun loginResponseDto_toDomain_mapsTokenAndEmailCorrectly() {
        val dto = LoginResponseDto(
            accessToken = "mock_jwt_token_12345",
            tokenType = "bearer"
        )

        val userSession = dto.toDomain(email = "test@cookbook.com")

        assertEquals("mock_jwt_token_12345", userSession.token)
        assertEquals("bearer", userSession.tokenType)
        assertEquals("test@cookbook.com", userSession.email)
        assertEquals(UserRole.USER, userSession.role)
        assertNull(userSession.userId)
    }

    @Test
    fun loginResponseDto_toDomain_readsDirectRoleAndUserId() {
        val dto = LoginResponseDto(
            accessToken = "mock_token",
            tokenType = "bearer",
            userId = 3,
            nombre = "Admin Principal",
            role = "ADMIN"
        )

        val userSession = dto.toDomain(email = "admin@cookbook.com")

        assertEquals(3, userSession.userId)
        assertEquals("Admin Principal", userSession.name)
        assertEquals(UserRole.ADMIN, userSession.role)
    }

    @Test
    fun loginResponseDto_toDomain_readsRolSpanishFieldAndNestedUser() {
        val dto = LoginResponseDto(
            accessToken = "mock_token",
            tokenType = "bearer",
            rol = "admin",
            usuario = LoginUserDto(
                id = 7,
                nombre = "Chef",
                correo = "chef@cookbook.com"
            )
        )

        val userSession = dto.toDomain()

        assertEquals(7, userSession.userId)
        assertEquals("Chef", userSession.name)
        assertEquals("chef@cookbook.com", userSession.email)
        assertEquals(UserRole.ADMIN, userSession.role)
    }

    @Test
    fun loginResponseDto_toDomain_fallsBackToJwtClaimsForUserIdAndRol() {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"3","rol":"ADMIN","nombre":"Admin JWT"}""".toByteArray())
        val jwt = "$header.$payload.signature"

        val dto = LoginResponseDto(
            accessToken = jwt,
            tokenType = "bearer"
        )

        val userSession = dto.toDomain(email = "admin@cookbook.com")

        assertEquals(3, userSession.userId)
        assertEquals(UserRole.ADMIN, userSession.role)
        assertEquals("Admin JWT", userSession.name)
    }

    @Test
    fun loginResponseDto_toDomain_ignoresNonNumericSubInJwt() {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"user@cookbook.com","role":"USER"}""".toByteArray())
        val jwt = "$header.$payload.signature"

        val dto = LoginResponseDto(
            accessToken = jwt,
            tokenType = "bearer"
        )

        val userSession = dto.toDomain()

        assertNull(userSession.userId)
        assertEquals(UserRole.USER, userSession.role)
    }
}
