package com.example.cookbook.data.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.cookbook.domain.repository.CookingAlarmRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class CookingTimerAlarmReceiver : BroadcastReceiver() {

    @Inject
    lateinit var cookingAlarmRepository: CookingAlarmRepository

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_COOKING_TIMER_ALARM -> {
                val recipeId = intent.getIntExtra(EXTRA_RECIPE_ID, -1)
                val alarmToken = intent.getLongExtra(EXTRA_ALARM_TOKEN, -1L)
                if (recipeId < 0 || alarmToken <= 0L) return

                val recipeName = intent.getStringExtra(EXTRA_RECIPE_NAME).orEmpty()
                val stepLabel = intent.getStringExtra(EXTRA_STEP_LABEL).orEmpty()

                cookingAlarmRepository.triggerAlarmIfNotFired(
                    recipeId = recipeId,
                    recipeName = recipeName,
                    stepLabel = stepLabel,
                    alarmToken = alarmToken
                )
            }

            Intent.ACTION_BOOT_COMPLETED -> {
                val now = System.currentTimeMillis()
                cookingAlarmRepository.getAllActiveTimers().forEach { timer ->
                    val remainingSeconds = (timer.triggerAtEpochMillis - now) / 1000L
                    if (remainingSeconds <= 0L) {
                        cookingAlarmRepository.triggerAlarmIfNotFired(
                            recipeId = timer.recipeId,
                            recipeName = timer.recipeName,
                            stepLabel = timer.stepLabel,
                            alarmToken = timer.alarmToken
                        )
                    } else {
                        cookingAlarmRepository.scheduleTimerAlarm(
                            recipeId = timer.recipeId,
                            recipeName = timer.recipeName,
                            stepLabel = timer.stepLabel,
                            durationSeconds = remainingSeconds,
                            alarmToken = timer.alarmToken
                        )
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_COOKING_TIMER_ALARM = "com.example.cookbook.ACTION_COOKING_TIMER_ALARM"
        const val EXTRA_RECIPE_ID = "extra_recipe_id"
        const val EXTRA_RECIPE_NAME = "extra_recipe_name"
        const val EXTRA_STEP_LABEL = "extra_step_label"
        const val EXTRA_ALARM_TOKEN = "extra_alarm_token"
    }
}
