package com.packlist.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** JSON-backed store. The data is small, so one SharedPreferences entry is plenty. */
class Store private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("packlist", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppState> = _state.asStateFlow()

    private fun load(): AppState {
        val saved = prefs.getString("state", null) ?: return StarterPacks.state()
        return StateJson.read(saved) ?: run {
            // Keep the unreadable copy rather than overwriting it with the starter packs.
            prefs.edit().putString("state_unreadable", saved).apply()
            StarterPacks.state()
        }
    }

    @Synchronized
    fun update(change: (AppState) -> AppState) {
        val next = change(_state.value)
        _state.value = next
        prefs.edit().putString("state", StateJson.write(next)).apply()
    }

    companion object {
        @Volatile private var instance: Store? = null
        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext).also { instance = it }
        }
    }
}
