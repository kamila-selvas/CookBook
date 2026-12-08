package com.example.cookbook.data.repository

import com.example.cookbook.data.api.AuthApiService
import com.example.cookbook.data.api.NetworkErrorMapper
import com.example.cookbook.data.dto.LoginRequestDto
import com.example.cookbook.data.dto.RegisterRequestDto
import com.example.cookbook.data.local.SessionManager
import com.example.cookbook.data.mapper.toDomain
import com.example.cookbook.domain.model.UserRole
import com.example.cookbook.domain.model.UserSession
import com.example.cookbook.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class NetworkAuthRepository @Inject constructor(
    private val authApiService: AuthApiService,
    private val sessionManager: SessionManager
) : AuthRepository {

    override suspend fun register(nombre: String, correo: String, password: String): Result<String> {
        return try {
            val request = RegisterRequestDto(
                nombre = nombre.trim(),
                correo = correo.trim(),
                password = password
            )
            val response = authApiService.register(request)
            val message = response.mensaje ?: response.message ?: "Registro completado con éxito."
            Result.success(message)
        } catch (e: Exception) {
            Result.failure(NetworkErrorMapper.mapThrowable(e, NetworkErrorMapper.Context.AUTH_REGISTER))
        }
    }

    override suspend fun login(correo: String, password: String): Result<UserSession> {
        return try {
            val request = LoginRequestDto(
                correo = correo.trim(),
                password = password
            )
            val response = authApiService.login(request)
            val session = response.toDomain(email = correo.trim())

            sessionManager.saveSession(
                token = session.token,
                tokenType = session.tokenType,
                email = session.email,
                name = session.name,
                role = session.role.name,
                userId = session.userId
            )

            Result.success(session)
        } catch (e: Exception) {
            Result.failure(NetworkErrorMapper.mapThrowable(e, NetworkErrorMapper.Context.AUTH_LOGIN))
        }
    }

    override fun logout() {
        sessionManager.clearSession()
    }

    override fun isLoggedIn(): Boolean {
        return sessionManager.isLoggedIn()
    }

    override fun getSession(): UserSession? {
        val token = sessionManager.getAuthToken() ?: return null
        val roleStr = sessionManager.getUserRole()
        return UserSession(
            token = token,
            tokenType = sessionManager.getTokenType(),
            email = sessionManager.getUserEmail(),
            name = sessionManager.getUserName(),
            role = UserRole.fromString(roleStr),
            userId = sessionManager.getUserId()
        )
    }

    override fun observeSessionExpired(): Flow<Unit> {
        return sessionManager.sessionExpiredEvents
    }
}
