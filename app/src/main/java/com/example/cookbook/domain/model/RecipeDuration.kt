package com.example.cookbook.domain.model

import java.util.Locale

data class RecipeDurationParts(
    val hours: Int,
    val minutes: Int,
    val seconds: Int
)

sealed interface RecipeDurationValidation {
    data class Valid(val totalSeconds: Long?) : RecipeDurationValidation
    data class Invalid(val message: String) : RecipeDurationValidation
}

object RecipeDurationUtils {
    const val MAX_HOURS = 99
    const val MAX_MINUTES = 59
    const val MAX_SECONDS = 59
    const val MAX_COOKING_DURATION_SECONDS: Long =
        MAX_HOURS.toLong() * 3600L + MAX_MINUTES.toLong() * 60L + MAX_SECONDS.toLong()

    fun toTotalSeconds(hours: Int, minutes: Int, seconds: Int): Long {
        require(hours >= 0 && minutes >= 0 && seconds >= 0) {
            "Los valores de tiempo no pueden ser negativos."
        }
        return hours.toLong() * 3600L + minutes.toLong() * 60L + seconds.toLong()
    }

    fun toTotalSeconds(hours: Long, minutes: Long, seconds: Long): Long {
        require(hours >= 0L && minutes >= 0L && seconds >= 0L) {
            "Los valores de tiempo no pueden ser negativos."
        }
        return hours * 3600L + minutes * 60L + seconds
    }

    fun validateAndComputeTotalSeconds(
        hoursText: String,
        minutesText: String,
        secondsText: String
    ): RecipeDurationValidation {
        val hRaw = hoursText.trim()
        val mRaw = minutesText.trim()
        val sRaw = secondsText.trim()

        if (hRaw.isEmpty() && mRaw.isEmpty() && sRaw.isEmpty()) {
            return RecipeDurationValidation.Valid(null)
        }

        val hours = if (hRaw.isEmpty()) 0 else hRaw.toIntOrNull()
            ?: return RecipeDurationValidation.Invalid("Ingresa un número válido para las horas.")
        val minutes = if (mRaw.isEmpty()) 0 else mRaw.toIntOrNull()
            ?: return RecipeDurationValidation.Invalid("Ingresa un número válido para los minutos.")
        val seconds = if (sRaw.isEmpty()) 0 else sRaw.toIntOrNull()
            ?: return RecipeDurationValidation.Invalid("Ingresa un número válido para los segundos.")

        if (hours < 0 || minutes < 0 || seconds < 0) {
            return RecipeDurationValidation.Invalid("El tiempo de preparación no puede contener valores negativos.")
        }
        if (hours > MAX_HOURS) {
            return RecipeDurationValidation.Invalid("Las horas deben estar entre 0 y $MAX_HOURS.")
        }
        if (minutes > MAX_MINUTES) {
            return RecipeDurationValidation.Invalid("Los minutos deben estar entre 0 y $MAX_MINUTES.")
        }
        if (seconds > MAX_SECONDS) {
            return RecipeDurationValidation.Invalid("Los segundos deben estar entre 0 y $MAX_SECONDS.")
        }

        return RecipeDurationValidation.Valid(toTotalSeconds(hours, minutes, seconds))
    }

    fun fromTotalSeconds(totalSeconds: Long): RecipeDurationParts {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = (safe / 3600L).toInt()
        val minutes = ((safe % 3600L) / 60L).toInt()
        val seconds = (safe % 60L).toInt()
        return RecipeDurationParts(hours = hours, minutes = minutes, seconds = seconds)
    }

    fun formatReadable(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        if (safe == 0L) return "0 s"
        val parts = fromTotalSeconds(safe)
        val segments = buildList {
            if (parts.hours > 0) add("${parts.hours} h")
            if (parts.minutes > 0) add("${parts.minutes} min")
            if (parts.seconds > 0) add("${parts.seconds} s")
        }
        return segments.joinToString(" ")
    }

    fun formatTimerDisplay(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val seconds = safe % 60L
        return if (hours > 0L) {
            String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
        }
    }

    fun toBackendMinutes(totalSeconds: Long?): Int? {
        if (totalSeconds == null) return null
        if (totalSeconds <= 0L) return 0
        return if (totalSeconds < 60L) 1 else (totalSeconds / 60L).toInt()
    }
}
