package com.example.cookbook.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionManager internal constructor(
    private val sharedPreferences: SharedPreferences
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(createSharedPreferences(context))

    private val _sessionExpiredEvents = MutableSharedFlow<Unit>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val sessionExpiredEvents: Flow<Unit> = _sessionExpiredEvents.asSharedFlow()

    companion object {
        private const val PREFS_NAME = "cookbook_secure_session"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_TOKEN_TYPE = "token_type"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_ROLE = "user_role"

        private fun createSharedPreferences(context: Context): SharedPreferences {
            return try {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()

                EncryptedSharedPreferences.create(
                    context,
                    PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (e: Exception) {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }
        }
    }

    fun saveSession(
        token: String,
        tokenType: String = "bearer",
        email: String? = null,
        name: String? = null,
        role: String? = null,
        userId: Int? = null
    ) {
        sharedPreferences.edit().apply {
            putString(KEY_ACCESS_TOKEN, token)
            putString(KEY_TOKEN_TYPE, tokenType)
            if (userId != null && userId > 0) {
                putInt(KEY_USER_ID, userId)
            } else {
                remove(KEY_USER_ID)
            }
            if (email != null) putString(KEY_USER_EMAIL, email)
            if (name != null) putString(KEY_USER_NAME, name)
            if (role != null) putString(KEY_USER_ROLE, role)
            apply()
        }
    }

    fun getAuthToken(): String? {
        return sharedPreferences.getString(KEY_ACCESS_TOKEN, null)
    }

    fun getTokenType(): String {
        return sharedPreferences.getString(KEY_TOKEN_TYPE, "bearer") ?: "bearer"
    }

    fun getUserId(): Int? {
        if (!sharedPreferences.contains(KEY_USER_ID)) return null
        return sharedPreferences.getInt(KEY_USER_ID, -1).takeIf { it > 0 }
    }

    fun getUserEmail(): String? {
        return sharedPreferences.getString(KEY_USER_EMAIL, null)
    }

    fun getUserName(): String? {
        return sharedPreferences.getString(KEY_USER_NAME, null)
    }

    fun getUserRole(): String? {
        return sharedPreferences.getString(KEY_USER_ROLE, null)
    }

    fun isLoggedIn(): Boolean {
        val token = getAuthToken()
        return !token.isNullOrBlank()
    }

    fun clearSession() {
        sharedPreferences.edit().clear().apply()
    }

    /**
     * Invalida la sesión local de forma segura ante una respuesta HTTP 401 y emite
     * un evento reactivo para redirigir al Login. Si la sesión ya estaba cerrada o
     * el token ya se había eliminado, no reemite para evitar redirecciones duplicadas.
     */
    fun notifySessionExpired(): Boolean {
        synchronized(this) {
            if (isLoggedIn()) {
                clearSession()
                _sessionExpiredEvents.tryEmit(Unit)
                return true
            }
            return false
        }
    }
}
