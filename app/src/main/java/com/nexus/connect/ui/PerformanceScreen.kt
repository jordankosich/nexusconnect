package com.nexus.connect.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexus.connect.AppContainer
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PerformanceScreen(app: AppContainer, onBackToGamepad: () -> Unit = {}) {
    val accent = LocalNexusAccent.current
    val perfRepo = app.performanceRepository
    val perf by perfRepo.snapshot.collectAsStateWithLifecycle()
    val interval by perfRepo.intervalMs.collectAsStateWithLifecycle()
    val connection by app.connectionManager.snapshot.collectAsStateWithLifecycle()
    val profiles by app.profileRepository.profilesFlow.collectAsStateWithLifecycle()
    val activeProfileId by app.profileRepository.activeProfileId.collectAsStateWithLifecycle()
    val activeProfile = profiles.firstOrNull { it.id == activeProfileId }
    val scope = rememberCoroutineScope()
    val game = perf.game
    val metrics = perf.metrics

    Box(Modifier.fillMaxSize().background(NexusBg), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                NexusSectionHeader(
                    "Performance",
                    "Live, measured telemetry from NEXUS Engine. Unavailable sensors are labelled honestly.",
                    modifier = Modifier.weight(1f),
                    onBackToGamepad = onBackToGamepad
                )
                SecondaryAction("Refresh now", onClick = { scope.launch { perfRepo.pollNow() } }, enabled = connection.connected, icon = Icons.Rounded.Refresh)
            }

            if (!connection.connected) {
                NexusCard(title = "Waiting for NEXUS Engine", subtitle = "Live telemetry appears once this phone is paired and connected.") {
                    Text(
                        "Open Connection, pair with the PIN from NEXUS Engine, and launch a game. Nothing is estimated or simulated here — every value below comes from the receiver.",
                        color = NexusMuted, fontSize = 12.sp, lineHeight = 17.sp
                    )
                }
            }

            // Current game
            NexusCard(
                title = game?.title ?: "No game running",
                subtitle = if (game != null) {
                    listOfNotNull(
                        game.platform.takeIf { it.isNotBlank() },
                        game.emulator.takeIf { it.isNotBlank() },
                        "PID ${game.pid}".takeIf { game.pid > 0 },
                        if (game.native) "NEXUS native core" else "external emulator"
                    ).joinToString(" · ")
                } else "Emulator status: ${perf.emulatorStatus}"
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledValue("Emulator status", perf.emulatorStatus, Modifier.weight(1f))
                    LabeledValue("Paused", if (game == null) "—" else if (game.paused) "Yes" else "No", Modifier.weight(1f))
                    LabeledValue("Core input", if (game == null) "—" else if (game.inputActive) "Linked" else "Not linked", Modifier.weight(1f))
                    LabeledValue("Telemetry source", metrics?.source ?: "—", Modifier.weight(1f))
                }
            }

            // Metrics grid
            NexusCard(
                title = "Live metrics",
                subtitle = when {
                    metrics == null -> "No telemetry sample yet"
                    perf.lastUpdatedAt > 0 -> "Updated ${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(perf.lastUpdatedAt))}" + if (perf.polling) " · polling" else ""
                    else -> "Waiting for sample"
                }
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("FPS", formatMetric(metrics?.fps, 1), Modifier.weight(1f), accent = NexusGreen, hint = if (metrics?.fps == null) "Not reported" else "Native core runtime")
                    MetricTile("Frame time", formatMetric(metrics?.frameTimeMs, 2, " ms"), Modifier.weight(1f), accent = NexusGreen, hint = if (metrics?.frameTimeMs == null) "Not reported" else "Native core runtime")
                    MetricTile("CPU", formatPercent(metrics?.cpuPercent), Modifier.weight(1f), accent = accent, hint = if (metrics?.cpuPercent == null) "Not measured" else "Game/emulator process")
                    MetricTile("GPU", formatPercent(metrics?.gpuPercent), Modifier.weight(1f), accent = NexusAmber, hint = "Not exposed on Windows")
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        "Game RAM", formatBytesOrUnavailable(metrics?.memoryBytes), Modifier.weight(1f),
                        accent = NexusViolet, hint = if (metrics?.memoryBytes == null) "Not measured" else "Working set of emulator"
                    )
                    val sysTotal = metrics?.systemMemoryTotal
                    val sysAvail = metrics?.systemMemoryAvailable
                    MetricTile(
                        "System RAM",
                        if (sysAvail != null && sysTotal != null) "${formatBytesShort(sysAvail)} free" else "Unavailable",
                        Modifier.weight(1f), accent = NexusViolet,
                        hint = if (sysTotal != null) "of ${formatBytesShort(sysTotal)} physical" else "Not reported"
                    )
                    MetricTile(
                        "Frame budget", if (metrics?.frameTimeMs != null && metrics.frameTimeMs > 0.0) formatMetric(1000.0 / metrics.frameTimeMs, 1, " fps") else "Unavailable",
                        Modifier.weight(1f), accent = accent, hint = "Derived from frame time"
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "FPS and frame time are reported only by NEXUS native cores (NES, Game Boy, GBA). External emulators do not expose frame statistics, so those fields stay Unavailable. GPU load is not available from the dependency-free Windows telemetry and is never guessed. RAM is the emulator process working set.",
                    color = NexusMuted, fontSize = 11.sp, lineHeight = 15.sp
                )
                if (perf.error.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(perf.error, color = NexusAmber, fontSize = 11.sp)
                }
            }

            // Connection / profile / bridge
            NexusCard(title = "Session & adaptive profile", subtitle = connection.statusLabel) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledValue("Server", "${connection.host}:${connection.httpPort}", Modifier.weight(1f))
                    LabeledValue("Protocol", if (connection.protocol != 0) "v${connection.protocol}" else "—", Modifier.weight(1f))
                    LabeledValue("Round trip", connection.rttMs?.let { "$it ms" } ?: "—", Modifier.weight(1f))
                    LabeledValue("Paired phones", connection.pairedDevices.toString(), Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledValue("Input bridge", perf.controller?.let { "${it.sink} / ${it.mode}" } ?: if (connection.bridgeReady) "Ready" else "Idle", Modifier.weight(1f))
                    LabeledValue("Input packets", perf.controller?.let { it.packets.toString() } ?: "—", Modifier.weight(1f))
                    LabeledValue("Active controller", perf.controller?.deviceName?.ifBlank { "—" } ?: (connection.deviceName.ifBlank { "—" }), Modifier.weight(1f))
                    LabeledValue("Profile", activeProfile?.name ?: "Controller Default", Modifier.weight(1f), accent)
                }
                Spacer(Modifier.height(10.dp))
                Text("Polling interval", color = NexusMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                ChipRow {
                    listOf(1000L to "Every 1 s", 2000L to "Every 2 s", 5000L to "Every 5 s").forEach { (ms, label) ->
                        NexusChip(label, selected = interval == ms, onClick = { perfRepo.setInterval(ms) })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
