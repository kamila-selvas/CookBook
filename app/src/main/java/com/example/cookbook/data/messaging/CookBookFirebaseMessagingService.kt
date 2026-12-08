package com.example.cookbook.data.messaging

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class CookBookFirebaseMessagingService : FirebaseMessagingService() {

    @Inject
    lateinit var notificationHelper: CookBookNotificationHelper

    @Inject
    lateinit var fcmTokenManager: FcmTokenManager

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "Nuevo token FCM recibido")
        fcmTokenManager.saveToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        val title = message.notification?.title
            ?: message.data["title"]
            ?: message.data["titulo"]
        val body = message.notification?.body
            ?: message.data["body"]
            ?: message.data["message"]
            ?: message.data["mensaje"]

        if (title.isNullOrBlank() && body.isNullOrBlank()) {
            Log.d(TAG, "Mensaje FCM sin título ni contenido; se omite notificación visual.")
            return
        }

        notificationHelper.showNotification(
            title = title.orEmpty(),
            body = body.orEmpty(),
            messageId = message.messageId
        )
    }

    companion object {
        private const val TAG = "CookBookFCM"
    }
}
