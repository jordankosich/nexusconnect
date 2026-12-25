package com.nexus.connect.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nexus.connect.rgb.RgbEngine
import com.nexus.connect.themes.ButtonShape
import com.nexus.connect.themes.ControllerTheme
import java.util.Locale

data class ThemeColorTarget(val key: String, val label: String, val color: Long)

fun themeColorTargets(theme: ControllerTheme): List<ThemeColorTarget> = listOf(
    ThemeColorTarget("bgTop", "Background top", theme.backgroundTop),
    ThemeColorTarget("bgBottom", "Background bottom", theme.backgroundBottom),
    ThemeColorTarget("panel", "Buttons panel", theme.panel),
    ThemeColorTarget("accent", "Accent / RGB", theme.accent),
    ThemeColorTarget("accentSecondary", "Secondary accent", theme.accentSecondary),
    ThemeColorTarget("south", "South button", theme.faceSouth),
    ThemeColorTarget("east", "East button", theme.faceEast),
    ThemeColorTarget("west", "West button", theme.faceWest),
    ThemeColorTarget("north", "North button", theme.faceNorth),
    ThemeColorTarget("dpad", "D-pad", theme.dpadColor),
    ThemeColorTarget("stickBase", "Stick base", theme.stickBase),
    ThemeColorTarget("stickKnob", "Stick knob", theme.stickKnob),
    ThemeColorTarget("text", "Text / labels", theme.textColor)
)

fun applyThemeColor(theme: ControllerTheme, key: String, color: Long): ControllerTheme = when (key) {
    "bgTop" -> theme.copy(backgroundTop = color)
    "bgBottom" -> theme.copy(backgroundBottom = color)
    "panel" -> theme.copy(panel = color)
    "accent" -> theme.copy(accent = color)
    "accentSecondary" -> theme.copy(accentSecondary = color)
    "south" -> theme.copy(faceSouth = color)
    "east" -> theme.copy(faceEast = color)
    "west" -> theme.copy(faceWest = color)
    "north" -> theme.copy(faceNorth = color)
    "dpad" -> theme.copy(dpadColor = color)
    "stickBase" -> theme.copy(stickBase = color)
    "stickKnob" -> theme.copy(stickKnob = color)
    "text" -> theme.copy(textColor = color)
    else -> theme
}

@Composable
fun ColorPickerDialog(title: String, initialColor: Long, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var hue by remember(initialColor) { mutableFloatStateOf(RgbEngine.hueOf(initialColor)) }
    var saturation by remember(initialColor) { mutableFloatStateOf(RgbEngine.saturationOf(initialColor)) }
    var value by remember(initialColor) { mutableFloatStateOf(RgbEngine.valueOf(initialColor)) }
    val alpha = RgbEngine.alpha(initialColor)
    val current = RgbEngine.hsvToArgb(hue, saturation, value, alpha)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = NexusSurface,
            border = BorderStroke(1.dp, NexusOutline)
        ) {
            Column(Modifier.padding(18.dp)) {
                Text(title, color = NexusText, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(current.toInt()))
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    String.format(Locale.US, "#%08X", current) + "  ·  ARGB shows opacity; adjust transparency with the opacity sliders.",
                    color = NexusMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.height(10.dp))
                PickerSlider("Hue", hue, 0f..360f, "${hue.toInt()}°") { hue = it }
                PickerSlider("Saturation", saturation, 0f..1f, "${(saturation * 100).toInt()}%") { saturation = it }
                PickerSlider("Brightness", value, 0f..1f, "${(value * 100).toInt()}%") { value = it }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SecondaryAction("Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
                    PrimaryAction("Use color", onClick = { onConfirm(current) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PickerSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = NexusText, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(valueText, color = NexusAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value, onValueChange = onChange, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = NexusAccent, activeTrackColor = NexusAccent, inactiveTrackColor = NexusOutline)
        )
    }
}

@Composable
fun ThemeEditorCard(
    theme: ControllerTheme,
    isExistingCustom: Boolean,
    onChange: (ControllerTheme) -> Unit,
    onPickColor: (ThemeColorTarget) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    NexusCard(
        title = if (isExistingCustom) "Editing custom theme" else "New custom theme",
        subtitle = "Colors, button size, shape, transparency and RGB lighting. Saved themes appear in the theme picker and NEXUS RGB preset."
    ) {
        OutlinedTextField(
            value = theme.name,
            onValueChange = { onChange(theme.copy(name = it.take(32))) },
            label = { Text("Theme name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Text("Colors", color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        val targets = themeColorTargets(theme)
        for (pair in targets.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (target in pair) {
                    ColorField(target, Modifier.weight(1f)) { onPickColor(target) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
        }

        Spacer(Modifier.height(4.dp))
        Text("Button shape", color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        ChipRow {
            ButtonShape.entries.forEach { shape ->
                NexusChip(shape.displayName, selected = theme.buttonShape == shape, onClick = { onChange(theme.copy(buttonShape = shape)) })
            }
        }
        Spacer(Modifier.height(8.dp))
        EditorSlider(
            "Button size", theme.buttonSizeScale, 0.75f..1.3f,
            String.format(Locale.US, "%.2f×", theme.buttonSizeScale)
        ) { onChange(theme.copy(buttonSizeScale = it)) }
        EditorSlider(
            "Background transparency", theme.backgroundOpacity, 0.3f..1f,
            "${((1f - theme.backgroundOpacity) * 100).toInt()}% transparent"
        ) { onChange(theme.copy(backgroundOpacity = it)) }
        EditorSlider(
            "Button transparency", theme.buttonOpacity, 0.35f..1f,
            "${((1f - theme.buttonOpacity) * 100).toInt()}% transparent"
        ) { onChange(theme.copy(buttonOpacity = it)) }
        SwitchRow("Glow effects", "Soft glow around pressed controls and ambient accents.", theme.glow) { onChange(theme.copy(glow = it)) }
        SwitchRow("RGB lighting selects accent", "NEXUS RGB lighting recolors the theme accent when enabled. Turn off to keep this theme's own accent color.", theme.rgbLighting) { onChange(theme.copy(rgbLighting = it)) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PrimaryAction(
                if (isExistingCustom) "Update theme" else "Save as custom theme",
                onClick = onSave, enabled = theme.name.isNotBlank(), modifier = Modifier.weight(1f)
            )
            SecondaryAction("Close", onClick = onCancel, modifier = Modifier.weight(1f))
        }
        if (isExistingCustom) {
            Spacer(Modifier.height(8.dp))
            SecondaryAction("Delete custom theme", onClick = onDelete, tint = NexusRed, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ColorField(target: ThemeColorTarget, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = NexusSurfaceHigh,
        border = BorderStroke(1.dp, NexusOutline)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(target.color.toInt()))
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(target.label, color = NexusText, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(String.format(Locale.US, "#%08X", target.color), color = NexusMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
            }
        }
    }
}

@Composable
fun EditorSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = NexusText, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(valueText, color = NexusAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = NexusAccent, activeTrackColor = NexusAccent, inactiveTrackColor = NexusOutline)
        )
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, color = NexusText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) Text(subtitle, color = NexusMuted, fontSize = 11.sp, lineHeight = 14.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF031018), checkedTrackColor = NexusAccent)
        )
    }
}
