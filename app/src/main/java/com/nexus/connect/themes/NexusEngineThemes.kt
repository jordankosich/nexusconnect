package com.nexus.connect.themes

import androidx.compose.ui.graphics.Color

/**
 * NEXUS Engine theme palette for the mobile app.
 *
 * Each built-in theme mirrors the desktop NEXUS Engine color variables from
 * `ui/style.css` so the controller feels like part of the same product. Two
 * additional universal themes (dark / light) are included per the update
 * request.
 */
data class NexusEngineTheme(
    val id: String,
    val name: String,
    val builtIn: Boolean,
    /** Controller / canvas background (top gradient stop) */
    val backgroundTop: Long,
    /** Controller / canvas background (bottom gradient stop) */
    val backgroundBottom: Long,
    /** Surface behind buttons / panels */
    val panel: Long,
    /** Primary accent used for pressed states, outlines, RGB glow */
    val accent: Long,
    /** Secondary accent */
    val accentSecondary: Long,
    /** Face button south (A / Cross / B) */
    val faceSouth: Long,
    /** Face button east (B / Circle / A) */
    val faceEast: Long,
    /** Face button west (X / Square / Y) */
    val faceWest: Long,
    /** Face button north (Y / Triangle / X) */
    val faceNorth: Long,
    /** D-pad color */
    val dpadColor: Long,
    /** Stick base ring */
    val stickBase: Long,
    /** Stick knob */
    val stickKnob: Long,
    /** Primary text / labels */
    val textColor: Long,
    /** Muted secondary text */
    val mutedColor: Long,
    /** Outline / border color */
    val outlineColor: Long,
    val buttonShape: ButtonShape = ButtonShape.CIRCLE,
    val buttonSizeScale: Float = 1f,
    val backgroundOpacity: Float = 1f,
    val buttonOpacity: Float = 0.96f,
    val glow: Boolean = true,
    val rgbLighting: Boolean = true
) {
    fun toColor(key: String): Color {
        return when (key) {
            "bgTop" -> Color(backgroundTop)
            "bgBottom" -> Color(backgroundBottom)
            "panel" -> Color(panel)
            "accent" -> Color(accent)
            "accentSecondary" -> Color(accentSecondary)
            "south" -> Color(faceSouth)
            "east" -> Color(faceEast)
            "west" -> Color(faceWest)
            "north" -> Color(faceNorth)
            "dpad" -> Color(dpadColor)
            "stickBase" -> Color(stickBase)
            "stickKnob" -> Color(stickKnob)
            "text" -> Color(textColor)
            "muted" -> Color(mutedColor)
            "outline" -> Color(outlineColor)
            else -> Color(0xFF0B101C)
        }
    }
}

object NexusEngineThemes {
    /** Midnight blue — matches desktop NEXUS Engine default. */
    val midnightBlue = NexusEngineTheme(
        id = "nexus-midnight-blue", name = "Midnight Blue", builtIn = true,
        backgroundTop = 0xFF070B14, backgroundBottom = 0xFF0A1222, panel = 0xFF0D1627,
        accent = 0xFF3B82F6, accentSecondary = 0xFF73B4FF,
        faceSouth = 0xFF3B82F6, faceEast = 0xFF73B4FF, faceWest = 0xFF3B82F6, faceNorth = 0xFF3B82F6,
        dpadColor = 0xFF3B82F6, stickBase = 0xFF111E33, stickKnob = 0xFF3B82F6,
        textColor = 0xFFEAF1FF, mutedColor = 0xFF8B9BB6, outlineColor = 0xFF1E2B43,
        glow = true
    )

    /** Carbon — neutral dark gray. */
    val carbon = NexusEngineTheme(
        id = "nexus-carbon", name = "Carbon", builtIn = true,
        backgroundTop = 0xFF0A0A0C, backgroundBottom = 0xFF0F0F13, panel = 0xFF15151B,
        accent = 0xFFD8D8E0, accentSecondary = 0xFFFFFFFF,
        faceSouth = 0xFFD8D8E0, faceEast = 0xFFFFFFFF, faceWest = 0xFFD8D8E0, faceNorth = 0xFFD8D8E0,
        dpadColor = 0xFFD8D8E0, stickBase = 0xFF15151B, stickKnob = 0xFFD8D8E0,
        textColor = 0xFFF1F1F4, mutedColor = 0xFF9B9BAA, outlineColor = 0xFF2A2A35,
        glow = true
    )

    /** Emerald — dark green. */
    val emerald = NexusEngineTheme(
        id = "nexus-emerald", name = "Emerald", builtIn = true,
        backgroundTop = 0xFF05120C, backgroundBottom = 0xFF071810, panel = 0xFF0B1F16,
        accent = 0xFF22C55E, accentSecondary = 0xFF6EE7A8,
        faceSouth = 0xFF22C55E, faceEast = 0xFF6EE7A8, faceWest = 0xFF22C55E, faceNorth = 0xFF22C55E,
        dpadColor = 0xFF22C55E, stickBase = 0xFF0B1F16, stickKnob = 0xFF22C55E,
        textColor = 0xFFEAFFF4, mutedColor = 0xFF8FB8A3, outlineColor = 0xFF1D4030,
        glow = true
    )

    /** Crimson — dark red. */
    val crimson = NexusEngineTheme(
        id = "nexus-crimson", name = "Crimson", builtIn = true,
        backgroundTop = 0xFF140607, backgroundBottom = 0xFF190809, panel = 0xFF221012,
        accent = 0xFFEF4444, accentSecondary = 0xFFFF8A8A,
        faceSouth = 0xFFEF4444, faceEast = 0xFFFF8A8A, faceWest = 0xFFEF4444, faceNorth = 0xFFEF4444,
        dpadColor = 0xFFEF4444, stickBase = 0xFF221012, stickKnob = 0xFFEF4444,
        textColor = 0xFFFFEAEE, mutedColor = 0xFFB98B95, outlineColor = 0xFF46222A,
        glow = true
    )

    /** Violet — dark purple. */
    val violet = NexusEngineTheme(
        id = "nexus-violet", name = "Violet", builtIn = true,
        backgroundTop = 0xFF0B0714, backgroundBottom = 0xFF100A1C, panel = 0xFF171028,
        accent = 0xFF8B5CF6, accentSecondary = 0xFFB794FF,
        faceSouth = 0xFF8B5CF6, faceEast = 0xFFB794FF, faceWest = 0xFF8B5CF6, faceNorth = 0xFF8B5CF6,
        dpadColor = 0xFF8B5CF6, stickBase = 0xFF171028, stickKnob = 0xFF8B5CF6,
        textColor = 0xFFF0EAFF, mutedColor = 0xFFA08BBD, outlineColor = 0xFF33254F,
        glow = true
    )

    /** Amber — dark gold. */
    val amber = NexusEngineTheme(
        id = "nexus-amber", name = "Amber", builtIn = true,
        backgroundTop = 0xFF120D05, backgroundBottom = 0xFF171008, panel = 0xFF21180B,
        accent = 0xFFF59E0B, accentSecondary = 0xFFFFCE6B,
        faceSouth = 0xFFF59E0B, faceEast = 0xFFFFCE6B, faceWest = 0xFFF59E0B, faceNorth = 0xFFF59E0B,
        dpadColor = 0xFFF59E0B, stickBase = 0xFF21180B, stickKnob = 0xFFF59E0B,
        textColor = 0xFFFFF6E6, mutedColor = 0xFFBDA57E, outlineColor = 0xFF453616,
        glow = true
    )

    /** NEXUS RGB — animated electric cyan/magenta. */
    val nexusRgb = NexusEngineTheme(
        id = "nexus-rgb", name = "NEXUS RGB", builtIn = true,
        backgroundTop = 0xFF03040A, backgroundBottom = 0xFF0A0718, panel = 0xFF0E1122,
        accent = 0xFF43C8FF, accentSecondary = 0xFFFF3DF2,
        faceSouth = 0xFF43C8FF, faceEast = 0xFFFF3DF2, faceWest = 0xFF9B6BFF, faceNorth = 0xFFC8FF4D,
        dpadColor = 0xFF43C8FF, stickBase = 0xFF10152B, stickKnob = 0xFF43C8FF,
        textColor = 0xFFF2FBFF, mutedColor = 0xFFAAA2C6, outlineColor = 0xFF352052,
        glow = true, rgbLighting = true
    )

    /** Dark — universal dark theme. */
    val dark = NexusEngineTheme(
        id = "nexus-dark", name = "Dark", builtIn = true,
        backgroundTop = 0xFF121212, backgroundBottom = 0xFF1E1E1E, panel = 0xFF1F1F1F,
        accent = 0xFFBB86FC, accentSecondary = 0xFF03DAC6,
        faceSouth = 0xFFBB86FC, faceEast = 0xFF03DAC6, faceWest = 0xFFBB86FC, faceNorth = 0xFFBB86FC,
        dpadColor = 0xFFBB86FC, stickBase = 0xFF1F1F1F, stickKnob = 0xFFBB86FC,
        textColor = 0xFFFFFFFF, mutedColor = 0xFFB0B0B0, outlineColor = 0xFF333333,
        glow = false
    )

    /** Light — universal light theme. */
    val light = NexusEngineTheme(
        id = "nexus-light", name = "Light", builtIn = true,
        backgroundTop = 0xFFFFFFFF, backgroundBottom = 0xFFF5F5F5, panel = 0xFFEEEEEE,
        accent = 0xFF6200EE, accentSecondary = 0xFF3700B3,
        faceSouth = 0xFF6200EE, faceEast = 0xFF3700B3, faceWest = 0xFF6200EE, faceNorth = 0xFF6200EE,
        dpadColor = 0xFF6200EE, stickBase = 0xFFEEEEEE, stickKnob = 0xFF6200EE,
        textColor = 0xFF000000, mutedColor = 0xFF666666, outlineColor = 0xFFBDBDBD,
        glow = false
    )

    val all: List<NexusEngineTheme> =
        listOf(midnightBlue, carbon, emerald, crimson, violet, amber, nexusRgb, dark, light)

    fun byId(id: String?): NexusEngineTheme =
        all.firstOrNull { it.id == id } ?: midnightBlue

    fun byName(name: String?): NexusEngineTheme =
        all.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: midnightBlue
}
