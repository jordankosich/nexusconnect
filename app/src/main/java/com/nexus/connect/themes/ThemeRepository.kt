package com.nexus.connect.themes

import android.content.Context
import com.nexus.connect.settings.NEXUS_PREFS
import com.nexus.connect.settings.controllerThemeFromJson
import com.nexus.connect.settings.toJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

class ThemeRepository(context: Context) {
    private val prefs = context.getSharedPreferences(NEXUS_PREFS, Context.MODE_PRIVATE)
    private val custom = mutableListOf<ControllerTheme>()
    private val _themes = MutableStateFlow<List<ControllerTheme>>(BuiltInThemes.all)
    val themes: StateFlow<List<ControllerTheme>> = _themes

    init {
        load()
    }

    private fun load() {
        custom.clear()
        val raw = prefs.getString("custom_themes", null)
        if (!raw.isNullOrBlank()) {
            try {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val theme = controllerThemeFromJson(obj)
                    if (theme.id.startsWith("custom_")) custom.add(theme)
                }
            } catch (_: Exception) {
                custom.clear()
            }
        }
        publish()
    }

    private fun publish() {
        _themes.value = BuiltInThemes.all + custom.toList()
    }

    fun getTheme(id: String?): ControllerTheme = _themes.value.firstOrNull { it.id == id } ?: BuiltInThemes.xbox

    fun upsertCustom(theme: ControllerTheme): ControllerTheme {
        val fixed = theme.copy(id = if (theme.id.startsWith("custom_")) theme.id else "custom_${System.currentTimeMillis()}", builtIn = false, name = theme.name.take(32).ifBlank { "Custom Theme" })
        val index = custom.indexOfFirst { it.id == fixed.id }
        if (index >= 0) custom[index] = fixed else custom.add(fixed)
        persist()
        publish()
        return fixed
    }

    fun deleteCustom(id: String): Boolean {
        val removed = custom.removeAll { it.id == id }
        if (removed) {
            persist()
            publish()
        }
        return removed
    }

    private fun persist() {
        val array = JSONArray()
        for (theme in custom) array.put(theme.toJson())
        prefs.edit().putString("custom_themes", array.toString()).apply()
    }
}
