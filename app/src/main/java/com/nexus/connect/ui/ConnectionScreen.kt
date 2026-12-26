package com.nexus.connect.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexus.connect.AppContainer
import com.nexus.connect.connection.ConnectionManager
import com.nexus.connect.connection.ConnectionPhase
import kotlinx.coroutines.launch

@Composable
fun ConnectionScreen(app: AppContainer, onBackToGamepad: () -> Unit = {}) {
    val accent = LocalNexusAccent.current
    val manager = app.connectionManager
    val snapshot by manager.snapshot.collectAsStateWithLifecycle()
    val logs by manager.logs.collectAsStateWithLifecycle()
    val discovered by manager.discovered.collectAsStateWithLifecycle()
    val scanning by manager.scanning.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var host by rememberSaveable { mutableStateOf(snapshot.host.ifBlank { "" }) }
    var port by rememberSaveable { mutableStateOf(snapshot.httpPort.takeIf { it != ConnectionManager.DEFAULT_HTTP_PORT }?.toString() ?: "8765") }
    var deviceName by rememberSaveable { mutableStateOf(snapshot.deviceName.ifBlank { manager.defaultDeviceName() }) }
    var pin by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var scannedOnce by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(NexusBg), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            NexusSectionHeader(
                "Connection",
                "Pair securely with NEXUS Engine on your Wi-Fi, then control games over encrypted UDP.",
                onBackToGamepad = onBackToGamepad
            )

            // ---------------- Status card ----------------
            val statusColor = when {
                snapshot.udpConnected && snapshot.sessionActive -> NexusGreen
                snapshot.connected -> NexusAmber
                snapshot.phase == ConnectionPhase.CONNECTING || snapshot.phase == ConnectionPhase.RECONNECTING -> NexusAmber
                snapshot.phase == ConnectionPhase.ERROR -> NexusRed
                else -> NexusMuted
            }
            NexusCard(
                title = snapshot.statusLabel,
                subtitle = if (snapshot.hasServer) "${snapshot.host}:${snapshot.httpPort} · ${snapshot.serverName}" else "No server selected yet",
                trailing = { StatusDot(statusColor, 12) }
            ) {
                if (snapshot.lastError.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = NexusRed.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, NexusRed.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(snapshot.lastError, color = NexusRed, fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledValue("Device", snapshot.deviceName.ifBlank { manager.defaultDeviceName() }, Modifier.weight(1f))
                    LabeledValue("Session", if (snapshot.sessionId != 0) "#${snapshot.sessionId}" else "—", Modifier.weight(1f))
                    LabeledValue("Protocol", if (snapshot.protocol != 0) "v${snapshot.protocol}" else "—", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledValue("Encrypted UDP", if (snapshot.udpConnected) "Receiving ACKs on ${snapshot.udpPort}" else "Waiting on ${snapshot.udpPort}", Modifier.weight(1f), if (snapshot.udpConnected) NexusGreen else NexusText)
                    LabeledValue("Round trip", snapshot.rttMs?.let { "$it ms" } ?: "—", Modifier.weight(1f))
                    LabeledValue("Game input", if (snapshot.sessionActive) "Active controller" else if (snapshot.connected) "Standby" else "Off", Modifier.weight(1f), if (snapshot.sessionActive) NexusGreen else NexusMuted)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledValue("Game running", if (snapshot.gameRunning) "Yes" else "No", Modifier.weight(1f))
                    LabeledValue("Input bridge", if (snapshot.bridgeReady) "Ready" else "Idle", Modifier.weight(1f))
                    LabeledValue("Server", listOf(snapshot.serverName, snapshot.serverVersion).filter { it.isNotBlank() }.joinToString(" "), Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto-reconnect", color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Reconnect and re-key the UDP session after Wi-Fi drops.", color = NexusMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = snapshot.autoConnect,
                        onCheckedChange = { manager.setAutoConnect(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF031018), checkedTrackColor = accent)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (snapshot.hasSavedPairing) {
                        SecondaryAction(
                            if (snapshot.connecting) "Connecting…" else "Reconnect saved",
                            onClick = {
                                scope.launch {
                                    busy = true
                                    val r = manager.resumeSaved()
                                    message = r.message
                                    busy = false
                                }
                            },
                            enabled = !busy,
                            icon = Icons.Rounded.Refresh,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (snapshot.connected) {
                        SecondaryAction(
                            "Disconnect safely",
                            onClick = { message = "Session closed — BYE sent to release inputs."; manager.disconnect() },
                            icon = NexusIcons.LinkOff,
                            tint = NexusAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (snapshot.hasSavedPairing) {
                    Spacer(Modifier.height(8.dp))
                    SecondaryAction(
                        "Forget this server",
                        onClick = {
                            manager.forgetServer()
                            pin = ""
                            message = "Saved pairing removed from this phone."
                        },
                        tint = NexusRed,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // ---------------- Discovery ----------------
            NexusCard(
                title = "Find NEXUS Engine on your network",
                subtitle = "Broadcasts a discovery probe on UDP 8767 and lists receivers that answer."
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryAction(
                        if (scanning) "Scanning…" else "Scan LAN",
                        onClick = {
                            scope.launch {
                                scannedOnce = true
                                manager.scanLan()
                            }
                        },
                        enabled = !scanning,
                        icon = Icons.Rounded.Search
                    )
                    if (scanning) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = accent, strokeWidth = 2.dp)
                    }
                    Text(
                        when {
                            scanning -> "Listening for replies…"
                            discovered.isNotEmpty() -> "${discovered.size} receiver(s) found"
                            scannedOnce -> "No receiver answered — enter the IP manually below."
                            else -> "Make sure the phone and PC are on the same Wi-Fi."
                        },
                        color = NexusMuted, fontSize = 12.sp, modifier = Modifier.weight(1f)
                    )
                }
                if (discovered.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        discovered.forEach { server ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = NexusSurfaceHigh,
                                border = BorderStroke(1.dp, NexusOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${server.appName} ${server.version}", color = NexusText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        Text(
                                            "${server.host}:${server.httpPort} · ${server.hostName.ifBlank { "PC" }} · protocol v${server.protocol}",
                                            color = NexusMuted, fontSize = 11.sp
                                        )
                                    }
                                    SecondaryAction("Use", onClick = {
                                        manager.selectDiscovered(server)
                                        host = server.host
                                        port = server.httpPort.toString()
                                        message = "Selected ${server.host}:${server.httpPort} — enter the PIN to pair."
                                    })
                                }
                            }
                        }
                    }
                }
            }

            // ---------------- Manual / PIN pairing ----------------
            NexusCard(
                title = "Pair with PIN",
                subtitle = "Enter the 6-digit PIN shown in NEXUS Engine's Connect panel."
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = host, onValueChange = { host = it },
                        label = { Text("Server IP or hostname") },
                        placeholder = { Text("192.168.1.20") },
                        singleLine = true,
                        modifier = Modifier.weight(2.2f)
                    )
                    OutlinedTextField(
                        value = port, onValueChange = { value -> port = value.filter { it.isDigit() }.take(5) },
                        label = { Text("Port") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = deviceName, onValueChange = { deviceName = it.take(48) },
                    label = { Text("This phone's name in NEXUS Engine") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { value -> pin = value.filter { it.isDigit() }.take(6) },
                        label = { Text("6-digit PIN") },
                        placeholder = { Text("••••••") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryAction(
                        if (busy || snapshot.connecting) "Pairing…" else "Pair",
                        onClick = {
                            scope.launch {
                                busy = true
                                val result = manager.pair(host, port, pin, deviceName)
                                message = result.message
                                if (result.success) pin = ""
                                busy = false
                            }
                        },
                        enabled = !busy && !snapshot.connecting && host.isNotBlank() && pin.length == 6,
                        icon = NexusIcons.Link
                    )
                }
                if (message.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(message, color = if (snapshot.lastError.isNotBlank() && !snapshot.connected) NexusAmber else NexusMuted, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Security: each phone gets its own pairing token (1 hour sliding expiry). Controller datagrams are AES-256-GCM encrypted and authenticated with a per-session key; failed PIN guesses are rate limited. Use only on a trusted local network.",
                    color = NexusMuted, fontSize = 11.sp, lineHeight = 15.sp
                )
            }

            // ---------------- Diagnostics ----------------
            NexusCard(
                title = "Diagnostics",
                subtitle = "Session, discovery and reconnection log (${logs.size} entries).",
                trailing = {
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(logs.joinToString("\n")))
                    }) {
                        Icon(NexusIcons.ContentCopy, contentDescription = "Copy diagnostics", tint = NexusMuted)
                    }
                }
            ) {
                if (logs.isEmpty()) {
                    Text("No events yet.", color = NexusMuted, fontSize = 12.sp)
                } else {
                    Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF050912), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            logs.takeLast(22).reversed().forEach { line ->
                                Text(line, color = NexusMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, style = TextStyle(lineHeight = 14.sp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
