package com.example.cookbook.data.api

import com.example.cookbook.data.local.SessionManager
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

class AuthInterceptor @Inject constructor(
    private val sessionManager: SessionManager
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val path = originalRequest.url.encodedPath

        // Peticiones públicas de autenticación (Login/Registro)
        val isAuthEndpoint = path.contains("api/auth/login") || path.contains("api/auth/registro")

        val token = sessionManager.getAuthToken()
        val hasExistingAuthHeader = originalRequest.header("Authorization") != null

        val requestToProceed = if (!token.isNullOrBlank() && !hasExistingAuthHeader && !isAuthEndpoint) {
            val tokenType = sessionManager.getTokenType().replaceFirstChar { it.uppercase() }
            originalRequest.newBuilder()
                .header("Authorization", "$tokenType $token")
                .build()
        } else {
            originalRequest
        }

        val response = chain.proceed(requestToProceed)

        // Si una petición autenticada recibe 401 Unauthorized, notificar expiración global de sesión
        if (response.code == 401 && !isAuthEndpoint) {
            val hadAuth = !token.isNullOrBlank() || hasExistingAuthHeader
            if (hadAuth) {
                sessionManager.notifySessionExpired()
            }
        }

        return response
    }
}
