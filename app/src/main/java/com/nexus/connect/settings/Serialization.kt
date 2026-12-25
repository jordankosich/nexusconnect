package com.nexus.connect.settings

import com.nexus.connect.controller.ButtonSlot
import com.nexus.connect.controller.CanonicalButton
import com.nexus.connect.controller.ControlOffset
import com.nexus.connect.controller.ControllerConfig
import com.nexus.connect.controller.LayoutType
import com.nexus.connect.rgb.RgbMode
import com.nexus.connect.rgb.RgbSettings
import com.nexus.connect.themes.ButtonShape
import com.nexus.connect.themes.ControllerTheme
import org.json.JSONObject

const val NEXUS_PREFS = "nexus_connect_v1"

fun ControllerConfig.toJson(): JSONObject {
    val obj = JSONObject()
    obj.put("layout", layout.key)
    obj.put("themeId", themeId)
    val map = JSONObject()
    for (slot in ButtonSlot.entries) map.put(slot.key, targetBit(slot))
    obj.put("mapping", map)
    obj.put("sensitivity", sensitivity.toDouble())
    obj.put("leftDeadZone", leftDeadZone.toDouble())
    obj.put("rightDeadZone", rightDeadZone.toDouble())
    obj.put("triggerSensitivity", triggerSensitivity.toDouble())
    obj.put("haptics", haptics)
    val offsets = JSONObject()
    for ((key, value) in layoutOffsets) {
        offsets.put(key, JSONObject().put("dx", value.dx.toDouble()).put("dy", value.dy.toDouble()))
    }
    obj.put("layoutOffsets", offsets)
    return obj
}

fun controllerConfigFromJson(obj: JSONObject?): ControllerConfig {
    if (obj == null) return ControllerConfig()
    val defaults = ControllerConfig()
    val mapping = defaults.mapping.toMutableMap()
    obj.optJSONObject("mapping")?.let { map ->
        for (slot in ButtonSlot.entries) {
            val value = map.optInt(slot.key, slot.canonical.bit)
            if (CanonicalButton.entries.any { it.bit == value }) mapping[slot.key] = value
        }
    }
    val offsets = mutableMapOf<String, ControlOffset>()
    obj.optJSONObject("layoutOffsets")?.let { map ->
        for (cluster in ControllerConfig.CLUSTERS) {
            val item = map.optJSONObject(cluster) ?: continue
            val dx = item.optDouble("dx", 0.0).toFloat().coerceIn(-0.35f, 0.35f)
            val dy = item.optDouble("dy", 0.0).toFloat().coerceIn(-0.35f, 0.35f)
            if (dx != 0f || dy != 0f) offsets[cluster] = ControlOffset(dx, dy)
        }
    }
    val trigger = obj.optDouble("triggerSensitivity", defaults.triggerSensitivity.toDouble()).toFloat().coerceIn(0.25f, 1.5f)
    return ControllerConfig(
        layout = LayoutType.fromKey(obj.optString("layout", defaults.layout.key)),
        themeId = obj.optString("themeId", defaults.themeId).ifBlank { defaults.themeId },
        mapping = mapping,
        sensitivity = obj.optDouble("sensitivity", defaults.sensitivity.toDouble()).toFloat().coerceIn(0.25f, 1.5f),
        leftDeadZone = obj.optDouble("leftDeadZone", defaults.leftDeadZone.toDouble()).toFloat().coerceIn(0f, 0.6f),
        rightDeadZone = obj.optDouble("rightDeadZone", defaults.rightDeadZone.toDouble()).toFloat().coerceIn(0f, 0.6f),
        triggerSensitivity = trigger,
        haptics = obj.optBoolean("haptics", defaults.haptics),
        layoutOffsets = offsets
    )
}

fun RgbSettings.toJson(): JSONObject = JSONObject()
    .put("enabled", enabled)
    .put("mode", mode.key)
    .put("speed", speed.toDouble())
    .put("brightness", brightness.toDouble())
    .put("colorA", colorA)
    .put("colorB", colorB)

fun rgbSettingsFromJson(obj: JSONObject?): RgbSettings {
    if (obj == null) return RgbSettings()
    val defaults = RgbSettings()
    return RgbSettings(
        enabled = obj.optBoolean("enabled", defaults.enabled),
        mode = RgbMode.fromKey(obj.optString("mode", defaults.mode.key)),
        speed = obj.optDouble("speed", defaults.speed.toDouble()).toFloat().coerceIn(0f, 1f),
        brightness = obj.optDouble("brightness", defaults.brightness.toDouble()).toFloat().coerceIn(0.05f, 1f),
        colorA = obj.optLong("colorA", defaults.colorA) and 0xFFFFFFFFL,
        colorB = obj.optLong("colorB", defaults.colorB) and 0xFFFFFFFFL
    )
}

fun ControllerTheme.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("name", name)
    .put("builtIn", builtIn)
    .put("backgroundTop", backgroundTop)
    .put("backgroundBottom", backgroundBottom)
    .put("panel", panel)
    .put("accent", accent)
    .put("accentSecondary", accentSecondary)
    .put("faceSouth", faceSouth)
    .put("faceEast", faceEast)
    .put("faceWest", faceWest)
    .put("faceNorth", faceNorth)
    .put("dpadColor", dpadColor)
    .put("stickBase", stickBase)
    .put("stickKnob", stickKnob)
    .put("textColor", textColor)
    .put("buttonShape", buttonShape.key)
    .put("buttonSizeScale", buttonSizeScale.toDouble())
    .put("backgroundOpacity", backgroundOpacity.toDouble())
    .put("buttonOpacity", buttonOpacity.toDouble())
    .put("glow", glow)
    .put("rgbLighting", rgbLighting)

fun controllerThemeFromJson(obj: JSONObject): ControllerTheme {
    val fallback = ControllerTheme(
        id = "custom_fallback", name = "Custom", builtIn = false,
        backgroundTop = 0xFF03040A, backgroundBottom = 0xFF0A0718, panel = 0xFF0E1122,
        accent = 0xFF39E6FF, accentSecondary = 0xFFFF3DF2,
        faceSouth = 0xFF39E6FF, faceEast = 0xFFFF3DF2, faceWest = 0xFF9B6BFF, faceNorth = 0xFFC8FF4D,
        dpadColor = 0xFFDDE7FF, stickBase = 0xFF10152B, stickKnob = 0xFF39E6FF, textColor = 0xFFF2FBFF
    )
    val id = obj.optString("id", "").ifBlank { fallback.id }
    return ControllerTheme(
        id = id,
        name = obj.optString("name", "Custom").ifBlank { "Custom" }.take(32),
        builtIn = false,
        backgroundTop = obj.optLong("backgroundTop", fallback.backgroundTop) and 0xFFFFFFFFL,
        backgroundBottom = obj.optLong("backgroundBottom", fallback.backgroundBottom) and 0xFFFFFFFFL,
        panel = obj.optLong("panel", fallback.panel) and 0xFFFFFFFFL,
        accent = obj.optLong("accent", fallback.accent) and 0xFFFFFFFFL,
        accentSecondary = obj.optLong("accentSecondary", fallback.accentSecondary) and 0xFFFFFFFFL,
        faceSouth = obj.optLong("faceSouth", fallback.faceSouth) and 0xFFFFFFFFL,
        faceEast = obj.optLong("faceEast", fallback.faceEast) and 0xFFFFFFFFL,
        faceWest = obj.optLong("faceWest", fallback.faceWest) and 0xFFFFFFFFL,
        faceNorth = obj.optLong("faceNorth", fallback.faceNorth) and 0xFFFFFFFFL,
        dpadColor = obj.optLong("dpadColor", fallback.dpadColor) and 0xFFFFFFFFL,
        stickBase = obj.optLong("stickBase", fallback.stickBase) and 0xFFFFFFFFL,
        stickKnob = obj.optLong("stickKnob", fallback.stickKnob) and 0xFFFFFFFFL,
        textColor = obj.optLong("textColor", fallback.textColor) and 0xFFFFFFFFL,
        buttonShape = ButtonShape.fromKey(obj.optString("buttonShape", "circle")),
        buttonSizeScale = obj.optDouble("buttonSizeScale", 1.0).toFloat().coerceIn(0.75f, 1.3f),
        backgroundOpacity = obj.optDouble("backgroundOpacity", 1.0).toFloat().coerceIn(0.3f, 1f),
        buttonOpacity = obj.optDouble("buttonOpacity", 0.96).toFloat().coerceIn(0.35f, 1f),
        glow = obj.optBoolean("glow", true),
        rgbLighting = obj.optBoolean("rgbLighting", true)
    )
}
