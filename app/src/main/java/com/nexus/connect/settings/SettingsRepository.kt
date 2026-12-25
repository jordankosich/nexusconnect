package com.nexus.connect.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences(NEXUS_PREFS, Context.MODE_PRIVATE)
    private val _showGameInfo = MutableStateFlow(prefs.getBoolean("show_game_info", true))
    val showGameInfo: StateFlow<Boolean> = _showGameInfo

    fun setShowGameInfo(value: Boolean) {
        _showGameInfo.value = value
        prefs.edit().putBoolean("show_game_info", value).apply()
    }
}
