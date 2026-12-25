package com.nexus.connect

import com.nexus.connect.connection.normalizeServerAddress
import com.nexus.connect.controller.ButtonSlot
import com.nexus.connect.controller.ConsoleType
import com.nexus.connect.controller.ControllerConfig
import com.nexus.connect.controller.LayoutType
import com.nexus.connect.controller.buttonLabel
import com.nexus.connect.controller.defaultConfigFor
import com.nexus.connect.profiles.GameProfile
import com.nexus.connect.profiles.resolveProfileForGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfilesAndAddressTest {
    private fun profile(id: String, name: String, game: String = "", console: ConsoleType, layout: LayoutType = LayoutType.XBOX) =
        GameProfile(id = id, name = name, gameName = game, console = console, controller = ControllerConfig(layout = layout))

    private val profiles = listOf(
        profile("fallback", "Fallback", console = ConsoleType.ALL, layout = LayoutType.XBOX),
        profile("nes_default", "NES Default", console = ConsoleType.NES, layout = LayoutType.NINTENDO),
        profile("gba_default", "GBA Default", console = ConsoleType.GAME_BOY_ADVANCE, layout = LayoutType.NINTENDO),
        profile("ps_default", "PS Default", console = ConsoleType.PLAYSTATION, layout = LayoutType.PLAYSTATION),
        profile("mario", "Mario Tuned", game = "Super Mario Bros.", console = ConsoleType.NES, layout = LayoutType.XBOX),
        profile("emerald", "Emerald Tuned", game = "Pokémon Emerald", console = ConsoleType.GAME_BOY_ADVANCE, layout = LayoutType.PLAYSTATION)
    )

    @Test
    fun gameProfileWinsThenConsoleDefaultThenFallback() {
        assertEquals("mario", resolveProfileForGame(profiles, "super mario bros.", "NES")?.id)
        assertEquals("mario", resolveProfileForGame(profiles, "  Super Mario Bros.  ", "Nintendo Entertainment System")?.id)
        assertEquals("emerald", resolveProfileForGame(profiles, "Pokémon Emerald", "Game Boy Advance")?.id)
        assertEquals("nes_default", resolveProfileForGame(profiles, "Zelda II", "NES")?.id)
        assertEquals("gba_default", resolveProfileForGame(profiles, "Golden Sun", "Game Boy Advance")?.id)
        assertEquals("ps_default", resolveProfileForGame(profiles, "Final Fantasy VII", "PlayStation")?.id)
        assertEquals("fallback", resolveProfileForGame(profiles, "Sonic", "Genesis")?.id)
        assertEquals("fallback", resolveProfileForGame(profiles, null, null)?.id)
        assertEquals("fallback", resolveProfileForGame(profiles, "", "")?.id)
        assertNull(resolveProfileForGame(emptyList(), "Anything", "NES"))
    }

    @Test
    fun consoleMappingCoversPlatformAliases() {
        assertEquals(ConsoleType.NES, ConsoleType.fromPlatform("NES"))
        assertEquals(ConsoleType.NES, ConsoleType.fromPlatform("Nintendo Entertainment System"))
        assertEquals(ConsoleType.GAME_BOY, ConsoleType.fromPlatform("Game Boy"))
        assertEquals(ConsoleType.GAME_BOY_COLOR, ConsoleType.fromPlatform("Game Boy Color"))
        assertEquals(ConsoleType.GAME_BOY_ADVANCE, ConsoleType.fromPlatform("Game Boy Advance"))
        assertEquals(ConsoleType.PLAYSTATION, ConsoleType.fromPlatform("Sony PlayStation"))
        assertEquals(ConsoleType.PLAYSTATION, ConsoleType.fromPlatform("PSX"))
        assertEquals(ConsoleType.SWITCH, ConsoleType.fromPlatform("Nintendo Switch"))
        assertEquals(ConsoleType.SNES, ConsoleType.fromPlatform("SNES"))
        assertEquals(ConsoleType.N64, ConsoleType.fromPlatform("Nintendo 64"))
        assertEquals(ConsoleType.GENESIS, ConsoleType.fromPlatform("Sega Genesis"))
        assertEquals(ConsoleType.OTHER, ConsoleType.fromPlatform("Arcade"))
        assertEquals(ConsoleType.ALL, ConsoleType.fromPlatform(""))
        assertEquals(ConsoleType.GAME_BOY_ADVANCE, ConsoleType.fromDisplayName("Game Boy Advance"))
        assertEquals(ConsoleType.NES, ConsoleType.fromKey("nes"))
        assertEquals(ConsoleType.OTHER, ConsoleType.fromKey("nope"))
    }

    @Test
    fun defaultConfigsPickConsoleAppropriateLayouts() {
        assertEquals(LayoutType.PLAYSTATION, defaultConfigFor(ConsoleType.PLAYSTATION).layout)
        assertEquals("playstation", defaultConfigFor(ConsoleType.PLAYSTATION).themeId)
        listOf(ConsoleType.NES, ConsoleType.GAME_BOY, ConsoleType.GAME_BOY_ADVANCE, ConsoleType.SWITCH, ConsoleType.SNES).forEach {
            assertEquals("expected Nintendo layout for $it", LayoutType.NINTENDO, defaultConfigFor(it).layout)
            assertEquals("nintendo", defaultConfigFor(it).themeId)
        }
        assertEquals(LayoutType.XBOX, defaultConfigFor(ConsoleType.ALL).layout)
        assertEquals(LayoutType.XBOX, defaultConfigFor(ConsoleType.GENESIS).layout)
    }

    @Test
    fun layoutLabelsMatchEachControllerLanguage() {
        assertEquals("✕", buttonLabel(LayoutType.PLAYSTATION, ButtonSlot.SOUTH))
        assertEquals("○", buttonLabel(LayoutType.PLAYSTATION, ButtonSlot.EAST))
        assertEquals("□", buttonLabel(LayoutType.PLAYSTATION, ButtonSlot.WEST))
        assertEquals("△", buttonLabel(LayoutType.PLAYSTATION, ButtonSlot.NORTH))
        assertEquals("OPTIONS", buttonLabel(LayoutType.PLAYSTATION, ButtonSlot.START))

        assertEquals("A", buttonLabel(LayoutType.XBOX, ButtonSlot.SOUTH))
        assertEquals("B", buttonLabel(LayoutType.XBOX, ButtonSlot.EAST))
        assertEquals("X", buttonLabel(LayoutType.XBOX, ButtonSlot.WEST))
        assertEquals("Y", buttonLabel(LayoutType.XBOX, ButtonSlot.NORTH))
        assertEquals("LB", buttonLabel(LayoutType.XBOX, ButtonSlot.L1))
        assertEquals("RT", buttonLabel(LayoutType.XBOX, ButtonSlot.R2))
        assertEquals("MENU", buttonLabel(LayoutType.XBOX, ButtonSlot.START))

        assertEquals("B", buttonLabel(LayoutType.NINTENDO, ButtonSlot.SOUTH))
        assertEquals("A", buttonLabel(LayoutType.NINTENDO, ButtonSlot.EAST))
        assertEquals("Y", buttonLabel(LayoutType.NINTENDO, ButtonSlot.WEST))
        assertEquals("X", buttonLabel(LayoutType.NINTENDO, ButtonSlot.NORTH))
        assertEquals("ZL", buttonLabel(LayoutType.NINTENDO, ButtonSlot.L2))
        assertEquals("+", buttonLabel(LayoutType.NINTENDO, ButtonSlot.START))
    }

    @Test
    fun addressNormalizationHandlesManualInputs() {
        assertEquals("192.168.1.20" to 8765, normalizeServerAddress("192.168.1.20", null)?.let { it.host to it.port })
        assertEquals("192.168.1.20" to 9000, normalizeServerAddress("http://192.168.1.20:9000/", null)?.let { it.host to it.port })
        assertEquals("192.168.1.20" to 8765, normalizeServerAddress("  https://192.168.1.20:9000/connect/  ", "8765")?.let { it.host to it.port })
        assertEquals("nexus.local" to 8765, normalizeServerAddress("nexus.local/connect", "")?.let { it.host to it.port })
        assertEquals("10.0.0.7" to 12345, normalizeServerAddress("10.0.0.7", "12345")?.let { it.host to it.port })
        assertEquals("fe80::1" to 8765, normalizeServerAddress("[fe80::1]", "8765")?.let { it.host to it.port })
        assertNull(normalizeServerAddress("pc:abc", null))
        assertNull(normalizeServerAddress("", "8765"))
        assertNull(normalizeServerAddress("bad host", "8765"))
        assertNull(normalizeServerAddress("192.168.1.20", "70000"))
        assertNull(normalizeServerAddress("192.168.1.20", "0"))
    }
}
