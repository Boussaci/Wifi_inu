package com.boussaci.appwifi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Historique des tests, sauvegardé sur le téléphone (les 30 derniers résultats).
 */
class HistoryStore(context: Context) {

    private val prefs = context.getSharedPreferences("history", Context.MODE_PRIVATE)

    fun add(entry: JSONObject) {
        val list = load()
        list.put(0, entry)
        while (list.length() > MAX_ENTRIES) list.remove(list.length() - 1)
        prefs.edit().putString(KEY, list.toString()).apply()
    }

    fun recent(): List<JSONObject> {
        val list = load()
        return (0 until list.length()).map { list.getJSONObject(it) }
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    private fun load(): JSONArray = try {
        JSONArray(prefs.getString(KEY, "[]") ?: "[]")
    } catch (_: Exception) {
        JSONArray()
    }

    private companion object {
        const val KEY = "entries"
        const val MAX_ENTRIES = 30
    }
}
