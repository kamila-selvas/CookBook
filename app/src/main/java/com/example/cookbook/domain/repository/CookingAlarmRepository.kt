package com.example.cookbook.domain.repository

data class ActiveCookingTimer(
    val recipeId: Int,
    val recipeName: String,
    val stepLabel: String,
    val alarmToken: Long,
    val totalDurationSeconds: Long,
    val triggerAtEpochMillis: Long
)

interface CookingAlarmRepository {
    fun canScheduleExactAlarms(): Boolean

    fun scheduleTimerAlarm(
        recipeId: Int,
        recipeName: String,
        stepLabel: String,
        durationSeconds: Long,
        alarmToken: Long
    ): Long

    fun cancelTimerAlarm(recipeId: Int)

    fun getActiveTimer(recipeId: Int): ActiveCookingTimer?

    fun getAllActiveTimers(): List<ActiveCookingTimer>

    fun triggerAlarmIfNotFired(
        recipeId: Int,
        recipeName: String,
        stepLabel: String,
        alarmToken: Long
    ): Boolean

    fun stopRingingAlarm()
}
