package com.nexus.connect.input

import com.nexus.connect.connection.ConnectionManager
import com.nexus.connect.controller.ControllerInputEngine
import com.nexus.connect.shared_protocol.PadState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Bridges the multi-touch controller engine to the encrypted UDP transport.
 *
 * State changes are flushed immediately on an 8 ms tick (about 120 Hz max).
 * While inputs are steady a HEARTBEAT is sent every 180 ms so the receiver's
 * 550 ms fail-safe watchdog never releases a held button.
 */
class InputTransmitter(
    private val connection: ConnectionManager,
    private val engine: ControllerInputEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val latest = AtomicReference(PadState())
    private val dirty = AtomicBoolean(false)
    @Volatile private var lastSentAt = 0L
    @Volatile private var lastSessionId = 0

    init {
        engine.onStateChanged = { state -> submit(state) }
        scope.launch {
            while (scope.isActive) {
                val active = connection.session.value
                if (active != null) {
                    val sessionId = active.udp.sessionId
                    if (sessionId != lastSessionId) {
                        lastSessionId = sessionId
                        lastSentAt = 0L
                        dirty.set(true)
                    }
                    val now = System.currentTimeMillis()
                    val changed = dirty.get()
                    if (changed || now - lastSentAt >= HEARTBEAT_MS) {
                        val state = latest.get()
                        val sent = connection.sendState(state, heartbeat = !changed)
                        if (sent) {
                            dirty.set(false)
                            lastSentAt = now
                        }
                    }
                } else {
                    lastSessionId = 0
                }
                delay(TICK_MS)
            }
        }
    }

    fun submit(state: PadState) {
        latest.set(state)
        dirty.set(true)
    }

    /** Current canonical state, also used by the reactive RGB mode. */
    fun currentState(): PadState = latest.get()

    companion object {
        const val TICK_MS = 8L
        const val HEARTBEAT_MS = 180L
    }
}
