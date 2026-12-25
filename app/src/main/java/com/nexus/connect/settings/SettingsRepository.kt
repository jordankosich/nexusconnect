package com.nexus.connect.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences(NEXUS_PREFS, Context.MODE_PRIVATE)
    private val _showGameInfo = MutableStateFlow(prefs.getBoolean("show_game_info", true))
    val showGameInfo: StateFlow<Boolean> = _showGameInfo
    private val _showGameArtBackground = MutableStateFlow(prefs.getBoolean("show_game_art_background", true))
    val showGameArtBackground: StateFlow<Boolean> = _showGameArtBackground
    private val _showGameBoxArt = MutableStateFlow(prefs.getBoolean("show_game_box_art", true))
    val showGameBoxArt: StateFlow<Boolean> = _showGameBoxArt

    fun setShowGameInfo(value: Boolean) {
        _showGameInfo.value = value
        prefs.edit().putBoolean("show_game_info", value).apply()
    }

    fun setShowGameArtBackground(value: Boolean) {
        _showGameArtBackground.value = value
        prefs.edit().putBoolean("show_game_art_background", value).apply()
    }

    fun setShowGameBoxArt(value: Boolean) {
        _showGameBoxArt.value = value
        prefs.edit().putBoolean("show_game_box_art", value).apply()
    }
}
