package com.nexus.connect.networking

import com.nexus.connect.shared_protocol.AckPacket
import com.nexus.connect.shared_protocol.PacketCodec
import com.nexus.connect.shared_protocol.PadState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger

data class UdpSessionParams(
    val host: String,
    val port: Int,
    val deviceId: Long,
    val sessionId: Int,
    val key: ByteArray
)

/**
 * Encrypted low-latency controller transport.
 *
 * Each [start] creates a fresh UDP socket and sequence counter. Input packets are
 * AES-256-GCM sealed with the session key negotiated during pairing / refresh,
 * and the server replies with an encrypted ACK used for latency and game status.
 */
class UdpControlClient(
    private val scope: CoroutineScope,
    private val onAck: (AckPacket) -> Unit,
    private val onTransportError: (String) -> Unit
) {
    @Volatile private var socket: DatagramSocket? = null
    @Volatile private var params: UdpSessionParams? = null
    @Volatile private var running: Boolean = false
    private val sequence = AtomicInteger(0)
    private val sendLock = Any()
    private var receiveJob: Job? = null

    val isRunning: Boolean get() = running

    fun start(newParams: UdpSessionParams) {
        synchronized(sendLock) {
            closeLocked()
            val s = DatagramSocket()
            s.connect(InetAddress.getByName(newParams.host), newParams.port)
            s.soTimeout = 400
            socket = s
            params = newParams
            running = true
            sequence.set(0)
        }
        receiveJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(2048)
            while (isActive && running) {
                val s = socket ?: break
                val p = params ?: break
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    s.receive(packet)
                    if (packet.length <= 0) continue
                    val bytes = buffer.copyOfRange(0, packet.length)
                    val ack = PacketCodec.decodeAck(p.key, p.sessionId, bytes) ?: continue
                    onAck(ack)
                } catch (_: SocketTimeoutException) {
                    // Idle socket: keep waiting for ACKs.
                } catch (e: SocketException) {
                    if (running) onTransportError(e.message ?: "UDP socket closed")
                    break
                } catch (e: Exception) {
                    if (running) onTransportError(e.message ?: "UDP receive error")
                }
            }
        }
    }

    /** Send an encrypted INPUT (type 1) or HEARTBEAT (type 2) packet. */
    fun sendState(state: PadState, heartbeat: Boolean = false): Boolean {
        synchronized(sendLock) {
            val s = socket ?: return false
            val p = params ?: return false
            if (!running) return false
            val seq = sequence.incrementAndGet()
            val type = if (heartbeat) PacketCodec.TYPE_HEARTBEAT else PacketCodec.TYPE_INPUT
            val plain = PacketCodec.encodePadPacket(
                type, p.deviceId, p.sessionId, seq, System.currentTimeMillis(), state
            )
            val datagram = PacketCodec.seal(p.key, p.sessionId, plain)
            return try {
                s.send(DatagramPacket(datagram, datagram.size))
                true
            } catch (e: Exception) {
                onTransportError(e.message ?: "UDP send failed")
                false
            }
        }
    }

    /** Send BYE using the next sequence number so the receiver releases inputs immediately. */
    fun sendBye(): Boolean {
        synchronized(sendLock) {
            val s = socket ?: return false
            val p = params ?: return false
            if (!running) return false
            return try {
                val seq = sequence.incrementAndGet()
                val plain = PacketCodec.encodePadPacket(
                    PacketCodec.TYPE_BYE, p.deviceId, p.sessionId, seq, System.currentTimeMillis(), PadState()
                )
                val datagram = PacketCodec.seal(p.key, p.sessionId, plain)
                s.send(DatagramPacket(datagram, datagram.size))
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun close() {
        synchronized(sendLock) { closeLocked() }
    }

    private fun closeLocked() {
        running = false
        receiveJob?.cancel()
        receiveJob = null
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        socket = null
        params = null
    }
}
