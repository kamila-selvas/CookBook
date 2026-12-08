package com.example.cookbook.data.messaging

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.cookbook.MainActivity
import com.example.cookbook.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CookBookNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val recentMessageIds = LinkedHashSet<String>()
    private val fallbackNotificationId = AtomicInteger(1000)

    fun createNotificationChannel() {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val existing = notificationManager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = CHANNEL_DESCRIPTION
            enableVibration(true)
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun showNotification(
        title: String,
        body: String,
        messageId: String? = null
    ) {
        if (title.isBlank() && body.isBlank()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        if (!registerMessageIfNew(messageId)) {
            return
        }

        createNotificationChannel()

        val notificationId = messageId?.hashCode() ?: fallbackNotificationId.incrementAndGet()

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_FROM_NOTIFICATION, true)
            if (!messageId.isNullOrBlank()) {
                putExtra(EXTRA_MESSAGE_ID, messageId)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val resolvedTitle = title.ifBlank { DEFAULT_TITLE }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(resolvedTitle)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_TAG, notificationId, notification)
        } catch (_: SecurityException) {
            // Permiso de notificaciones revocado en tiempo de ejecución
        }
    }

    internal fun registerMessageIfNew(messageId: String?): Boolean {
        if (messageId.isNullOrBlank()) return true
        synchronized(recentMessageIds) {
            if (recentMessageIds.contains(messageId)) {
                return false
            }
            if (recentMessageIds.size >= MAX_TRACKED_MESSAGE_IDS) {
                val oldest = recentMessageIds.iterator().next()
                recentMessageIds.remove(oldest)
            }
            recentMessageIds.add(messageId)
            return true
        }
    }

    companion object {
        const val CHANNEL_ID = "cookbook_notifications_channel"
        const val CHANNEL_NAME = "Notificaciones de CookBook"
        const val CHANNEL_DESCRIPTION = "Avisos de recetas, novedades y notificaciones de CookBook"
        const val EXTRA_FROM_NOTIFICATION = "extra_from_notification"
        const val EXTRA_MESSAGE_ID = "extra_message_id"
        private const val NOTIFICATION_TAG = "cookbook_fcm"
        private const val DEFAULT_TITLE = "CookBook"
        private const val MAX_TRACKED_MESSAGE_IDS = 50
    }
}
