package com.example.cookbook.data.alarm

import android.content.Context
import android.content.SharedPreferences
import com.example.cookbook.domain.repository.ActiveCookingTimer
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface TimerKeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
    fun getAllKeys(): Set<String>
    fun getLong(key: String, defaultValue: Long): Long
    fun putLong(key: String, value: Long)
}

class SharedPrefsTimerKeyValueStore(
    private val prefs: SharedPreferences
) : TimerKeyValueStore {
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
    override fun getAllKeys(): Set<String> = prefs.all.keys.toSet()
    override fun getLong(key: String, defaultValue: Long): Long = prefs.getLong(key, defaultValue)
    override fun putLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
    }
}

/**
 * Mantiene el estado persistido de temporizadores activos y evita disparos duplicados
 * por carrera entre primer plano y AlarmManager o tras reinicio del proceso.
 */
@Singleton
class CookingTimerStateStore(
    private val store: TimerKeyValueStore
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        SharedPrefsTimerKeyValueStore(
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        )
    )

    private val lock = Any()
    private val gson = Gson()

    fun saveActiveTimer(timer: ActiveCookingTimer) {
        synchronized(lock) {
            store.putString(activeKey(timer.recipeId), gson.toJson(timer))
        }
    }

    fun getActiveTimer(recipeId: Int): ActiveCookingTimer? {
        synchronized(lock) {
            val raw = store.getString(activeKey(recipeId)) ?: return null
            return parseTimer(raw)
        }
    }

    fun getAllActiveTimers(): List<ActiveCookingTimer> {
        synchronized(lock) {
            return store.getAllKeys()
                .filter { it.startsWith(PREFIX_ACTIVE) }
                .mapNotNull { key -> store.getString(key)?.let(::parseTimer) }
        }
    }

    fun cancelActiveTimer(recipeId: Int) {
        synchronized(lock) {
            val existing = getActiveTimer(recipeId)
            if (existing != null) {
                store.putLong(lastHandledKey(recipeId), existing.alarmToken)
            }
            store.remove(activeKey(recipeId))
        }
    }

    /**
     * Marca de forma atómica un token de alarma como disparado.
     * Devuelve true únicamente en la primera ejecución válida para ese token;
     * si fue cancelado o ya se disparó, devuelve false para evitar duplicados.
     */
    fun tryConsumeAlarmToken(recipeId: Int, alarmToken: Long): Boolean {
        synchronized(lock) {
            if (alarmToken <= 0L) return false
            val lastHandled = store.getLong(lastHandledKey(recipeId), -1L)
            if (lastHandled == alarmToken) {
                return false
            }
            val active = getActiveTimer(recipeId)
            if (active != null && active.alarmToken != alarmToken) {
                // Pertenece a una alarma antigua reemplazada por otra más reciente
                return false
            }
            if (active == null && lastHandled > 0L) {
                // La alarma fue cancelada previamente
                return false
            }
            store.putLong(lastHandledKey(recipeId), alarmToken)
            store.remove(activeKey(recipeId))
            return true
        }
    }

    private fun parseTimer(raw: String): ActiveCookingTimer? {
        return try {
            gson.fromJson(raw, ActiveCookingTimer::class.java)
        } catch (_: Exception) {
            null
        }
    }

    private fun activeKey(recipeId: Int): String = "$PREFIX_ACTIVE$recipeId"
    private fun lastHandledKey(recipeId: Int): String = "$PREFIX_LAST_HANDLED$recipeId"

    companion object {
        private const val PREFS_NAME = "cookbook_cooking_timer_prefs"
        private const val PREFIX_ACTIVE = "active_timer_"
        private const val PREFIX_LAST_HANDLED = "last_handled_token_"
    }
}
