package com.nexus.connect.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.nexus.connect.themes.BuiltInThemes
import com.nexus.connect.themes.ControllerTheme
import kotlin.math.pow

object NexusLauncherIcon {
    private val iconThemes = listOf(
        "Midnight" to BuiltInThemes.midnightBlue.accent,
        "Carbon" to BuiltInThemes.carbon.accent,
        "Emerald" to BuiltInThemes.emerald.accent,
        "Crimson" to BuiltInThemes.crimson.accent,
        "Violet" to BuiltInThemes.violet.accent,
        "Amber" to BuiltInThemes.amber.accent,
        "Rgb" to BuiltInThemes.nexusRgb.accent
    )

    fun update(context: Context, theme: ControllerTheme) {
        val selected = iconThemes.minBy { (_, color) -> colorDistance(theme.accent, color) }.first
        val preferences = context.getSharedPreferences("launcher_icon", Context.MODE_PRIVATE)
        if (preferences.getString("theme", null) == selected) return

        val packageManager = context.packageManager
        for ((name) in iconThemes) {
            val component = ComponentName(context, "${context.packageName}.Launcher$name")
            packageManager.setComponentEnabledSetting(
                component,
                if (name == selected) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        preferences.edit().putString("theme", selected).apply()
    }

    private fun colorDistance(first: Long, second: Long): Double {
        val red = ((first shr 16) and 0xFF) - ((second shr 16) and 0xFF)
        val green = ((first shr 8) and 0xFF) - ((second shr 8) and 0xFF)
        val blue = (first and 0xFF) - (second and 0xFF)
        return red.toDouble().pow(2) + green.toDouble().pow(2) + blue.toDouble().pow(2)
    }
}
