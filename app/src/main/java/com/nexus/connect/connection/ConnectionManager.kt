package com.nexus.connect.connection

import android.content.Context
import android.util.Base64
import com.nexus.connect.networking.ApiEndpoint
import com.nexus.connect.networking.DiscoveryClient
import com.nexus.connect.networking.NexusApi
import com.nexus.connect.networking.UdpControlClient
import com.nexus.connect.networking.UdpSessionParams
import com.nexus.connect.settings.NEXUS_PREFS
import com.nexus.connect.shared_protocol.AckPacket
import com.nexus.connect.shared_protocol.PadState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

enum class ConnectionPhase { IDLE, CONNECTING, CONNECTED, RECONNECTING, DISCONNECTED, ERROR }

data class ConnectionSnapshot(
    val phase: ConnectionPhase = ConnectionPhase.IDLE,
    /** HTTP session is paired and the token is accepted. */
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val host: String = "",
    val httpPort: Int = 8765,
    val udpPort: Int = 8766,
    val serverName: String = "NEXUS Engine",
    val serverVersion: String = "",
    val protocol: Int = 0,
    val deviceIdHex: String = "",
    val deviceName: String = "",
    val sessionId: Int = 0,
    /** Recent encrypted ACK received on the UDP controller channel. */
    val udpConnected: Boolean = false,
    /** Receiver reports this session as the active controller. */
    val sessionActive: Boolean = false,
    val gameRunning: Boolean = false,
    val bridgeReady: Boolean = false,
    val rttMs: Int? = null,
    val ackStatus: Int = 0,
    val pairedDevices: Int = 0,
    val lastError: String = "",
    val autoConnect: Boolean = true,
    val hasSavedPairing: Boolean = false,
    val manualPaused: Boolean = false
) {
    val hasServer: Boolean get() = host.isNotBlank()
    val statusLabel: String
        get() = when {
            udpConnected && sessionActive -> "Controller active"
            connected && udpConnected -> "Waiting for controller slot"
            connected -> "Paired — waiting for UDP"
            phase == ConnectionPhase.CONNECTING -> "Pairing…"
            phase == ConnectionPhase.RECONNECTING -> "Reconnecting…"
            hasSavedPairing && manualPaused -> "Disconnected"
            phase == ConnectionPhase.ERROR && lastError.isNotBlank() -> "Error"
            hasSavedPairing -> "Offline — retrying"
            else -> "Not connected"
        }
}

data class ActiveSession(
    val endpoint: ApiEndpoint,
    val udp: UdpSessionParams,
    val deviceIdHex: String,
    val deviceName: String,
    val httpPort: Int,
    val serverName: String,
    val serverVersion: String,
    val protocol: Int
)

data class PairResult(val success: Boolean, val message: String)
data class NormalizedAddress(val host: String, val port: Int)

/** Pure address normalizer shared by the connection manager and JVM tests. */
fun normalizeServerAddress(hostInput: String, portInput: String?, defaultPort: Int = 8765): NormalizedAddress? {
    var host = hostInput.trim()
    if (host.startsWith("http://", true)) host = host.substring(7)
    if (host.startsWith("https://", true)) host = host.substring(8)
    host = host.trimEnd('/')
    if (host.contains("/")) host = host.substringBefore("/")
    var port = portInput?.trim()?.toIntOrNull()
    if (!host.startsWith("[") && host.count { it == ':' } == 1) {
        val left = host.substringBefore(":")
        val right = host.substringAfter(":")
        val parsed = right.toIntOrNull() ?: return null
        if (left.isBlank()) return null
        host = left
        if (port == null) port = parsed
    }
    host = host.trim().removePrefix("[").removeSuffix("]")
    val finalPort = port ?: defaultPort
    if (host.isBlank() || host.any { it.isWhitespace() }) return null
    if (finalPort !in 1..65535) return null
    return NormalizedAddress(host, finalPort)
}

/**
 * Owns pairing, sliding-token session refresh, encrypted UDP control transport,
 * LAN discovery and automatic reconnection.
 */
class ConnectionManager(
    context: Context,
    private val api: NexusApi,
    val discovery: DiscoveryClient
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(NEXUS_PREFS, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = SecureRandom()
    private val refreshMutex = Mutex()
    private val transportLogGuard = AtomicBoolean(false)

    private var savedHost: String = prefs.getString(KEY_HOST, "") ?: ""
    private var savedPort: Int = prefs.getInt(KEY_PORT, DEFAULT_HTTP_PORT)
    private var savedUdpPort: Int = prefs.getInt(KEY_UDP_PORT, DEFAULT_UDP_PORT)
    @Volatile private var savedToken: String = prefs.getString(KEY_TOKEN, "") ?: ""
    private val deviceIdHex: String = prefs.getString(KEY_DEVICE_ID, null) ?: generateDeviceId()
    private var savedServerName: String = prefs.getString(KEY_SERVER_NAME, "NEXUS Engine") ?: "NEXUS Engine"
    private var savedServerVersion: String = prefs.getString(KEY_SERVER_VERSION, "") ?: ""
    @Volatile private var manualPaused: Boolean = prefs.getBoolean(KEY_MANUAL_PAUSED, false)
    @Volatile private var lastAckAt: Long = 0L
    @Volatile private var sessionStartedAt: Long = 0L
    @Volatile private var lastAttemptAt: Long = 0L
    @Volatile private var lastTransportLogAt: Long = 0L
    @Volatile private var udpRef: UdpControlClient? = null
    private val pairedDevices = MutableStateFlow(0)

    private val _snapshot = MutableStateFlow(buildInitialSnapshot())
    val snapshot: StateFlow<ConnectionSnapshot> = _snapshot
    private val _session = MutableStateFlow<ActiveSession?>(null)
    val session: StateFlow<ActiveSession?> = _session
    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs
    private val _discovered = MutableStateFlow<List<com.nexus.connect.networking.DiscoveredServer>>(emptyList())
    val discovered: StateFlow<List<com.nexus.connect.networking.DiscoveredServer>> = _discovered
    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning

    init {
        if (prefs.getString(KEY_DEVICE_ID, null) == null) {
            prefs.edit().putString(KEY_DEVICE_ID, deviceIdHex).apply()
        }
        if (savedToken.isNotBlank() && savedHost.isNotBlank()) {
            log("Saved pairing found for $savedHost:$savedPort")
        }
        scope.launch { maintenanceLoop() }
    }

    private fun generateDeviceId(): String {
        val bytes = ByteArray(8)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun buildInitialSnapshot(): ConnectionSnapshot {
        val hasPairing = savedToken.isNotBlank() && savedHost.isNotBlank()
        val auto = prefs.getBoolean(KEY_AUTO_CONNECT, true)
        val phase = when {
            !hasPairing -> ConnectionPhase.IDLE
            manualPaused || !auto -> ConnectionPhase.DISCONNECTED
            else -> ConnectionPhase.RECONNECTING
        }
        return ConnectionSnapshot(
            phase = phase, host = savedHost, httpPort = savedPort, udpPort = savedUdpPort,
            serverName = savedServerName, serverVersion = savedServerVersion,
            deviceIdHex = deviceIdHex,
            deviceName = prefs.getString(KEY_DEVICE_NAME, null) ?: defaultDeviceName(),
            autoConnect = auto, hasSavedPairing = hasPairing, manualPaused = manualPaused
        )
    }

    fun defaultDeviceName(): String {
        val name = try {
            android.os.Build.MODEL
        } catch (_: Exception) {
            ""
        }
        return if (name.isBlank()) "NEXUS Connect" else "NEXUS Connect (${name.take(24)})"
    }

    fun log(message: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        _logs.value = (_logs.value + "$stamp  $message").takeLast(120)
    }

    private fun update(transform: (ConnectionSnapshot) -> ConnectionSnapshot) {
        _snapshot.value = transform(_snapshot.value)
    }

    fun normalizeAddress(hostInput: String, portInput: String?): NormalizedAddress? =
        normalizeServerAddress(hostInput, portInput, DEFAULT_HTTP_PORT)

    private fun generateSessionKey(base64: String): ByteArray? = try {
        Base64.decode(base64, Base64.DEFAULT).takeIf { it.size == 32 }
    } catch (_: Exception) {
        null
    }

    private fun parseUnsignedHex(hex: String): Long? = try {
        java.lang.Long.parseUnsignedLong(hex.trim().removePrefix("0x"), 16)
    } catch (_: Exception) {
        null
    }

    suspend fun pair(hostInput: String, portInput: String?, pinInput: String, deviceNameInput: String): PairResult =
        withContext(Dispatchers.IO) {
            val address = normalizeAddress(hostInput, portInput)
                ?: return@withContext PairResult(false, "Enter a valid server IP/host and port (1-65535).")
            val pin = pinInput.trim()
            if (pin.length != 6 || pin.any { !it.isDigit() }) {
                return@withContext PairResult(false, "Enter the 6-digit PIN shown in NEXUS Engine.")
            }
            val name = deviceNameInput.trim().ifBlank { defaultDeviceName() }.take(48)
            prefs.edit().putString(KEY_DEVICE_NAME, name).apply()
            lastAttemptAt = System.currentTimeMillis()
            log("Pairing with ${address.host}:${address.port} as \"$name\"…")
            update {
                it.copy(
                    phase = ConnectionPhase.CONNECTING, connecting = true, host = address.host,
                    httpPort = address.port, lastError = "", deviceName = name, manualPaused = false
                )
            }
            val endpoint = ApiEndpoint(address.host, address.port, "")
            val body = JSONObject()
                .put("pin", pin)
                .put("device_id", deviceIdHex)
                .put("device_name", name)
            val result = api.post(endpoint, "/api/pair", body, auth = false)
            val obj = result.json()
            if (result.code == 200 && obj != null && obj.optString("token").isNotBlank()) {
                log("PIN accepted — secure session negotiated")
                applyNewSession(obj, address.host, address.port, name)
                val status = fetchServerStatus(address.host, address.port)
                if (status != null) {
                    savedServerName = status.optString("app", "NEXUS Engine")
                    savedServerVersion = status.optString("version", "")
                    prefs.edit()
                        .putString(KEY_SERVER_NAME, savedServerName)
                        .putString(KEY_SERVER_VERSION, savedServerVersion).apply()
                    update { it.copy(serverName = savedServerName, serverVersion = savedServerVersion) }
                }
                PairResult(true, "Paired with ${address.host}:${address.port}")
            } else {
                val message = result.errorMessage()
                log("Pairing failed: $message")
                restoreAfterFailedPair(message)
                PairResult(false, message)
            }
        }

    private fun restoreAfterFailedPair(message: String) {
        val hasPairing = savedToken.isNotBlank() && savedHost.isNotBlank()
        update {
            it.copy(
                connecting = false,
                phase = if (hasPairing) ConnectionPhase.RECONNECTING else ConnectionPhase.ERROR,
                lastError = message,
                host = if (hasPairing) savedHost else it.host,
                httpPort = if (hasPairing) savedPort else it.httpPort,
                udpPort = if (hasPairing) savedUdpPort else it.udpPort,
                hasSavedPairing = hasPairing
            )
        }
        if (hasPairing && !manualPaused) {
            scope.launch {
                delay(1200)
                if (_session.value == null && !_snapshot.value.connecting) establishSession(silent = true)
            }
        }
    }

    private fun fetchServerStatus(host: String, port: Int): JSONObject? {
        val res = api.get(ApiEndpoint(host, port, ""), "/api/status", auth = false)
        return if (res.code == 200) res.json() else null
    }

    /**
     * Parse the /api/pair or /api/session response, persist the sliding token,
     * create the UDP client and publish the active session.
     */
    private suspend fun applyNewSession(payload: JSONObject, host: String, port: Int, fallbackName: String) {
        val token = payload.optString("token")
        val sessionId = payload.optInt("session_id", 0)
        val key = generateSessionKey(payload.optString("session_key"))
        if (token.isBlank() || sessionId == 0 || key == null) {
            log("Server returned an invalid session payload")
            update { it.copy(connecting = false, phase = ConnectionPhase.ERROR, lastError = "Invalid session payload from server", connected = false) }
            return
        }
        val hex = payload.optString("device_id", deviceIdHex).ifBlank { deviceIdHex }
        val rawDeviceId = parseUnsignedHex(hex) ?: parseUnsignedHex(deviceIdHex) ?: 1L
        val deviceName = payload.optString("device_name", fallbackName).ifBlank { fallbackName }
        val udpPort = payload.optInt("udp_port", savedUdpPort).takeIf { it in 1..65535 } ?: savedUdpPort
        val protocol = payload.optInt("protocol", 0)

        // Tear down any previous UDP session without BYE: it is superseded.
        udpRef?.close()
        udpRef = null
        lastAckAt = 0L
        sessionStartedAt = System.currentTimeMillis()

        savedHost = host
        savedPort = port
        savedUdpPort = udpPort
        savedToken = token
        manualPaused = false
        prefs.edit()
            .putString(KEY_HOST, host)
            .putInt(KEY_PORT, port)
            .putInt(KEY_UDP_PORT, udpPort)
            .putString(KEY_TOKEN, token)
            .putString(KEY_DEVICE_ID, hex)
            .putString(KEY_DEVICE_NAME, deviceName)
            .putBoolean(KEY_MANUAL_PAUSED, false)
            .apply()

        val params = UdpSessionParams(host = host, port = udpPort, deviceId = rawDeviceId, sessionId = sessionId, key = key)
        val endpoint = ApiEndpoint(host, port, token)
        val serverName = savedServerName.ifBlank { "NEXUS Engine" }
        val active = ActiveSession(
            endpoint = endpoint, udp = params, deviceIdHex = hex, deviceName = deviceName,
            httpPort = port, serverName = serverName, serverVersion = savedServerVersion, protocol = protocol
        )

        lateinit var client: UdpControlClient
        client = UdpControlClient(
            scope = scope,
            onAck = { ack -> if (udpRef === client) handleAck(sessionId, ack) },
            onTransportError = { message -> if (udpRef === client) handleTransportError(sessionId, message) }
        )
        udpRef = client
        try {
            client.start(params)
        } catch (e: Exception) {
            udpRef = null
            client.close()
            _session.value = null
            log("Could not open UDP controller socket: ${e.message ?: "unknown error"}")
            update {
                it.copy(
                    phase = ConnectionPhase.ERROR, connected = false, connecting = false, udpConnected = false,
                    host = host, httpPort = port, udpPort = udpPort, serverName = serverName,
                    serverVersion = savedServerVersion, protocol = protocol, sessionId = sessionId,
                    deviceIdHex = hex, deviceName = deviceName, hasSavedPairing = true,
                    lastError = "UDP port $udpPort unavailable: ${e.message ?: "error"}"
                )
            }
            return
        }
        _session.value = active
        update {
            it.copy(
                phase = ConnectionPhase.CONNECTED, connected = true, connecting = false,
                host = host, httpPort = port, udpPort = udpPort, serverName = serverName,
                serverVersion = savedServerVersion, protocol = protocol, deviceIdHex = hex,
                deviceName = deviceName, sessionId = sessionId, udpConnected = false,
                sessionActive = false, gameRunning = false, bridgeReady = false, rttMs = null,
                ackStatus = 0, lastError = "", autoConnect = true, hasSavedPairing = true,
                manualPaused = false
            )
        }
        log("Session #$sessionId established with $host:$port (UDP $udpPort)")
    }

    private fun handleAck(sessionId: Int, ack: AckPacket) {
        val current = _session.value ?: return
        if (current.udp.sessionId != sessionId) return
        val now = System.currentTimeMillis()
        val first = lastAckAt == 0L
        lastAckAt = now
        val rtt = (now - ack.echoClientMs).coerceIn(0L, 9999L).toInt()
        if (first) log("UDP controller channel confirmed by receiver (ACK)")
        update {
            if (!it.connected || it.sessionId != sessionId) it else it.copy(
                udpConnected = true,
                sessionActive = ack.activeController,
                gameRunning = ack.gameRunning,
                bridgeReady = ack.bridgeReady,
                rttMs = rtt,
                ackStatus = ack.status,
                phase = ConnectionPhase.CONNECTED,
                lastError = ""
            )
        }
    }

    private fun handleTransportError(sessionId: Int, message: String) {
        if (_session.value?.udp?.sessionId != sessionId) return
        val now = System.currentTimeMillis()
        if (now - lastTransportLogAt > 2000) {
            lastTransportLogAt = now
            log("UDP transport warning: $message")
        }
        update { if (it.sessionId == sessionId) it.copy(udpConnected = false, sessionActive = false) else it }
    }

    /** Called by InputTransmitter for low-latency input and idle heartbeats. */
    fun sendState(state: PadState, heartbeat: Boolean): Boolean {
        val client = udpRef ?: return false
        if (_session.value == null) return false
        return client.sendState(state, heartbeat)
    }

    suspend fun resumeSaved(): PairResult = withContext(Dispatchers.IO) {
        if (savedToken.isBlank() || savedHost.isBlank()) {
            return@withContext PairResult(false, "No saved server. Pair with the PIN from NEXUS Engine first.")
        }
        manualPaused = false
        prefs.edit().putBoolean(KEY_MANUAL_PAUSED, false).apply()
        update { it.copy(manualPaused = false, hasSavedPairing = true, host = savedHost, httpPort = savedPort) }
        log("Reconnecting to saved server $savedHost:$savedPort…")
        val ok = establishSession(silent = false)
        if (ok) PairResult(true, "Connected to $savedHost:$savedPort") else PairResult(false, _snapshot.value.lastError.ifBlank { "Could not reach $savedHost:$savedPort" })
    }

    fun reconnectNow(silent: Boolean = true) {
        scope.launch { establishSession(silent = silent) }
    }

    private suspend fun establishSession(silent: Boolean): Boolean {
        if (!refreshMutex.tryLock()) return _session.value != null
        try {
            val token = savedToken
            if (token.isBlank() || savedHost.isBlank()) return false
            lastAttemptAt = System.currentTimeMillis()
            update {
                if (!silent) it.copy(
                    phase = if (it.connected) ConnectionPhase.CONNECTED else ConnectionPhase.CONNECTING,
                    connecting = !it.connected, lastError = "", manualPaused = false
                ) else it.copy(phase = if (it.connected) it.phase else ConnectionPhase.RECONNECTING, lastError = "")
            }
            val endpoint = ApiEndpoint(savedHost, savedPort, token)
            val result = api.post(endpoint, "/api/session", JSONObject(), auth = true)
            val obj = result.json()
            if (result.code == 200 && obj != null && obj.optString("session_key").isNotBlank()) {
                log("Session refreshed (${if (silent) "auto-reconnect" else "reconnect"})")
                applyNewSession(obj, savedHost, savedPort, _snapshot.value.deviceName.ifBlank { defaultDeviceName() })
                return true
            }
            if (result.code == 401 || result.code == 403) {
                log("Pairing token rejected or expired — pair again with a fresh PIN")
                clearSessionForExpiredToken("Pairing expired — pair again with a fresh PIN from NEXUS Engine.")
                return false
            }
            val message = if (result.code == 0) "NEXUS Engine is unreachable (${result.error ?: "network error"})" else result.errorMessage()
            if (_snapshot.value.lastError != message) log("Reconnect failed: $message")
            val stale = _session.value
            if (stale != null && result.code != 0) {
                // Server answered with a non-auth error. Keep the session only if UDP is healthy.
                update { it.copy(connecting = false, lastError = message) }
            } else {
                if (stale != null) stopUdpOnly()
                _session.value = null
                update {
                    it.copy(
                        phase = if (_snapshot.value.hasSavedPairing) ConnectionPhase.RECONNECTING else ConnectionPhase.ERROR,
                        connected = false, connecting = false, udpConnected = false, sessionActive = false,
                        gameRunning = false, bridgeReady = false, rttMs = null, lastError = message
                    )
                }
            }
            return false
        } catch (e: Exception) {
            log("Reconnect error: ${e.message ?: "unknown"}")
            update { it.copy(connecting = false, lastError = e.message ?: "Reconnect failed") }
            return false
        } finally {
            refreshMutex.unlock()
        }
    }

    private fun clearSessionForExpiredToken(message: String) {
        stopUdpOnly()
        _session.value = null
        savedToken = ""
        prefs.edit().putString(KEY_TOKEN, "").putBoolean(KEY_MANUAL_PAUSED, true).apply()
        manualPaused = true
        update {
            it.copy(
                phase = ConnectionPhase.ERROR, connected = false, connecting = false, udpConnected = false,
                sessionActive = false, gameRunning = false, bridgeReady = false, rttMs = null,
                hasSavedPairing = false, manualPaused = true, lastError = message
            )
        }
    }

    private fun stopUdpOnly() {
        val client = udpRef
        udpRef = null
        client?.close()
    }

    /** Manual safe disconnect: send BYE so the receiver releases every input immediately. */
    fun disconnect() {
        val client = udpRef
        udpRef = null
        if (client != null) {
            client.sendBye()
            client.close()
        }
        _session.value = null
        lastAckAt = 0L
        manualPaused = true
        prefs.edit().putBoolean(KEY_MANUAL_PAUSED, true).apply()
        log("Disconnected safely (BYE sent, controller inputs released)")
        update {
            it.copy(
                phase = ConnectionPhase.DISCONNECTED, connected = false, connecting = false,
                udpConnected = false, sessionActive = false, gameRunning = false, bridgeReady = false,
                rttMs = null, ackStatus = 0, manualPaused = true, lastError = ""
            )
        }
    }

    fun forgetServer() {
        val client = udpRef
        udpRef = null
        if (client != null) {
            client.sendBye()
            client.close()
        }
        _session.value = null
        lastAckAt = 0L
        savedToken = ""
        manualPaused = false
        prefs.edit()
            .putString(KEY_TOKEN, "")
            .putBoolean(KEY_MANUAL_PAUSED, false)
            .apply()
        log("Forgot saved pairing for $savedHost:$savedPort")
        update {
            it.copy(
                phase = ConnectionPhase.IDLE, connected = false, connecting = false, udpConnected = false,
                sessionActive = false, gameRunning = false, bridgeReady = false, rttMs = null,
                ackStatus = 0, hasSavedPairing = false, manualPaused = false, lastError = ""
            )
        }
    }

    fun setAutoConnect(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CONNECT, enabled).apply()
        update { it.copy(autoConnect = enabled) }
        if (enabled && savedToken.isNotBlank() && _session.value == null) {
            manualPaused = false
            prefs.edit().putBoolean(KEY_MANUAL_PAUSED, false).apply()
            update { it.copy(manualPaused = false) }
            reconnectNow(silent = true)
        }
    }

    /** Resume auto-connect after a transient network loss (used by Performance polling). */
    fun noteNetworkFailure() {
        if (savedToken.isBlank()) return
        if (_session.value == null && !manualPaused) reconnectNow(silent = true)
    }

    fun handleUnauthorizedFromPolling() {
        if (savedToken.isNotBlank()) {
            log("Server rejected session token during status poll")
            clearSessionForExpiredToken("Pairing expired — pair again with a fresh PIN from NEXUS Engine.")
        }
    }

    suspend fun fetchConnectState(): JSONObject? = withContext(Dispatchers.IO) {
        val active = _session.value ?: return@withContext null
        val result = api.get(active.endpoint, "/api/connect/state")
        if (result.code == 200) {
            val obj = result.json()
            if (obj != null) {
                val paired = obj.optInt("paired_devices", 0)
                if (paired != pairedDevices.value) pairedDevices.value = paired
                update {
                    if (!it.connected) it else it.copy(
                        pairedDevices = paired,
                        gameRunning = obj.optJSONObject("game") != null,
                        bridgeReady = it.bridgeReady && it.udpConnected && it.sessionActive
                    )
                }
            }
            obj
        } else {
            when (result.code) {
                401, 403 -> handleUnauthorizedFromPolling()
                0 -> noteNetworkFailure()
                else -> log("Status poll failed: ${result.errorMessage()}")
            }
            null
        }
    }

    suspend fun scanLan(): List<com.nexus.connect.networking.DiscoveredServer> {
        _scanning.value = true
        log("Scanning LAN for NEXUS Engine receivers (UDP $DISCOVERY_PORT)…")
        return try {
            val servers = discovery.scan()
            _discovered.value = servers
            log(if (servers.isEmpty()) "No NEXUS Engine receiver answered the discovery broadcast" else "Found ${servers.size} receiver(s) on the LAN")
            servers
        } finally {
            _scanning.value = false
        }
    }

    fun selectDiscovered(server: com.nexus.connect.networking.DiscoveredServer) {
        update { it.copy(host = server.host, httpPort = server.httpPort, udpPort = server.udpPort, serverName = server.appName, serverVersion = server.version) }
    }

    private suspend fun maintenanceLoop() {
        while (scope.isActive) {
            delay(1000)
            val now = System.currentTimeMillis()
            val active = _session.value
            val snap = _snapshot.value
            if (active != null) {
                val last = lastAckAt
                val silentFor = if (last == 0L) now - sessionStartedAt else now - last
                val threshold = if (last == 0L) 2800L else 4000L
                if (silentFor > threshold) {
                    // The UDP stream went silent. Refresh the session (new key + socket)
                    // unless an HTTP refresh is already in flight.
                    if (refreshMutex.tryLock()) {
                        refreshMutex.unlock()
                        log(if (last == 0L) "No UDP ACK received — refreshing controller session" else "Controller ACKs timed out — refreshing session")
                        establishSession(silent = true)
                    }
                }
            } else if (savedToken.isNotBlank() && !manualPaused && snap.autoConnect &&
                !snap.connecting && now - lastAttemptAt > 3500
            ) {
                establishSession(silent = true)
            }
        }
    }

    companion object {
        const val DEFAULT_HTTP_PORT = 8765
        const val DEFAULT_UDP_PORT = 8766
        const val DISCOVERY_PORT = 8767
        private const val KEY_HOST = "conn_host"
        private const val KEY_PORT = "conn_port"
        private const val KEY_UDP_PORT = "conn_udp_port"
        private const val KEY_TOKEN = "conn_token"
        private const val KEY_DEVICE_ID = "conn_device_id"
        private const val KEY_DEVICE_NAME = "conn_device_name"
        private const val KEY_SERVER_NAME = "conn_server_name"
        private const val KEY_SERVER_VERSION = "conn_server_version"
        private const val KEY_AUTO_CONNECT = "conn_auto_connect"
        private const val KEY_MANUAL_PAUSED = "conn_manual_paused"
    }
}
