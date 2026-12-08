package com.example.cookbook.data.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.cookbook.MainActivity
import com.example.cookbook.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Administra el canal exclusivo de alarma del Modo Cocina y la reproducción controlada
 * de sonido de respaldo cuando no es posible mostrar la notificación del sistema.
 *
 * Se utiliza un canal nuevo (`cookbook_cooking_timer_alarm_v1`) independiente del canal
 * de FCM para garantizar sonido de alarma e importancia alta sin depender de canales previos.
 */
@Singleton
class CookingTimerNotificationHelper @Inject constructor(
    @ApplicationContext context: Context
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioLock = Any()
    private var activeRingtone: Ringtone? = null
    private val stopSoundRunnable = Runnable { stopAlarmSound() }

    fun ensureTimerAlarmChannel() {
        val notificationManager =
            appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (notificationManager.getNotificationChannel(TIMER_CHANNEL_ID) != null) return

        val soundUri = resolveAlarmSoundUri()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            TIMER_CHANNEL_ID,
            TIMER_CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = TIMER_CHANNEL_DESCRIPTION
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 300L, 150L, 300L, 150L, 400L)
            if (soundUri != null) {
                setSound(soundUri, audioAttributes)
            }
        }
        notificationManager.createNotificationChannel(channel)
    }

    /**
     * Publica la notificación local de finalización con el nombre de la receta y el paso.
     * Devuelve `true` si la notificación (con el sonido del canal) fue entregada al sistema,
     * o `false` si falta permiso o la publicación fue bloqueada.
     */
    fun showTimerFinishedNotification(
        recipeId: Int,
        recipeName: String,
        stepLabel: String
    ): Boolean {
        if (!hasNotificationPermission()) {
            return false
        }

        ensureTimerAlarmChannel()

        val safeRecipeName = recipeName.ifBlank { "Tu receta" }
        val safeStepLabel = stepLabel.ifBlank { "Paso de preparación" }
        val contentText = "$safeStepLabel · ¡Listo para continuar!"

        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_COOKING_RECIPE_ID, recipeId)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            NOTIFICATION_BASE_ID + recipeId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = resolveAlarmSoundUri()
        val notification = NotificationCompat.Builder(appContext, TIMER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("¡Tiempo finalizado! $safeRecipeName")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .apply {
                if (soundUri != null) {
                    setSound(soundUri)
                }
            }
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(
                NOTIFICATION_TAG,
                NOTIFICATION_BASE_ID + recipeId,
                notification
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun playControlledFallbackSound() {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        val notificationVolume = audioManager?.getStreamVolume(AudioManager.STREAM_NOTIFICATION) ?: 1
        if (ringerMode != AudioManager.RINGER_MODE_NORMAL || notificationVolume <= 0) {
            return
        }

        val soundUri = resolveAlarmSoundUri() ?: return
        synchronized(audioLock) {
            stopAlarmSoundLocked()
            try {
                val ringtone = RingtoneManager.getRingtone(appContext, soundUri) ?: return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone.isLooping = false
                }
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                activeRingtone = ringtone
                ringtone.play()
                mainHandler.removeCallbacks(stopSoundRunnable)
                mainHandler.postDelayed(stopSoundRunnable, MAX_FALLBACK_SOUND_DURATION_MS)
            } catch (_: Exception) {
                activeRingtone = null
            }
        }
    }

    fun stopAlarmSound() {
        synchronized(audioLock) {
            stopAlarmSoundLocked()
        }
    }

    fun cancelTimerNotification(recipeId: Int) {
        try {
            NotificationManagerCompat.from(appContext).cancel(
                NOTIFICATION_TAG,
                NOTIFICATION_BASE_ID + recipeId
            )
        } catch (_: Exception) {
            // Ignora si no hay permiso o el servicio no está disponible
        }
    }

    private fun stopAlarmSoundLocked() {
        mainHandler.removeCallbacks(stopSoundRunnable)
        try {
            if (activeRingtone?.isPlaying == true) {
                activeRingtone?.stop()
            }
        } catch (_: Exception) {
            // Seguro ante dispositivos que lanzan al detener ringtone
        } finally {
            activeRingtone = null
        }
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun resolveAlarmSoundUri(): Uri? {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }

    companion object {
        const val TIMER_CHANNEL_ID = "cookbook_cooking_timer_alarm_v1"
        const val TIMER_CHANNEL_NAME = "Alarma de Modo Cocina"
        const val TIMER_CHANNEL_DESCRIPTION = "Alertas sonoras y notificaciones cuando finaliza el temporizador de cocina"
        const val EXTRA_COOKING_RECIPE_ID = "extra_cooking_recipe_id"
        private const val NOTIFICATION_TAG = "cookbook_cooking_timer"
        private const val NOTIFICATION_BASE_ID = 7000
        private const val MAX_FALLBACK_SOUND_DURATION_MS = 4500L
    }
}
