package com.nexus.connect.controller

import android.content.Context
import com.nexus.connect.settings.NEXUS_PREFS
import com.nexus.connect.settings.controllerConfigFromJson
import com.nexus.connect.settings.toJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

class ControllerRepository(context: Context) {
    private val prefs = context.getSharedPreferences(NEXUS_PREFS, Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(load())
    val config: StateFlow<ControllerConfig> = _config

    private fun load(): ControllerConfig {
        val raw = prefs.getString("controller_config", null) ?: return ControllerConfig()
        return try {
            controllerConfigFromJson(JSONObject(raw))
        } catch (_: Exception) {
            ControllerConfig()
        }
    }

    /** Apply a profile or reset without triggering a profile save. */
    fun replace(config: ControllerConfig) {
        _config.value = config
        prefs.edit().putString("controller_config", config.toJson().toString()).apply()
    }

    fun update(transform: (ControllerConfig) -> ControllerConfig) {
        replace(transform(_config.value))
    }
}
