package com.nexus.connect.themes

enum class ButtonShape(val key: String, val displayName: String) {
    CIRCLE("circle", "Circle"),
    ROUNDED_SQUARE("rounded_square", "Rounded square");

    companion object {
        fun fromKey(key: String?): ButtonShape = entries.firstOrNull { it.key == key } ?: CIRCLE
    }
}

/**
 * A complete visual controller style. Built-ins are immutable; the editor
 * always works on a custom copy with a "custom_" id.
 */
data class ControllerTheme(
    val id: String,
    val name: String,
    val builtIn: Boolean,
    val backgroundTop: Long,
    val backgroundBottom: Long,
    val panel: Long,
    val accent: Long,
    val accentSecondary: Long,
    val faceSouth: Long,
    val faceEast: Long,
    val faceWest: Long,
    val faceNorth: Long,
    val dpadColor: Long,
    val stickBase: Long,
    val stickKnob: Long,
    val textColor: Long,
    val mutedColor: Long = 0xFF9B9BAA,
    val outlineColor: Long = 0xFF2A2A35,
    val buttonShape: ButtonShape = ButtonShape.CIRCLE,
    val buttonSizeScale: Float = 1f,
    val backgroundOpacity: Float = 1f,
    val buttonOpacity: Float = 0.96f,
    val glow: Boolean = true,
    val rgbLighting: Boolean = true
)

object BuiltInThemes {
    /** Midnight blue — matches desktop NEXUS Engine default. */
    val midnightBlue = ControllerTheme(
        id = "nexus-midnight-blue", name = "Midnight Blue", builtIn = true,
        backgroundTop = 0xFF070B14, backgroundBottom = 0xFF0A1222, panel = 0xFF0D1627,
        accent = 0xFF3B82F6, accentSecondary = 0xFF73B4FF,
        faceSouth = 0xFF3B82F6, faceEast = 0xFF73B4FF, faceWest = 0xFF3B82F6, faceNorth = 0xFF3B82F6,
        dpadColor = 0xFF3B82F6, stickBase = 0xFF111E33, stickKnob = 0xFF3B82F6, textColor = 0xFFEAF1FF,
        buttonShape = ButtonShape.CIRCLE, glow = true
    )

    /** Carbon — neutral dark gray. */
    val carbon = ControllerTheme(
        id = "nexus-carbon", name = "Carbon", builtIn = true,
        backgroundTop = 0xFF0A0A0C, backgroundBottom = 0xFF0F0F13, panel = 0xFF15151B,
        accent = 0xFFD8D8E0, accentSecondary = 0xFFFFFFFF,
        faceSouth = 0xFFD8D8E0, faceEast = 0xFFFFFFFF, faceWest = 0xFFD8D8E0, faceNorth = 0xFFD8D8E0,
        dpadColor = 0xFFD8D8E0, stickBase = 0xFF15151B, stickKnob = 0xFFD8D8E0, textColor = 0xFFF1F1F4,
        buttonShape = ButtonShape.CIRCLE, glow = true
    )

    /** Emerald — dark green. */
    val emerald = ControllerTheme(
        id = "nexus-emerald", name = "Emerald", builtIn = true,
        backgroundTop = 0xFF05120C, backgroundBottom = 0xFF071810, panel = 0xFF0B1F16,
        accent = 0xFF22C55E, accentSecondary = 0xFF6EE7A8,
        faceSouth = 0xFF22C55E, faceEast = 0xFF6EE7A8, faceWest = 0xFF22C55E, faceNorth = 0xFF22C55E,
        dpadColor = 0xFF22C55E, stickBase = 0xFF0B1F16, stickKnob = 0xFF22C55E, textColor = 0xFFEAFFF4,
        buttonShape = ButtonShape.CIRCLE, glow = true
    )

    /** Crimson — dark red. */
    val crimson = ControllerTheme(
        id = "nexus-crimson", name = "Crimson", builtIn = true,
        backgroundTop = 0xFF140607, backgroundBottom = 0xFF190809, panel = 0xFF221012,
        accent = 0xFFEF4444, accentSecondary = 0xFFFF8A8A,
        faceSouth = 0xFFEF4444, faceEast = 0xFFFF8A8A, faceWest = 0xFFEF4444, faceNorth = 0xFFEF4444,
        dpadColor = 0xFFEF4444, stickBase = 0xFF221012, stickKnob = 0xFFEF4444, textColor = 0xFFFFEAEE,
        buttonShape = ButtonShape.CIRCLE, glow = true
    )

    /** Violet — dark purple. */
    val violet = ControllerTheme(
        id = "nexus-violet", name = "Violet", builtIn = true,
        backgroundTop = 0xFF0B0714, backgroundBottom = 0xFF100A1C, panel = 0xFF171028,
        accent = 0xFF8B5CF6, accentSecondary = 0xFFB794FF,
        faceSouth = 0xFF8B5CF6, faceEast = 0xFFB794FF, faceWest = 0xFF8B5CF6, faceNorth = 0xFF8B5CF6,
        dpadColor = 0xFF8B5CF6, stickBase = 0xFF171028, stickKnob = 0xFF8B5CF6, textColor = 0xFFF0EAFF,
        buttonShape = ButtonShape.CIRCLE, glow = true
    )

    /** Amber — dark gold. */
    val amber = ControllerTheme(
        id = "nexus-amber", name = "Amber", builtIn = true,
        backgroundTop = 0xFF120D05, backgroundBottom = 0xFF171008, panel = 0xFF21180B,
        accent = 0xFFF59E0B, accentSecondary = 0xFFFFCE6B,
        faceSouth = 0xFFF59E0B, faceEast = 0xFFFFCE6B, faceWest = 0xFFF59E0B, faceNorth = 0xFFF59E0B,
        dpadColor = 0xFFF59E0B, stickBase = 0xFF21180B, stickKnob = 0xFFF59E0B, textColor = 0xFFFFF6E6,
        buttonShape = ButtonShape.CIRCLE, glow = true
    )

    /** NEXUS RGB — animated electric cyan/magenta. */
    val nexusRgb = ControllerTheme(
        id = "nexus_rgb", name = "NEXUS RGB", builtIn = true,
        backgroundTop = 0xFF03040A, backgroundBottom = 0xFF0A0718, panel = 0xFF0E1122,
        accent = 0xFF43C8FF, accentSecondary = 0xFFFF3DF2,
        faceSouth = 0xFF43C8FF, faceEast = 0xFFFF3DF2, faceWest = 0xFF9B6BFF, faceNorth = 0xFFC8FF4D,
        dpadColor = 0xFF43C8FF, stickBase = 0xFF10152B, stickKnob = 0xFF43C8FF, textColor = 0xFFF2FBFF,
        buttonShape = ButtonShape.CIRCLE, glow = true, rgbLighting = true
    )

    /** Dark — universal dark theme. */
    val dark = ControllerTheme(
        id = "nexus-dark", name = "Dark", builtIn = true,
        backgroundTop = 0xFF121212, backgroundBottom = 0xFF1E1E1E, panel = 0xFF1F1F1F,
        accent = 0xFFBB86FC, accentSecondary = 0xFF03DAC6,
        faceSouth = 0xFFBB86FC, faceEast = 0xFF03DAC6, faceWest = 0xFFBB86FC, faceNorth = 0xFFBB86FC,
        dpadColor = 0xFFBB86FC, stickBase = 0xFF1F1F1F, stickKnob = 0xFFBB86FC, textColor = 0xFFFFFFFF,
        buttonShape = ButtonShape.CIRCLE, glow = false
    )

    /** Light — universal light theme. */
    val light = ControllerTheme(
        id = "nexus-light", name = "Light", builtIn = true,
        backgroundTop = 0xFFFFFFFF, backgroundBottom = 0xFFF5F5F5, panel = 0xFFEEEEEE,
        accent = 0xFF6200EE, accentSecondary = 0xFF3700B3,
        faceSouth = 0xFF6200EE, faceEast = 0xFF3700B3, faceWest = 0xFF6200EE, faceNorth = 0xFF6200EE,
        dpadColor = 0xFF6200EE, stickBase = 0xFFEEEEEE, stickKnob = 0xFF6200EE, textColor = 0xFF000000,
        buttonShape = ButtonShape.CIRCLE, glow = false
    )

    val all: List<ControllerTheme> =
        listOf(midnightBlue, carbon, emerald, crimson, violet, amber, nexusRgb, dark, light)

    /** Backward-compatible alias: Xbox theme maps to Midnight Blue. */
    val xbox: ControllerTheme = midnightBlue
    /** Backward-compatible alias: Retro theme maps to Carbon. */
    val retro: ControllerTheme = carbon
    /** Backward-compatible alias: PlayStation theme maps to Violet. */
    val playstation: ControllerTheme = violet
    /** Backward-compatible alias: Nintendo theme maps to Emerald. */
    val nintendo: ControllerTheme = emerald
    /** Backward-compatible alias: Minimal theme maps to Light. */
    val minimal: ControllerTheme = light

    fun byId(id: String?): ControllerTheme = all.firstOrNull { it.id == id } ?: midnightBlue
}
