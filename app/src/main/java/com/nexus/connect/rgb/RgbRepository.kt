package com.nexus.connect.rgb

import android.content.Context
import com.nexus.connect.settings.NEXUS_PREFS
import com.nexus.connect.settings.rgbSettingsFromJson
import com.nexus.connect.settings.toJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

class RgbRepository(context: Context) {
    private val prefs = context.getSharedPreferences(NEXUS_PREFS, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<RgbSettings> = _settings

    private fun load(): RgbSettings {
        val raw = prefs.getString("rgb_settings", null) ?: return RgbSettings()
        return try {
            rgbSettingsFromJson(JSONObject(raw))
        } catch (_: Exception) {
            RgbSettings()
        }
    }

    fun replace(settings: RgbSettings) {
        _settings.value = settings
        prefs.edit().putString("rgb_settings", settings.toJson().toString()).apply()
    }

    fun update(transform: (RgbSettings) -> RgbSettings) {
        replace(transform(_settings.value))
    }
}
