package com.nexus.connect.settings

import android.content.Context
import com.nexus.connect.themes.BuiltInThemes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class SettingsRepository(context: Context, defaultThemeId: String = BuiltInThemes.midnightBlue.id) {
    private val prefs = context.getSharedPreferences(NEXUS_PREFS, Context.MODE_PRIVATE)
    private val savedThemePreference = prefs.getString("controller_theme_preference", null)
    private val _controllerThemePreference = MutableStateFlow(savedThemePreference ?: defaultThemeId)
    val controllerThemePreference: StateFlow<String> = _controllerThemePreference

    private val _showGameInfo = MutableStateFlow(prefs.getBoolean("show_game_info", true))
    val showGameInfo: StateFlow<Boolean> = _showGameInfo
    private val _showGameArtBackground = MutableStateFlow(prefs.getBoolean("show_game_art_background", true))
    val showGameArtBackground: StateFlow<Boolean> = _showGameArtBackground
    private val _showGameBoxArt = MutableStateFlow(prefs.getBoolean("show_game_box_art", true))
    val showGameBoxArt: StateFlow<Boolean> = _showGameBoxArt

    init {
        if (savedThemePreference == null) {
            prefs.edit().putString("controller_theme_preference", defaultThemeId).apply()
        }
    }

    fun setControllerThemePreference(value: String) {
        _controllerThemePreference.value = value
        prefs.edit().putString("controller_theme_preference", value).apply()
    }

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
