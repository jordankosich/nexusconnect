package com.nexus.connect.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexus.connect.AppContainer
import com.nexus.connect.BuildConfig
import com.nexus.connect.controller.ButtonSlot
import com.nexus.connect.controller.CanonicalButton
import com.nexus.connect.controller.ConsoleType
import com.nexus.connect.controller.LayoutType
import com.nexus.connect.controller.buttonLabel
import com.nexus.connect.profiles.GameProfile
import com.nexus.connect.rgb.RgbMode
import com.nexus.connect.themes.BuiltInThemes
import com.nexus.connect.themes.ControllerTheme
import com.nexus.connect.themes.AUTO_THEME_ID
import com.nexus.connect.themes.effectiveThemeId
import java.util.Locale

@Composable
fun SettingsScreen(app: AppContainer) {
    val accent = LocalNexusAccent.current
    val config by app.controllerRepository.config.collectAsStateWithLifecycle()
    val themePreference by app.settingsRepository.controllerThemePreference.collectAsStateWithLifecycle()
    val rgb by app.rgbRepository.settings.collectAsStateWithLifecycle()
    val themes by app.themeRepository.themes.collectAsStateWithLifecycle()
    val profiles by app.profileRepository.profilesFlow.collectAsStateWithLifecycle()
    val activeProfileId by app.profileRepository.activeProfileId.collectAsStateWithLifecycle()
    val showGameInfo by app.settingsRepository.showGameInfo.collectAsStateWithLifecycle()
    val showGameArtBackground by app.settingsRepository.showGameArtBackground.collectAsStateWithLifecycle()
    val showGameBoxArt by app.settingsRepository.showGameBoxArt.collectAsStateWithLifecycle()
    val connection by app.connectionManager.snapshot.collectAsStateWithLifecycle()

    var message by remember { mutableStateOf("") }
    var editingTheme by remember { mutableStateOf<ControllerTheme?>(null) }
    var themeColorTarget by remember { mutableStateOf<ThemeColorTarget?>(null) }
    var rgbColorTarget by remember { mutableStateOf<String?>(null) }
    var mappingOpen by remember { mutableStateOf<String?>(null) }
    var newProfileName by rememberSaveable { mutableStateOf("") }
    var newProfileGame by rememberSaveable { mutableStateOf("") }
    var newProfileConsoleKey by rememberSaveable { mutableStateOf(ConsoleType.ALL.key) }
    val activeThemeId = effectiveThemeId(themePreference, config.themeId)
    val selectedTheme = themes.firstOrNull { it.id == activeThemeId } ?: BuiltInThemes.byId(activeThemeId)
    val activeProfile = profiles.firstOrNull { it.id == activeProfileId }

    // Color picker used by both the theme editor and RGB settings.
    themeColorTarget?.let { target ->
        ColorPickerDialog(
            title = "Theme color · ${target.label}",
            initialColor = target.color,
            onDismiss = { themeColorTarget = null },
            onConfirm = { picked ->
                editingTheme = editingTheme?.let { applyThemeColor(it, target.key, picked) }
                themeColorTarget = null
            }
        )
    }
    rgbColorTarget?.let { which ->
        ColorPickerDialog(
            title = if (which == "A") "RGB color A" else "RGB color B",
            initialColor = if (which == "A") rgb.colorA else rgb.colorB,
            onDismiss = { rgbColorTarget = null },
            onConfirm = { picked ->
                app.updateRgb { current -> if (which == "A") current.copy(colorA = picked) else current.copy(colorB = picked) }
                rgbColorTarget = null
            }
        )
    }

    Box(Modifier.fillMaxSize().background(NexusBg), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            NexusSectionHeader(
                "Settings",
                "Customize controller profiles, lighting, themes and analog feel. Theme preference is global unless Auto is selected."
            )
            if (message.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(message, color = NexusText, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                }
            }

            // ---------------- Controller overlay ----------------
            NexusCollapsibleCard(title = "Active profile", subtitle = activeProfile?.scopeLabel ?: "Controller Default", initiallyExpanded = true) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(activeProfile?.name ?: "Controller Default", color = accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "Game detection switches profiles automatically. Controller tweaks are saved per profile; fixed theme preference stays global.",
                            color = NexusMuted, fontSize = 11.sp, lineHeight = 15.sp
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    "Collapsible game info panel",
                    "Show the live game / FPS / CPU / GPU / RAM panel on the Controller tab. You can collapse it there with the chevron.",
                    showGameInfo
                ) { app.settingsRepository.setShowGameInfo(it) }
            }

            // ---------------- Themes & appearance ----------------
            NexusCollapsibleCard(
                title = "Themes & appearance",
                subtitle = "Choose a fixed theme or Auto to follow the active game profile. Dynamic RGB is configured separately below.",
                initiallyExpanded = true
            ) {
                SwitchRow(
                    "Blur game art behind controller",
                    "Use the active game's cover art as a dark ambient background.",
                    showGameArtBackground
                ) { app.settingsRepository.setShowGameArtBackground(it) }
                SwitchRow(
                    "Show centered game box art",
                    "Show box art above the controller controls with the scrolling title beneath it.",
                    showGameBoxArt
                ) { app.settingsRepository.setShowGameBoxArt(it) }
                Spacer(Modifier.height(8.dp))
                if (editingTheme == null) {
                    ChipRow {
                        NexusChip(
                            "Auto",
                            selected = themePreference == AUTO_THEME_ID,
                            onClick = {
                                app.settingsRepository.setControllerThemePreference(AUTO_THEME_ID)
                                message = "Theme will follow the active game profile."
                            }
                        )
                        themes.forEach { theme ->
                            NexusChip(theme.name, selected = activeThemeId == theme.id, onClick = {
                                if (themePreference != AUTO_THEME_ID) {
                                    app.settingsRepository.setControllerThemePreference(theme.id)
                                }
                                app.updateController { cfg -> cfg.copy(themeId = theme.id) }
                                message = if (themePreference == AUTO_THEME_ID) {
                                    "Set \"${theme.name}\" for ${activeProfile?.name ?: "the active profile"}."
                                } else {
                                    "Applied theme \"${theme.name}\" as your fixed preference."
                                }
                            })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PrimaryAction(
                            if (selectedTheme.builtIn) "Duplicate & customize" else "Edit custom theme",
                            onClick = {
                                editingTheme = if (selectedTheme.builtIn) {
                                    selectedTheme.copy(
                                        id = "custom_${System.currentTimeMillis()}",
                                        name = (selectedTheme.name + " Custom").take(32),
                                        builtIn = false
                                    )
                                } else selectedTheme
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (!selectedTheme.builtIn) {
                            SecondaryAction(
                                "New copy",
                                onClick = {
                                    editingTheme = selectedTheme.copy(
                                        id = "custom_${System.currentTimeMillis()}",
                                        name = (selectedTheme.name + " Copy").take(32),
                                        builtIn = false
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Theme: ${selectedTheme.name} · ${selectedTheme.buttonShape.displayName} buttons · ${(selectedTheme.buttonSizeScale * 100).toInt()}% size · glow ${if (selectedTheme.glow) "on" else "off"}",
                        color = NexusMuted, fontSize = 11.sp
                    )
                    Text(
                        "Button positions are edited visually on the Controller tab with “Edit layout” and are saved per profile.",
                        color = NexusMuted, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ThemeSwatch("Panel", selectedTheme.panel, Modifier.weight(1f))
                        ThemeSwatch("Accent", selectedTheme.accent, Modifier.weight(1f))
                        ThemeSwatch("South", selectedTheme.faceSouth, Modifier.weight(1f))
                        ThemeSwatch("East", selectedTheme.faceEast, Modifier.weight(1f))
                        ThemeSwatch("West", selectedTheme.faceWest, Modifier.weight(1f))
                        ThemeSwatch("North", selectedTheme.faceNorth, Modifier.weight(1f))
                    }
                } else {
                    val working = editingTheme!!
                    val isExistingCustom = themes.any { it.id == working.id && !it.builtIn }
                    ThemeEditorCard(
                        theme = working,
                        isExistingCustom = isExistingCustom,
                        onChange = { editingTheme = it },
                        onPickColor = { themeColorTarget = it },
                        onSave = {
                            val saved = app.themeRepository.upsertCustom(working)
                            if (themePreference != AUTO_THEME_ID) {
                                app.settingsRepository.setControllerThemePreference(saved.id)
                            }
                            app.updateController { cfg -> cfg.copy(themeId = saved.id) }
                            editingTheme = null
                            message = "Saved custom theme \"${saved.name}\" and applied it to the active profile."
                        },
                        onCancel = { editingTheme = null },
                        onDelete = {
                            if (app.themeRepository.deleteCustom(working.id)) {
                                if (themePreference == working.id) {
                                    app.settingsRepository.setControllerThemePreference(BuiltInThemes.midnightBlue.id)
                                }
                                if (config.themeId == working.id) {
                                    app.updateController { cfg -> cfg.copy(themeId = BuiltInThemes.midnightBlue.id) }
                                }
                                editingTheme = null
                                message = "Deleted custom theme \"${working.name}\"."
                            }
                        }
                    )
                }
            }

            // ---------------- RGB lighting ----------------
            NexusCollapsibleCard(
                title = "RGB lighting",
                subtitle = "Optional and efficient: Off/Static schedule no animation frames; Cycle/Breathing animate only while the Controller tab is visible."
            ) {
                SwitchRow(
                    "Enable RGB lighting",
                    if (rgb.enabled) "Lighting is active (${rgb.mode.displayName})." else "Lighting is off — zero animation work to save battery.",
                    rgb.enabled
                ) { enabled -> app.updateRgb { current -> current.copy(enabled = enabled) } }
                if (rgb.enabled) {
                    Spacer(Modifier.height(6.dp))
                    ChipRow {
                        RgbMode.entries.forEach { mode ->
                            NexusChip(mode.displayName, selected = rgb.mode == mode, onClick = {
                                app.updateRgb { current -> current.copy(mode = mode) }
                            })
                        }
                    }
                    if (rgb.mode == RgbMode.STATIC || rgb.mode == RgbMode.BREATHING || rgb.mode == RgbMode.REACTIVE) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            RgbSwatch(
                                "Color A", rgb.colorA,
                                if (rgb.mode == RgbMode.STATIC) "Primary color" else "First color in blend",
                                Modifier.weight(1f)
                            ) { rgbColorTarget = "A" }
                            if (rgb.mode != RgbMode.STATIC) {
                                RgbSwatch("Color B", rgb.colorB, "Second color in blend", Modifier.weight(1f)) { rgbColorTarget = "B" }
                            }
                        }
                    }
                    if (rgb.mode != RgbMode.OFF) {
                        Spacer(Modifier.height(6.dp))
                        if (rgb.mode == RgbMode.CYCLE || rgb.mode == RgbMode.BREATHING || rgb.mode == RgbMode.REACTIVE) {
                            EditorSlider(
                                "Animation speed", rgb.speed, 0f..1f,
                                "${(rgb.speed * 100).toInt()}%"
                            ) { value -> app.updateRgb { current -> current.copy(speed = value) } }
                        }
                        EditorSlider(
                            "Brightness", rgb.brightness, 0.05f..1f,
                            "${(rgb.brightness * 100).toInt()}%"
                        ) { value -> app.updateRgb { current -> current.copy(brightness = value) } }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when (rgb.mode) {
                            RgbMode.OFF -> "RGB mode is Off. Controller accents use the active theme colors."
                            RgbMode.CYCLE -> "Smooth hue cycling across the accent glow, pressed controls and sticks."
                            RgbMode.BREATHING -> "Slowly breathes between Color A and Color B."
                            RgbMode.STATIC -> "Solid Color A tint at your chosen brightness."
                            RgbMode.REACTIVE -> "Accent brightens toward Color A/B while any control is pressed or a stick is moved."
                        },
                        color = NexusMuted, fontSize = 11.sp, lineHeight = 15.sp
                    )
                }
            }

            // ---------------- Layout & mapping ----------------
            NexusCollapsibleCard(title = "Controller layout & button mapping", subtitle = "All three visual languages output the same canonical button bits to NEXUS Engine.") {
                ChipRow {
                    LayoutType.entries.forEach { layout ->
                        NexusChip(layout.displayName, selected = config.layout == layout, onClick = {
                            app.updateController { cfg -> cfg.copy(layout = layout) }
                        })
                    }
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow("Haptic feedback", "Short vibration when a new digital button is pressed.", config.haptics) { enabled ->
                    app.updateController { cfg -> cfg.copy(haptics = enabled) }
                }
                Spacer(Modifier.height(6.dp))
                Text("Physical → canonical remapping", color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("Tap a target to change which canonical button a physical slot sends. The analog sticks and D-pad are fixed controls; L2/R2 send analog triggers and their digital bit.", color = NexusMuted, fontSize = 11.sp, lineHeight = 15.sp)
                Spacer(Modifier.height(6.dp))
                ButtonSlot.entries.forEach { slot ->
                    val currentBit = config.targetBit(slot)
                    val currentCanon = CanonicalButton.entries.firstOrNull { it.bit == currentBit } ?: slot.canonical
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(slot.canonical.displayName, color = NexusText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("On-screen label: ${buttonLabel(config.layout, slot)}", color = NexusMuted, fontSize = 10.5.sp)
                        }
                        Box {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = NexusSurfaceHigh,
                                border = BorderStroke(1.dp, if (currentBit != slot.canonical.bit) accent.copy(alpha = 0.7f) else NexusOutline),
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                    mappingOpen = if (mappingOpen == slot.key) null else slot.key
                                }
                            ) {
                                Text(
                                    currentCanon.displayName,
                                    color = if (currentBit != slot.canonical.bit) accent else NexusText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                            DropdownMenu(expanded = mappingOpen == slot.key, onDismissRequest = { mappingOpen = null }) {
                                CanonicalButton.entries.forEach { candidate ->
                                    DropdownMenuItem(
                                        text = { Text(candidate.displayName, color = if (candidate.bit == currentBit) accent else NexusText) },
                                        onClick = {
                                            mappingOpen = null
                                            app.updateController { cfg -> cfg.copy(mapping = cfg.mapping + (slot.key to candidate.bit)) }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SecondaryAction("Reset mapping", onClick = {
                        app.updateController { cfg -> cfg.copy(mapping = com.nexus.connect.controller.ControllerConfig.defaultMapping()) }
                        message = "Button mapping reset to the standard layout."
                    }, modifier = Modifier.weight(1f))
                    SecondaryAction("Reset positions", onClick = {
                        app.updateController { cfg -> cfg.copy(layoutOffsets = emptyMap()) }
                        message = "On-screen control positions reset."
                    }, modifier = Modifier.weight(1f))
                }
            }

            // ---------------- Analog tuning ----------------
            NexusCollapsibleCard(
                title = "Analog & trigger tuning",
                subtitle = "Touch sticks are self-centering; calibration here sets the dead zones, response curve and trigger travel."
            ) {
                EditorSlider(
                    "Left stick dead zone", config.leftDeadZone, 0f..0.5f,
                    "${(config.leftDeadZone * 100).toInt()}%"
                ) { value -> app.updateController { cfg -> cfg.copy(leftDeadZone = value) } }
                EditorSlider(
                    "Right stick dead zone", config.rightDeadZone, 0f..0.5f,
                    "${(config.rightDeadZone * 100).toInt()}%"
                ) { value -> app.updateController { cfg -> cfg.copy(rightDeadZone = value) } }
                EditorSlider(
                    "Stick sensitivity", config.sensitivity, 0.25f..1.5f,
                    String.format(Locale.US, "%.2f×", config.sensitivity)
                ) { value -> app.updateController { cfg -> cfg.copy(sensitivity = value) } }
                EditorSlider(
                    "Trigger sensitivity", config.triggerSensitivity, 0.25f..1.5f,
                    String.format(Locale.US, "%.2f×", config.triggerSensitivity)
                ) { value -> app.updateController { cfg -> cfg.copy(triggerSensitivity = value) } }
                Spacer(Modifier.height(4.dp))
                SecondaryAction(
                    "Reset analog calibration",
                    onClick = {
                        app.updateController { cfg ->
                            cfg.copy(leftDeadZone = 0.12f, rightDeadZone = 0.12f, sensitivity = 1f, triggerSensitivity = 1f)
                        }
                        message = "Analog dead zones, sensitivity and trigger travel reset to defaults."
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // ---------------- Adaptive profiles ----------------
            NexusCollapsibleCard(
                title = "Adaptive per-game profiles",
                subtitle = "Default profiles exist for every console. When NEXUS Engine reports a running game, the matching game profile wins, then the console default, then Controller Default."
            ) {
                Text("Profiles", color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                val fallbackCount = profiles.count { it.console == ConsoleType.ALL && it.gameName.isBlank() }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    profiles.forEach { profile ->
                        val isActive = profile.id == activeProfileId
                        val canDelete = profiles.size > 1 && (
                            !(profile.console == ConsoleType.ALL && profile.gameName.isBlank()) || fallbackCount > 1
                        )
                        ProfileRow(
                            profile = profile, active = isActive, canDelete = canDelete,
                            onApply = {
                                app.applyProfile(profile.id)
                                message = "Applied profile \"${profile.name}\"."
                            },
                            onDelete = {
                                if (app.profileRepository.deleteProfile(profile.id)) message = "Deleted profile \"${profile.name}\"."
                                else message = "Cannot delete the only fallback profile."
                            }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Create a profile from current settings", color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = newProfileName, onValueChange = { newProfileName = it.take(40) },
                    label = { Text("Profile name") }, placeholder = { Text("e.g. Mario Kart — relaxed sticks") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = newProfileGame, onValueChange = { newProfileGame = it.take(80) },
                    label = { Text("Game title (optional)") }, placeholder = { Text("Blank = default for the selected console") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text("Console", color = NexusMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                ChipRow {
                    ConsoleType.entries.forEach { console ->
                        NexusChip(console.displayName, selected = newProfileConsoleKey == console.key, onClick = { newProfileConsoleKey = console.key })
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    PrimaryAction(
                        "Save as profile",
                        onClick = {
                            val console = ConsoleType.fromKey(newProfileConsoleKey)
                            val saved = app.profileRepository.saveAsProfile(newProfileName, newProfileGame, console)
                            message = if (saved.gameName.isBlank()) {
                                "Saved \"${saved.name}\" as the default profile for ${saved.console.displayName}."
                            } else {
                                "Saved \"${saved.name}\" for ${saved.gameName}. It applies automatically when that game is detected."
                            }
                            newProfileName = ""
                            newProfileGame = ""
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryAction(
                        "Reset all profiles",
                        onClick = {
                            app.profileRepository.resetDefaults()
                            message = "All profiles reset to built-in console defaults."
                        },
                        tint = NexusAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // ---------------- About & permissions ----------------
            NexusCollapsibleCard(title = "About NEXUS Connect", subtitle = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · protocol v2") {
                LabeledValue("Application ID", BuildConfig.APPLICATION_ID)
                Spacer(Modifier.height(6.dp))
                LabeledValue("This phone's device id", connection.deviceIdHex.ifBlank { "—" })
                Spacer(Modifier.height(6.dp))
                LabeledValue("Connected server", if (connection.hasServer) "${connection.host}:${connection.httpPort}" else "Not paired")
                Spacer(Modifier.height(10.dp))
                Text("Permissions requested", color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                val permissions = listOf(
                    "INTERNET — pair with, control and transfer games to NEXUS Engine on your LAN.",
                    "ACCESS_NETWORK_STATE — detect Wi-Fi connectivity for auto-reconnect.",
                    "ACCESS_WIFI_STATE & CHANGE_WIFI_MULTICAST_STATE — send/receive LAN discovery broadcasts.",
                    "VIBRATE — optional haptic feedback on button presses."
                )
                permissions.forEach { line ->
                    Row(Modifier.padding(vertical = 2.dp)) {
                        Text("•", color = accent, fontSize = 12.sp)
                        Spacer(Modifier.width(6.dp))
                        Text(line, color = NexusMuted, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "No storage, location, camera or microphone permission is requested. Phone games are read only through Android's document picker. NEXUS Connect contains no bundled ROMs or BIOS files and uses its own key-mark icon, distinct from NEXUS Engine's check-engine branding.",
                    color = NexusMuted, fontSize = 11.sp, lineHeight = 15.sp
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ThemeSwatch(label: String, color: Long, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(color.toInt()))
        )
        Spacer(Modifier.height(3.dp))
        Text(label, color = NexusMuted, fontSize = 9.sp)
    }
}

@Composable
private fun RgbSwatch(label: String, color: Long, hint: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = NexusSurfaceHigh,
        border = BorderStroke(1.dp, NexusOutline)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
            Box(
                Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(color.toInt()))
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(label, color = NexusText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(hint, color = NexusMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ProfileRow(
    profile: GameProfile,
    active: Boolean,
    canDelete: Boolean,
    onApply: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = LocalNexusAccent.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) NexusSurfaceHigh else NexusSurface,
        border = BorderStroke(1.dp, if (active) accent.copy(alpha = 0.55f) else NexusOutline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(profile.name, color = NexusText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        profile.scopeLabel + " · ${profile.controller.layout.displayName} · ${profile.controller.themeId}",
                        color = NexusMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (active) {
                    Pill("Active", NexusGreen)
                } else {
                    SecondaryAction("Apply", onClick = onApply)
                }
                if (canDelete) {
                    Spacer(Modifier.width(4.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Transparent,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onDelete)
                    ) {
                        Text("Delete", color = NexusRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
                    }
                }
            }
        }
    }
}
