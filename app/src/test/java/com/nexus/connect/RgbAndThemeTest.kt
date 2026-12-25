package com.nexus.connect

import com.nexus.connect.controller.ButtonSlot
import com.nexus.connect.controller.CanonicalButton
import com.nexus.connect.controller.ControlOffset
import com.nexus.connect.controller.ControllerConfig
import com.nexus.connect.controller.LayoutType
import com.nexus.connect.rgb.RgbEngine
import com.nexus.connect.rgb.RgbMode
import com.nexus.connect.rgb.RgbSettings
import com.nexus.connect.settings.controllerConfigFromJson
import com.nexus.connect.settings.controllerThemeFromJson
import com.nexus.connect.settings.rgbSettingsFromJson
import com.nexus.connect.settings.toJson
import com.nexus.connect.themes.BuiltInThemes
import com.nexus.connect.themes.ButtonShape
import com.nexus.connect.themes.ControllerTheme
import com.nexus.connect.themes.AUTO_THEME_ID
import com.nexus.connect.themes.effectiveThemeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RgbAndThemeTest {
    @Test
    fun automaticThemeFollowsTheProfileAndFixedThemeIgnoresIt() {
        assertEquals("profile-theme", effectiveThemeId(AUTO_THEME_ID, "profile-theme"))
        assertEquals("user-theme", effectiveThemeId("user-theme", "profile-theme"))
        assertEquals(BuiltInThemes.midnightBlue.id, effectiveThemeId("xbox", "profile-theme"))
    }

    @Test
    fun disabledAndOffRgbFallBackToThemeAccent() {
        val theme = BuiltInThemes.nexusRgb
        val disabled = RgbSettings(enabled = false, mode = RgbMode.STATIC, colorA = 0xFFFF0000, brightness = 1f)
        assertEquals(theme.accent, RgbEngine.colorAt(disabled, theme, 5000, 1f))
        val off = RgbSettings(enabled = true, mode = RgbMode.OFF)
        assertEquals(theme.accent, RgbEngine.colorAt(off, theme, 5000, 1f))
        assertFalse(disabled.animates)
        assertFalse(off.animates)
    }

    @Test
    fun staticModeIsTimeIndependentAndScaledByBrightness() {
        val settings = RgbSettings(enabled = true, mode = RgbMode.STATIC, colorA = 0xFFFF8000, brightness = 0.5f)
        val atStart = RgbEngine.colorAt(settings, BuiltInThemes.xbox, 0L, 0f)
        val atLater = RgbEngine.colorAt(settings, BuiltInThemes.xbox, 98_765L, 1f)
        assertEquals(0xFF804000L, atStart)
        assertEquals(atStart, atLater)
        assertFalse(settings.animates)
    }

    @Test
    fun cycleAndBreathingChangeOverTimeAndAnimate() {
        val cycle = RgbSettings(enabled = true, mode = RgbMode.CYCLE, speed = 0.5f, brightness = 0.9f)
        assertTrue(cycle.animates)
        val c0 = RgbEngine.colorAt(cycle, BuiltInThemes.xbox, 0L)
        val c1 = RgbEngine.colorAt(cycle, BuiltInThemes.xbox, 5_000L)
        assertNotEquals(c0, c1)
        assertEquals(255, RgbEngine.alpha(c0))

        val breathing = RgbSettings(enabled = true, mode = RgbMode.BREATHING, speed = 0.5f, brightness = 1f, colorA = 0xFF39E6FF, colorB = 0xFFFF3DF2)
        assertTrue(breathing.animates)
        val b0 = RgbEngine.colorAt(breathing, BuiltInThemes.xbox, 0L)
        val b1 = RgbEngine.colorAt(breathing, BuiltInThemes.xbox, 1_500L)
        assertNotEquals(b0, b1)
    }

    @Test
    fun reactiveBrightensWithInputButDoesNotScheduleFrames() {
        val reactive = RgbSettings(enabled = true, mode = RgbMode.REACTIVE, speed = 0.5f, brightness = 0.9f)
        assertFalse(reactive.animates)
        val idle = RgbEngine.colorAt(reactive, BuiltInThemes.nexusRgb, 1_234L, 0f)
        val pressed = RgbEngine.colorAt(reactive, BuiltInThemes.nexusRgb, 1_234L, 1f)
        assertNotEquals(idle, pressed)
    }

    @Test
    fun hsvConversionRoundTripsPrimaryAndThemeColors() {
        val colors = listOf(0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFF39E6FF, 0xFF804000, 0xFF808080, 0x80FF3DF2)
        for (color in colors) {
            val rebuilt = RgbEngine.hsvToArgb(RgbEngine.hueOf(color), RgbEngine.saturationOf(color), RgbEngine.valueOf(color), RgbEngine.alpha(color))
            assertColorNear(color, rebuilt, 1)
        }
    }

    private fun assertColorNear(expected: Long, actual: Long, tolerance: Int) {
        val delta = tolerance.toDouble()
        assertEquals("alpha", RgbEngine.alpha(expected).toDouble(), RgbEngine.alpha(actual).toDouble(), delta)
        assertEquals("red", RgbEngine.red(expected).toDouble(), RgbEngine.red(actual).toDouble(), delta)
        assertEquals("green", RgbEngine.green(expected).toDouble(), RgbEngine.green(actual).toDouble(), delta)
        assertEquals("blue", RgbEngine.blue(expected).toDouble(), RgbEngine.blue(actual).toDouble(), delta)
    }

    @Test
    fun builtInThemesAreDistinctAndMatchNexusEngineSystemThemes() {
        assertEquals(7, BuiltInThemes.all.size)
        assertEquals(7, BuiltInThemes.all.map { it.id }.toSet().size)
        assertEquals(7, BuiltInThemes.all.map { it.name }.toSet().size)
        assertEquals(
            listOf("nexus-midnight-blue", "nexus-carbon", "nexus-emerald", "nexus-crimson",
                "nexus-violet", "nexus-amber", "nexus_rgb"),
            BuiltInThemes.all.map { it.id }
        )
        assertTrue(BuiltInThemes.all.all { it.builtIn })
        assertEquals(BuiltInThemes.midnightBlue, BuiltInThemes.byId("nexus-midnight-blue"))
        assertEquals(BuiltInThemes.xbox, BuiltInThemes.byId("does_not_exist"))
    }

    @Test
    fun themeSerializationRoundTrip() {
        val custom = ControllerTheme(
            id = "custom_test", name = "My Theme", builtIn = false,
            backgroundTop = 0xFF010203, backgroundBottom = 0xFF102030, panel = 0xFF203040,
            accent = 0xFF39E6FF, accentSecondary = 0xFFFF3DF2,
            faceSouth = 0xFF112233, faceEast = 0xFF445566, faceWest = 0xFF778899, faceNorth = 0xFFAABBCC,
            dpadColor = 0xFFDDEEFF, stickBase = 0xFF123456, stickKnob = 0xFF654321, textColor = 0xFFF0F0F0,
            buttonShape = ButtonShape.ROUNDED_SQUARE, buttonSizeScale = 1.15f,
            backgroundOpacity = 0.72f, buttonOpacity = 0.64f, glow = false, rgbLighting = false
        )
        val restored = controllerThemeFromJson(custom.toJson())
        assertEquals(custom, restored)
    }

    @Test
    fun controllerConfigSerializationRoundTrip() {
        val config = ControllerConfig(
            layout = LayoutType.NINTENDO,
            themeId = "custom_abc",
            mapping = ControllerConfig.defaultMapping() +
                (ButtonSlot.SOUTH.key to CanonicalButton.NORTH.bit) +
                (ButtonSlot.START.key to CanonicalButton.SELECT.bit),
            sensitivity = 0.8f,
            leftDeadZone = 0.1f,
            rightDeadZone = 0.22f,
            triggerSensitivity = 1.25f,
            haptics = false,
            layoutOffsets = mapOf(
                ControllerConfig.CLUSTER_DPAD to ControlOffset(0.1f, -0.12f),
                ControllerConfig.CLUSTER_FACE to ControlOffset(-0.05f, 0.04f)
            )
        )
        val restored = controllerConfigFromJson(config.toJson())
        assertEquals(LayoutType.NINTENDO, restored.layout)
        assertEquals("custom_abc", restored.themeId)
        assertEquals(CanonicalButton.NORTH.bit, restored.targetBit(ButtonSlot.SOUTH))
        assertEquals(CanonicalButton.SELECT.bit, restored.targetBit(ButtonSlot.START))
        assertEquals(ButtonSlot.EAST.canonical.bit, restored.targetBit(ButtonSlot.EAST))
        assertEquals(0.8f, restored.sensitivity, 0.0001f)
        assertEquals(0.1f, restored.leftDeadZone, 0.0001f)
        assertEquals(0.22f, restored.rightDeadZone, 0.0001f)
        assertEquals(1.25f, restored.triggerSensitivity, 0.0001f)
        assertFalse(restored.haptics)
        assertEquals(2, restored.layoutOffsets.size)
        assertEquals(0.1f, restored.offset(ControllerConfig.CLUSTER_DPAD).dx, 0.0001f)
        assertEquals(-0.12f, restored.offset(ControllerConfig.CLUSTER_DPAD).dy, 0.0001f)
        assertEquals(-0.05f, restored.offset(ControllerConfig.CLUSTER_FACE).dx, 0.0001f)
        assertEquals(0f, restored.offset(ControllerConfig.CLUSTER_CENTER).dx, 0.0001f)
    }

    @Test
    fun controllerConfigSanitizesInvalidValues() {
        val raw = org.json.JSONObject()
            .put("layout", "unknown")
            .put("sensitivity", 99.0)
            .put("leftDeadZone", -5.0)
            .put("triggerSensitivity", 0.01)
            .put("mapping", org.json.JSONObject().put("south", 123456))
            .put("layoutOffsets", org.json.JSONObject().put("dpad", org.json.JSONObject().put("dx", 5.0).put("dy", 0.0)))
        val restored = controllerConfigFromJson(raw)
        assertEquals(LayoutType.XBOX, restored.layout)
        assertEquals(1.5f, restored.sensitivity, 0.0001f)
        assertEquals(0f, restored.leftDeadZone, 0.0001f)
        assertEquals(0.25f, restored.triggerSensitivity, 0.0001f)
        assertEquals(ButtonSlot.SOUTH.canonical.bit, restored.targetBit(ButtonSlot.SOUTH))
        assertEquals(0.35f, restored.offset(ControllerConfig.CLUSTER_DPAD).dx, 0.0001f)
        assertTrue(abs(restored.offset(ControllerConfig.CLUSTER_DPAD).dy) < 0.0001f)
    }

    @Test
    fun rgbSettingsSerializationRoundTrip() {
        val settings = RgbSettings(
            enabled = true, mode = RgbMode.BREATHING, speed = 0.42f, brightness = 0.77f,
            colorA = 0xFFFF3DF2, colorB = 0x8039E6FF
        )
        val restored = rgbSettingsFromJson(settings.toJson())
        assertEquals(settings, restored)
        assertEquals(RgbMode.BREATHING, restored.mode)
        assertEquals(0x8039E6FFL, restored.colorB)
    }
}
