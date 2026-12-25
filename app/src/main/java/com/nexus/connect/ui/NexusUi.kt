package com.nexus.connect.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexus.connect.transfers.TransferManager
import com.nexus.connect.themes.BuiltInThemes
import com.nexus.connect.themes.ControllerTheme
import java.util.Locale

val NexusAccent = Color(0xFF39E6FF)
val NexusGreen = Color(0xFF62E38A)
val NexusAmber = Color(0xFFFFC857)
val NexusRed = Color(0xFFFF5C77)
val LocalNexusAccent = staticCompositionLocalOf { NexusAccent }
private val LocalControllerTheme = staticCompositionLocalOf { BuiltInThemes.midnightBlue }

val NexusBg: Color @Composable get() = Color(LocalControllerTheme.current.backgroundTop)
val NexusSurface: Color @Composable get() = Color(LocalControllerTheme.current.backgroundBottom)
val NexusSurfaceHigh: Color @Composable get() = Color(LocalControllerTheme.current.panel)
val NexusOutline: Color @Composable get() = Color(LocalControllerTheme.current.outlineColor)
val NexusText: Color @Composable get() = Color(LocalControllerTheme.current.textColor)
val NexusMuted: Color @Composable get() = Color(LocalControllerTheme.current.mutedColor)
val NexusAccent2: Color @Composable get() = Color(LocalControllerTheme.current.accentSecondary)
val NexusViolet: Color @Composable get() = NexusAccent2

private fun nexusColorScheme(theme: ControllerTheme, accent: Color) = darkColorScheme(
    primary = accent,
    onPrimary = Color(theme.backgroundTop),
    primaryContainer = Color(theme.panel),
    onPrimaryContainer = Color(theme.textColor),
    secondary = Color(theme.accentSecondary),
    onSecondary = Color(theme.backgroundTop),
    secondaryContainer = Color(theme.panel),
    onSecondaryContainer = Color(theme.textColor),
    tertiary = NexusGreen,
    background = Color(theme.backgroundTop),
    onBackground = Color(theme.textColor),
    surface = Color(theme.backgroundBottom),
    onSurface = Color(theme.textColor),
    surfaceVariant = Color(theme.panel),
    onSurfaceVariant = Color(theme.mutedColor),
    outline = Color(theme.outlineColor),
    error = NexusRed,
    onError = Color(theme.backgroundTop)
)

@Composable
fun NexusTheme(
    accent: Color = Color(BuiltInThemes.midnightBlue.accent),
    theme: ControllerTheme = BuiltInThemes.midnightBlue,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalNexusAccent provides accent,
        LocalControllerTheme provides theme
    ) {
        MaterialTheme(
            colorScheme = nexusColorScheme(theme, accent),
            content = content
        )
    }
}

@Composable
fun NexusCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = NexusSurface),
        border = BorderStroke(1.dp, NexusOutline.copy(alpha = 0.75f))
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = NexusText)
                        if (!subtitle.isNullOrBlank()) {
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = NexusMuted)
                        }
                    }
                    if (trailing != null) trailing()
                }
                Spacer(Modifier.height(12.dp))
            }
            content()
        }
    }
}

@Composable
fun NexusCollapsibleCard(
    title: String,
    subtitle: String? = null,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = NexusSurface),
        border = BorderStroke(1.dp, NexusOutline.copy(alpha = 0.75f))
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = NexusText)
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = NexusMuted)
                    }
                }
                Icon(
                    imageVector = if (expanded) NexusIcons.ExpandLess else NexusIcons.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = LocalNexusAccent.current,
                    modifier = Modifier.size(22.dp)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), content = content)
            }
        }
    }
}

@Composable
fun NexusSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    onBackToGamepad: (() -> Unit)? = null
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onBackToGamepad != null) {
            androidx.compose.material3.IconButton(onClick = onBackToGamepad) {
                Icon(NexusIcons.ArrowBack, contentDescription = "Back to controller", tint = LocalNexusAccent.current)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = NexusText)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = NexusMuted, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
fun NexusChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: ImageVector? = null
) {
    val accent = LocalNexusAccent.current
    val selectedBg = if (selected) accent else NexusSurfaceHigh
    val fg = if (selected) Color(0xFF031018) else if (enabled) NexusText else NexusMuted.copy(alpha = 0.5f)
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(50),
        color = selectedBg,
        border = BorderStroke(1.dp, if (selected) accent else NexusOutline)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            if (leading != null) {
                Icon(leading, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(label, color = fg, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        }
    }
}

@Composable
fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { content() }
}

@Composable
fun StatusDot(color: Color, size: Int = 10) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun LabeledValue(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color? = null) {
    Column(modifier) {
        Text(label.uppercase(Locale.US), color = NexusMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp)
        Text(value, color = valueColor ?: NexusText, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun MetricTile(label: String, value: String, modifier: Modifier = Modifier, accent: Color? = null, hint: String? = null) {
    val tileAccent = accent ?: LocalNexusAccent.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = NexusSurfaceHigh,
        border = BorderStroke(1.dp, NexusOutline.copy(alpha = 0.8f))
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label.uppercase(Locale.US), color = NexusMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp)
            Text(value, color = tileAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (hint != null) Text(hint, color = NexusMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PrimaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    val accent = LocalNexusAccent.current
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp),
        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF031018))
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SecondaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, tint: Color? = null) {
    val actionTint = tint ?: LocalNexusAccent.current
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, if (enabled) actionTint.copy(alpha = 0.6f) else NexusOutline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (enabled) actionTint else NexusMuted)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

fun formatMetric(value: Double?, decimals: Int = 1, suffix: String = ""): String {
    if (value == null || value.isNaN() || value.isInfinite()) return "Unavailable"
    return String.format(Locale.US, "%.${decimals}f%s", value, suffix) + ""
}

fun formatPercent(value: Double?): String = if (value == null) "Unavailable" else String.format(Locale.US, "%.1f%%", value)

fun formatBytesOrUnavailable(bytes: Long?): String = if (bytes == null || bytes < 0) "Unavailable" else TransferManager.formatBytes(bytes)

fun formatBytesShort(bytes: Long): String = TransferManager.formatBytes(bytes)
