package com.nexus.connect.shared_protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Canonical controller buttons shared by every visual layout. */
object PadButton {
    const val SOUTH = 1 shl 0
    const val EAST = 1 shl 1
    const val WEST = 1 shl 2
    const val NORTH = 1 shl 3
    const val L1 = 1 shl 4
    const val R1 = 1 shl 5
    const val L2 = 1 shl 6
    const val R2 = 1 shl 7
    const val L3 = 1 shl 8
    const val R3 = 1 shl 9
    const val SELECT = 1 shl 10
    const val START = 1 shl 11
    const val HOME = 1 shl 12
    const val DPAD_UP = 1 shl 13
    const val DPAD_DOWN = 1 shl 14
    const val DPAD_LEFT = 1 shl 15
    const val DPAD_RIGHT = 1 shl 16
    const val ALL = (1 shl 17) - 1
}

data class PadState(
    val buttons: Int = 0,
    val lx: Int = 0,
    val ly: Int = 0,
    val rx: Int = 0,
    val ry: Int = 0,
    val lt: Int = 0,
    val rt: Int = 0
) {
    val isNeutral: Boolean
        get() = buttons == 0 && lx == 0 && ly == 0 && rx == 0 && ry == 0 && lt == 0 && rt == 0
}

data class AckPacket(
    val type: Int,
    val sessionId: Int,
    val ackSeq: Int,
    val serverTimeMs: Long,
    val echoClientMs: Long,
    val status: Int,
    val flags: Int
) {
    val activeController: Boolean get() = status and 0x01 != 0
    val gameRunning: Boolean get() = flags and 0x02 != 0
    val bridgeReady: Boolean get() = flags and 0x04 != 0
}

/**
 * Wire format shared with nexus_core/connect.py.
 *
 * Datagram = "NC01" + sessionId (u32 big-endian) + nonce (12) +
 * AES-256-GCM(plaintext, aad = header) with a 16-byte tag.
 * Plaintext input packet (41 bytes, little-endian):
 *   type u8, deviceId u64, sessionId u32, seq u32, timestampMs u64,
 *   buttons u32, lx/ly/rx/ry i16, lt/rt u16
 * Plaintext ACK (27 bytes): type=0x81 u8, sessionId u32, ackSeq u32,
 *   serverTimeMs u64, echoClientMs u64, status u8, flags u8.
 */
object PacketCodec {
    val MAGIC = byteArrayOf('N'.code.toByte(), 'C'.code.toByte(), '0'.code.toByte(), '1'.code.toByte())
    const val TYPE_INPUT = 1
    const val TYPE_HEARTBEAT = 2
    const val TYPE_PING = 3
    const val TYPE_BYE = 4
    const val TYPE_ACK = 0x81
    const val HEADER_SIZE = 8
    const val NONCE_SIZE = 12
    const val TAG_SIZE = 16
    const val PAD_SIZE = 41
    const val ACK_SIZE = 27
    private const val GCM_TAG_BITS = 128
    private val random = SecureRandom()

    private fun header(sessionId: Int): ByteArray =
        ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.BIG_ENDIAN)
            .put(MAGIC).putInt(sessionId).array()

    fun seal(key: ByteArray, sessionId: Int, plaintext: ByteArray): ByteArray {
        val header = header(sessionId)
        val nonce = ByteArray(NONCE_SIZE)
        random.nextBytes(nonce)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(header)
        val sealed = cipher.doFinal(plaintext)
        return header + nonce + sealed
    }

    fun open(key: ByteArray, datagram: ByteArray): ByteArray? {
        if (datagram.size < HEADER_SIZE + NONCE_SIZE + TAG_SIZE) return null
        if (!datagram.copyOfRange(0, 4).contentEquals(MAGIC)) return null
        val header = datagram.copyOfRange(0, HEADER_SIZE)
        val nonce = datagram.copyOfRange(HEADER_SIZE, HEADER_SIZE + NONCE_SIZE)
        val body = datagram.copyOfRange(HEADER_SIZE + NONCE_SIZE, datagram.size)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
            cipher.updateAAD(header)
            cipher.doFinal(body)
        } catch (_: Exception) {
            null
        }
    }

    fun encodePadPacket(type: Int, deviceId: Long, sessionId: Int, seq: Int, timestampMs: Long, state: PadState): ByteArray {
        val buffer = ByteBuffer.allocate(PAD_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put(type.toByte())
        buffer.putLong(deviceId)
        buffer.putInt(sessionId)
        buffer.putInt(seq)
        buffer.putLong(timestampMs)
        buffer.putInt(state.buttons and PadButton.ALL)
        buffer.putShort(state.lx.coerceIn(-32768, 32767).toShort())
        buffer.putShort(state.ly.coerceIn(-32768, 32767).toShort())
        buffer.putShort(state.rx.coerceIn(-32768, 32767).toShort())
        buffer.putShort(state.ry.coerceIn(-32768, 32767).toShort())
        buffer.putShort(state.lt.coerceIn(0, 32767).toShort())
        buffer.putShort(state.rt.coerceIn(0, 32767).toShort())
        return buffer.array()
    }

    fun decodeAck(key: ByteArray, expectedSessionId: Int, datagram: ByteArray): AckPacket? {
        if (datagram.size < HEADER_SIZE + NONCE_SIZE + TAG_SIZE) return null
        val headerSession = ByteBuffer.wrap(datagram, 4, 4).order(ByteOrder.BIG_ENDIAN).int
        if (headerSession != expectedSessionId) return null
        val plain = open(key, datagram) ?: return null
        if (plain.size != ACK_SIZE) return null
        val buffer = ByteBuffer.wrap(plain).order(ByteOrder.LITTLE_ENDIAN)
        val type = buffer.get().toInt() and 0xFF
        if (type != TYPE_ACK) return null
        val sessionId = buffer.int
        if (sessionId != expectedSessionId) return null
        return AckPacket(
            type = type,
            sessionId = sessionId,
            ackSeq = buffer.int,
            serverTimeMs = buffer.long,
            echoClientMs = buffer.long,
            status = buffer.get().toInt() and 0xFF,
            flags = buffer.get().toInt() and 0xFF
        )
    }
}
