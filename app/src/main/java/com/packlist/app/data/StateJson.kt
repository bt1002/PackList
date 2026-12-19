package com.packlist.app.data

import com.google.gson.Gson
import com.google.gson.JsonParser

object StateJson {
    private val gson = Gson()

    fun write(state: AppState): String = gson.toJson(state)

    /** Returns null when the text isn't PackList data, so a bad file can't wipe anything. */
    fun read(json: String): AppState? = runCatching {
        val root = JsonParser.parseString(json).asJsonObject
        if (!root.has("packs") || !root.has("trips")) return null
        val state = gson.fromJson(root, AppState::class.java)
        // Gson ignores Kotlin null-safety; walking every field here rejects damaged files up front.
        state.packs.forEach { p ->
            check(p.id.isNotEmpty()); p.name.length; p.tags.forEach { it.length }
            p.items.forEach { it.id.length + it.name.length + it.category.length }
        }
        state.trips.forEach { t ->
            check(t.id.isNotEmpty()); t.name.length; t.packIds.size; t.skipped.forEach { it.length }; t.tags.forEach { it.length }
            t.items.forEach { it.id.length + it.name.length + it.category.length }
        }
        (state.multipliers + state.trips.mapNotNull { it.washer }).forEach { check(it.id.length + it.name.length > 0 && it.percent in 5..200) }
        state.tags.forEach { it.length }
        state
    }.getOrNull()
}
