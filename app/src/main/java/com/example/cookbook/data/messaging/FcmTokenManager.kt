package com.example.cookbook.data.messaging

import android.content.Context
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FcmTokenManager @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _tokenFlow = MutableStateFlow(prefs.getString(KEY_FCM_TOKEN, null))
    val tokenFlow: StateFlow<String?> = _tokenFlow.asStateFlow()

    fun saveToken(token: String) {
        if (token.isBlank()) return
        prefs.edit().putString(KEY_FCM_TOKEN, token).apply()
        _tokenFlow.value = token
        Log.d(TAG, "FCM token guardado/actualizado: $token")
    }

    fun getSavedToken(): String? {
        return prefs.getString(KEY_FCM_TOKEN, null)
    }

    fun fetchCurrentToken(onTokenReady: ((String) -> Unit)? = null) {
        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (!task.isSuccessful) {
                    Log.w(TAG, "No se pudo obtener el token FCM", task.exception)
                    return@addOnCompleteListener
                }
                val token = task.result
                if (!token.isNullOrBlank()) {
                    saveToken(token)
                    onTokenReady?.invoke(token)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseMessaging no inicializado o error al consultar token", e)
        }
    }

    companion object {
        private const val TAG = "CookBookFCM"
        private const val PREFS_NAME = "cookbook_fcm_prefs"
        private const val KEY_FCM_TOKEN = "fcm_token"
    }
}
