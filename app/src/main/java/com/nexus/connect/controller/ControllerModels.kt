package com.nexus.connect.controller

import com.nexus.connect.shared_protocol.PadButton

enum class LayoutType(val key: String, val displayName: String) {
    PLAYSTATION("playstation", "PlayStation"),
    XBOX("xbox", "Xbox"),
    NINTENDO("nintendo", "Nintendo");

    companion object {
        fun fromKey(key: String?): LayoutType = entries.firstOrNull { it.key == key } ?: XBOX
    }
}

enum class CanonicalButton(val bit: Int, val displayName: String) {
    SOUTH(PadButton.SOUTH, "South (A / Cross)"),
    EAST(PadButton.EAST, "East (B / Circle)"),
    WEST(PadButton.WEST, "West (X / Square)"),
    NORTH(PadButton.NORTH, "North (Y / Triangle)"),
    L1(PadButton.L1, "L1 / LB"),
    R1(PadButton.R1, "R1 / RB"),
    L2(PadButton.L2, "L2 / LT"),
    R2(PadButton.R2, "R2 / RT"),
    L3(PadButton.L3, "L3"),
    R3(PadButton.R3, "R3"),
    SELECT(PadButton.SELECT, "Select / View"),
    START(PadButton.START, "Start / Menu"),
    HOME(PadButton.HOME, "Home / Guide")
}

/** Visual buttons on every layout; all map to CanonicalButton bits. */
enum class ButtonSlot(val key: String, val canonical: CanonicalButton, val label: String) {
    SOUTH("south", CanonicalButton.SOUTH, "SOUTH"),
    EAST("east", CanonicalButton.EAST, "EAST"),
    WEST("west", CanonicalButton.WEST, "WEST"),
    NORTH("north", CanonicalButton.NORTH, "NORTH"),
    L1("l1", CanonicalButton.L1, "L1"),
    R1("r1", CanonicalButton.R1, "R1"),
    L2("l2", CanonicalButton.L2, "L2"),
    R2("r2", CanonicalButton.R2, "R2"),
    L3("l3", CanonicalButton.L3, "L3"),
    R3("r3", CanonicalButton.R3, "R3"),
    SELECT("select", CanonicalButton.SELECT, "SELECT"),
    START("start", CanonicalButton.START, "START"),
    HOME("home", CanonicalButton.HOME, "HOME")
}

data class ControlOffset(val dx: Float = 0f, val dy: Float = 0f)

data class ControllerConfig(
    val layout: LayoutType = LayoutType.XBOX,
    val themeId: String = "xbox",
    val mapping: Map<String, Int> = defaultMapping(),
    val sensitivity: Float = 1.0f,
    val leftDeadZone: Float = 0.12f,
    val rightDeadZone: Float = 0.12f,
    val triggerSensitivity: Float = 1.0f,
    val haptics: Boolean = true,
    val layoutOffsets: Map<String, ControlOffset> = emptyMap()
) {
    fun targetBit(slot: ButtonSlot): Int = mapping[slot.key] ?: slot.canonical.bit

    fun offset(cluster: String): ControlOffset = layoutOffsets[cluster] ?: ControlOffset()

    companion object {
        const val CLUSTER_DPAD = "dpad"
        const val CLUSTER_LEFT_STICK = "leftStick"
        const val CLUSTER_FACE = "face"
        const val CLUSTER_RIGHT_STICK = "rightStick"
        const val CLUSTER_SHOULDERS = "shoulders"
        const val CLUSTER_CENTER = "center"
        val CLUSTERS = listOf(CLUSTER_DPAD, CLUSTER_LEFT_STICK, CLUSTER_FACE, CLUSTER_RIGHT_STICK, CLUSTER_SHOULDERS, CLUSTER_CENTER)

        fun defaultMapping(): Map<String, Int> =
            ButtonSlot.entries.associate { it.key to it.canonical.bit }
    }
}

enum class ConsoleType(val key: String, val displayName: String) {
    ALL("all", "All consoles"),
    NES("nes", "NES"),
    GAME_BOY("gb", "Game Boy"),
    GAME_BOY_COLOR("gbc", "Game Boy Color"),
    GAME_BOY_ADVANCE("gba", "Game Boy Advance"),
    PLAYSTATION("ps", "PlayStation"),
    SWITCH("switch", "Nintendo Switch"),
    SNES("snes", "SNES"),
    N64("n64", "Nintendo 64"),
    GENESIS("genesis", "Genesis"),
    OTHER("other", "Other");

    companion object {
        fun fromKey(key: String?): ConsoleType = entries.firstOrNull { it.key == key } ?: OTHER

        fun fromPlatform(platform: String?): ConsoleType {
            val p = (platform ?: "").lowercase()
            return when {
                p.contains("game boy advance") || p.contains("gameboy advance") || p.contains("gba") -> GAME_BOY_ADVANCE
                p.contains("game boy color") || p.contains("gameboy color") || p.contains("gbc") -> GAME_BOY_COLOR
                p.contains("game boy") || p.contains("gameboy") || p == "gb" -> GAME_BOY
                p.contains("playstation") || p.contains("ps1") || p.contains("psx") || p.contains("psp") -> PLAYSTATION
                p.contains("switch") -> SWITCH
                p.contains("snes") || p.contains("super nintendo") || p.contains("super famicom") -> SNES
                p.contains("nintendo 64") || p.contains("n64") -> N64
                p.contains("genesis") || p.contains("mega drive") -> GENESIS
                p.contains("entertainment system") || p.contains("famicom") || p.contains("nes") -> NES
                p.isBlank() -> ALL
                else -> OTHER
            }
        }

        fun fromDisplayName(name: String): ConsoleType = entries.firstOrNull { it.displayName == name || it.key == name } ?: fromKey(name)
    }
}

/** Layout name and physical labels for the chosen controller language. */
fun buttonLabel(layout: LayoutType, slot: ButtonSlot): String = when (slot) {
    ButtonSlot.SOUTH -> when (layout) {
        LayoutType.PLAYSTATION -> "✕"
        LayoutType.XBOX -> "A"
        LayoutType.NINTENDO -> "B"
    }
    ButtonSlot.EAST -> when (layout) {
        LayoutType.PLAYSTATION -> "○"
        LayoutType.XBOX -> "B"
        LayoutType.NINTENDO -> "A"
    }
    ButtonSlot.WEST -> when (layout) {
        LayoutType.PLAYSTATION -> "□"
        LayoutType.XBOX -> "X"
        LayoutType.NINTENDO -> "Y"
    }
    ButtonSlot.NORTH -> when (layout) {
        LayoutType.PLAYSTATION -> "△"
        LayoutType.XBOX -> "Y"
        LayoutType.NINTENDO -> "X"
    }
    ButtonSlot.L1 -> if (layout == LayoutType.PLAYSTATION) "L1" else if (layout == LayoutType.XBOX) "LB" else "L"
    ButtonSlot.R1 -> if (layout == LayoutType.PLAYSTATION) "R1" else if (layout == LayoutType.XBOX) "RB" else "R"
    ButtonSlot.L2 -> if (layout == LayoutType.PLAYSTATION) "L2" else if (layout == LayoutType.XBOX) "LT" else "ZL"
    ButtonSlot.R2 -> if (layout == LayoutType.PLAYSTATION) "R2" else if (layout == LayoutType.XBOX) "RT" else "ZR"
    ButtonSlot.L3 -> if (layout == LayoutType.XBOX) "LS" else "L3"
    ButtonSlot.R3 -> if (layout == LayoutType.XBOX) "RS" else "R3"
    ButtonSlot.SELECT -> if (layout == LayoutType.PLAYSTATION) "SHARE" else if (layout == LayoutType.XBOX) "VIEW" else "−"
    ButtonSlot.START -> if (layout == LayoutType.PLAYSTATION) "OPTIONS" else if (layout == LayoutType.XBOX) "MENU" else "+"
    ButtonSlot.HOME -> if (layout == LayoutType.XBOX) "GUIDE" else "HOME"
}

/** Suggested defaults per console; profiles may override every field. */
fun defaultConfigFor(console: ConsoleType): ControllerConfig {
    val nintendo = setOf(
        ConsoleType.NES, ConsoleType.GAME_BOY, ConsoleType.GAME_BOY_COLOR,
        ConsoleType.GAME_BOY_ADVANCE, ConsoleType.SWITCH, ConsoleType.SNES, ConsoleType.N64
    )
    val (layout, theme) = when {
        console == ConsoleType.PLAYSTATION -> LayoutType.PLAYSTATION to "playstation"
        console in nintendo -> LayoutType.NINTENDO to "nintendo"
        console == ConsoleType.ALL -> LayoutType.XBOX to "xbox"
        else -> LayoutType.XBOX to "xbox"
    }
    return ControllerConfig(layout = layout, themeId = theme)
}
