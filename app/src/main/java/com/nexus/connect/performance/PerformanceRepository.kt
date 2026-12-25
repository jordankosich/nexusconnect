package com.nexus.connect.performance

import com.nexus.connect.connection.ConnectionManager
import com.nexus.connect.networking.artworkUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

data class GameInfo(
    val id: Int,
    val title: String,
    val platform: String,
    val emulator: String,
    val native: Boolean,
    val pid: Int,
    val paused: Boolean,
    val inputActive: Boolean,
    val coverUrl: String? = null
)

data class MetricsData(
    val fps: Double?,
    val frameTimeMs: Double?,
    val cpuPercent: Double?,
    val gpuPercent: Double?,
    val memoryBytes: Long?,
    val systemMemoryTotal: Long?,
    val systemMemoryAvailable: Long?,
    val source: String,
    val collectedAtMs: Long
)

data class ControllerTelemetry(
    val connected: Boolean,
    val deviceName: String,
    val packets: Int,
    val sink: String,
    val mode: String
)

data class PerformanceSnapshot(
    val connected: Boolean = false,
    val game: GameInfo? = null,
    val emulatorStatus: String = "idle",
    val metrics: MetricsData? = null,
    val controller: ControllerTelemetry? = null,
    val pairedDevices: Int = 0,
    val lastUpdatedAt: Long = 0L,
    val error: String = "",
    val polling: Boolean = false
)

/**
 * Polls /api/connect/state while a session is connected. Every metric is shown
 * exactly as reported by NEXUS Engine; missing/null values stay null so the UI
 * can say "Unavailable" instead of inventing a number.
 */
class PerformanceRepository(private val connection: ConnectionManager) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _snapshot = MutableStateFlow(PerformanceSnapshot())
    val snapshot: StateFlow<PerformanceSnapshot> = _snapshot
    private val _intervalMs = MutableStateFlow(1000L)
    val intervalMs: StateFlow<Long> = _intervalMs
    private val inFlight = AtomicBoolean(false)

    init {
        scope.launch {
            while (scope.isActive) {
                if (connection.session.value != null) poll()
                else if (_snapshot.value != PerformanceSnapshot()) _snapshot.value = PerformanceSnapshot()
                delay(_intervalMs.value)
            }
        }
    }

    fun setInterval(ms: Long) {
        _intervalMs.value = ms.coerceIn(500L, 5000L)
    }

    suspend fun pollNow() {
        if (connection.session.value == null) return
        poll()
    }

    private suspend fun poll() {
        if (!inFlight.compareAndSet(false, true)) return
        try {
            if (connection.session.value == null) {
                _snapshot.value = PerformanceSnapshot()
                return
            }
            _snapshot.value = _snapshot.value.copy(polling = true)
            val obj = connection.fetchConnectState()
            if (obj == null) {
                if (connection.session.value == null) _snapshot.value = PerformanceSnapshot()
                else _snapshot.value = _snapshot.value.copy(
                    polling = false, error = "Waiting for telemetry from NEXUS Engine…"
                )
                return
            }
            _snapshot.value = parse(obj)
        } catch (e: Exception) {
            _snapshot.value = _snapshot.value.copy(
                polling = false, error = e.message ?: "Telemetry poll failed"
            )
        } finally {
            inFlight.set(false)
        }
    }

    private fun parse(obj: JSONObject): PerformanceSnapshot {
        val gameObj = obj.optJSONObject("game")
        val game = gameObj?.let {
            GameInfo(
                id = it.optInt("id", 0),
                title = it.optString("title", "Unknown game").ifBlank { "Unknown game" },
                platform = it.optString("platform", ""),
                emulator = it.optString("emulator", ""),
                native = it.optBoolean("native", false),
                pid = it.optInt("pid", 0),
                paused = it.optBoolean("paused", false),
                inputActive = it.optBoolean("input_active", false),
                coverUrl = it.artworkUrl()
            )
        }
        val mObj = obj.optJSONObject("metrics")
        val metrics = mObj?.let {
            MetricsData(
                fps = nullableDouble(it, "fps"),
                frameTimeMs = nullableDouble(it, "frame_time_ms"),
                cpuPercent = nullableDouble(it, "cpu_percent"),
                gpuPercent = nullableDouble(it, "gpu_percent"),
                memoryBytes = nullableLong(it, "memory_bytes"),
                systemMemoryTotal = nullableLong(it, "system_memory_total"),
                systemMemoryAvailable = nullableLong(it, "system_memory_available"),
                source = it.optString("source", "none"),
                collectedAtMs = it.optLong("collected_at_ms", 0L)
            )
        }
        val cObj = obj.optJSONObject("controller")
        val controller = cObj?.let {
            ControllerTelemetry(
                connected = it.optBoolean("connected", false),
                deviceName = it.optString("device_name", ""),
                packets = it.optInt("packets", 0),
                sink = it.optString("sink", "idle"),
                mode = it.optString("mode", "none")
            )
        }
        return PerformanceSnapshot(
            connected = true,
            game = game,
            emulatorStatus = obj.optString("emulator_status", if (game != null) "running" else "idle"),
            metrics = metrics,
            controller = controller,
            pairedDevices = obj.optInt("paired_devices", 0),
            lastUpdatedAt = System.currentTimeMillis(),
            error = "",
            polling = false
        )
    }

    private fun nullableDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.optDouble(key, Double.NaN)
        return if (value.isNaN() || value.isInfinite()) null else value
    }

    private fun nullableLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return try {
            obj.getLong(key)
        } catch (_: Exception) {
            null
        }
    }
}
