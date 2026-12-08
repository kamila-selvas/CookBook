package com.example.cookbook.data.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import com.example.cookbook.MainActivity
import com.example.cookbook.data.hardware.VibratorDataSource
import com.example.cookbook.domain.model.HapticEffect
import com.example.cookbook.domain.repository.ActiveCookingTimer
import com.example.cookbook.domain.repository.CookingAlarmRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CookingAlarmRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val stateStore: CookingTimerStateStore,
    private val notificationHelper: CookingTimerNotificationHelper,
    private val vibratorDataSource: VibratorDataSource
) : CookingAlarmRepository {

    private val appContext = context.applicationContext
    private val alarmManager: AlarmManager?
        get() = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    override fun canScheduleExactAlarms(): Boolean {
        val manager = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    override fun scheduleTimerAlarm(
        recipeId: Int,
        recipeName: String,
        stepLabel: String,
        durationSeconds: Long,
        alarmToken: Long
    ): Long {
        val safeDurationSeconds = durationSeconds.coerceAtLeast(1L)
        val triggerAtMillis = System.currentTimeMillis() + safeDurationSeconds * 1000L

        // Evita alarmas duplicadas cancelando cualquier instancia previa para la receta
        cancelSystemAlarmOnly(recipeId)
        notificationHelper.ensureTimerAlarmChannel()
        notificationHelper.stopAlarmSound()

        val activeTimer = ActiveCookingTimer(
            recipeId = recipeId,
            recipeName = recipeName,
            stepLabel = stepLabel,
            alarmToken = alarmToken,
            totalDurationSeconds = safeDurationSeconds,
            triggerAtEpochMillis = triggerAtMillis
        )
        stateStore.saveActiveTimer(activeTimer)

        scheduleSystemAlarm(
            recipeId = recipeId,
            recipeName = recipeName,
            stepLabel = stepLabel,
            alarmToken = alarmToken,
            triggerAtMillis = triggerAtMillis
        )

        return triggerAtMillis
    }

    override fun cancelTimerAlarm(recipeId: Int) {
        cancelSystemAlarmOnly(recipeId)
        stateStore.cancelActiveTimer(recipeId)
        notificationHelper.stopAlarmSound()
        notificationHelper.cancelTimerNotification(recipeId)
    }

    override fun getActiveTimer(recipeId: Int): ActiveCookingTimer? {
        return stateStore.getActiveTimer(recipeId)
    }

    override fun getAllActiveTimers(): List<ActiveCookingTimer> {
        return stateStore.getAllActiveTimers()
    }

    override fun triggerAlarmIfNotFired(
        recipeId: Int,
        recipeName: String,
        stepLabel: String,
        alarmToken: Long
    ): Boolean {
        if (!stateStore.tryConsumeAlarmToken(recipeId, alarmToken)) {
            return false
        }

        cancelSystemAlarmOnly(recipeId)

        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (ringerMode != AudioManager.RINGER_MODE_SILENT) {
            vibratorDataSource.vibrate(HapticEffect.TIMER_DONE)
        }

        val notificationPosted = notificationHelper.showTimerFinishedNotification(
            recipeId = recipeId,
            recipeName = recipeName,
            stepLabel = stepLabel
        )
        if (!notificationPosted) {
            notificationHelper.playControlledFallbackSound()
        }

        return true
    }

    override fun stopRingingAlarm() {
        notificationHelper.stopAlarmSound()
    }

    private fun scheduleSystemAlarm(
        recipeId: Int,
        recipeName: String,
        stepLabel: String,
        alarmToken: Long,
        triggerAtMillis: Long
    ) {
        val manager = alarmManager ?: return
        val alarmPendingIntent = buildAlarmPendingIntent(
            recipeId = recipeId,
            recipeName = recipeName,
            stepLabel = stepLabel,
            alarmToken = alarmToken,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return

        try {
            if (canScheduleExactAlarms()) {
                val showAppIntent = Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(CookingTimerNotificationHelper.EXTRA_COOKING_RECIPE_ID, recipeId)
                }
                val showPendingIntent = PendingIntent.getActivity(
                    appContext,
                    SHOW_INTENT_REQUEST_BASE + recipeId,
                    showAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                manager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent),
                    alarmPendingIntent
                )
            } else {
                // Alternativa segura si el usuario aún no concede SCHEDULE_EXACT_ALARM en Android 12+
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    alarmPendingIntent
                )
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                alarmPendingIntent
            )
        }
    }

    private fun cancelSystemAlarmOnly(recipeId: Int) {
        val manager = alarmManager ?: return
        val existingPendingIntent = buildAlarmPendingIntent(
            recipeId = recipeId,
            recipeName = "",
            stepLabel = "",
            alarmToken = 0L,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existingPendingIntent != null) {
            manager.cancel(existingPendingIntent)
            existingPendingIntent.cancel()
        }
    }

    private fun buildAlarmPendingIntent(
        recipeId: Int,
        recipeName: String,
        stepLabel: String,
        alarmToken: Long,
        flags: Int
    ): PendingIntent? {
        val intent = Intent(appContext, CookingTimerAlarmReceiver::class.java).apply {
            action = CookingTimerAlarmReceiver.ACTION_COOKING_TIMER_ALARM
            putExtra(CookingTimerAlarmReceiver.EXTRA_RECIPE_ID, recipeId)
            putExtra(CookingTimerAlarmReceiver.EXTRA_RECIPE_NAME, recipeName)
            putExtra(CookingTimerAlarmReceiver.EXTRA_STEP_LABEL, stepLabel)
            putExtra(CookingTimerAlarmReceiver.EXTRA_ALARM_TOKEN, alarmToken)
        }
        return PendingIntent.getBroadcast(
            appContext,
            ALARM_REQUEST_BASE + recipeId,
            intent,
            flags
        )
    }

    companion object {
        private const val ALARM_REQUEST_BASE = 20_000
        private const val SHOW_INTENT_REQUEST_BASE = 30_000
    }
}
