package com.nexus.connect

import com.nexus.connect.shared_protocol.PadState
import com.nexus.connect.shared_protocol.PacketCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class ProtocolTest {
    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    @Test
    fun padPacketMatchesPythonGoldenVector() {
        val state = PadState(0x1FFFF, 1234, -2345, 30000, -30000, 16000, 32000)
        val bytes = PacketCodec.encodePadPacket(
            type = PacketCodec.TYPE_INPUT,
            deviceId = 0x1122334455667788L,
            sessionId = 0x0A0B0C0D,
            seq = 42,
            timestampMs = 1700000000123L,
            state = state
        )
        assertEquals(41, bytes.size)
        assertEquals(
            "0188776655443322110d0c0b0a2a0000007b68e5cf8b010000ffff0100d204d7f63075d08a803e007d",
            hex(bytes)
        )
    }

    @Test
    fun aes256GcmMatchesNistVector() {
        val key = ByteArray(32)
        val nonce = ByteArray(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        val sealed = cipher.doFinal(ByteArray(16))
        assertEquals("cea7403d4d606b6e074ec5d3baf39d18d0d1c8a799996bf0265b98b5d48ab919", hex(sealed))

        // GCM forbids reusing a key/nonce pair with the same Cipher instance; use a fresh one.
        val emptyCipher = Cipher.getInstance("AES/GCM/NoPadding")
        emptyCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        val emptyTag = emptyCipher.doFinal(ByteArray(0))
        assertEquals("530f8afbc74536b9a963b4f1c4cb738b", hex(emptyTag))
    }

    @Test
    fun sealOpenRoundTripAndTamperDetection() {
        val key = ByteArray(32) { ((it * 7 + 3) and 0xFF).toByte() }
        val state = PadState(0x0105, -12000, 22000, 0, -32768, 900, 32767)
        val plain = PacketCodec.encodePadPacket(PacketCodec.TYPE_HEARTBEAT, 1234L, 77, 9, 1700000000000L, state)
        val datagram = PacketCodec.seal(key, 77, plain)
        assertEquals(PacketCodec.HEADER_SIZE + PacketCodec.NONCE_SIZE + 41 + PacketCodec.TAG_SIZE, datagram.size)
        assertArrayEquals("NC01".toByteArray(Charsets.US_ASCII), datagram.copyOfRange(0, 4))
        assertArrayEquals(plain, PacketCodec.open(key, datagram))

        val tampered = datagram.copyOf()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0x01).toByte()
        assertNull(PacketCodec.open(key, tampered))

        // The header is authenticated as AAD: changing the session id must fail.
        val wrongSession = datagram.copyOf()
        wrongSession[7] = (wrongSession[7].toInt() xor 0x01).toByte()
        assertNull(PacketCodec.open(key, wrongSession))

        assertNull(PacketCodec.open(ByteArray(32), datagram))
        assertNull(PacketCodec.open(key, datagram.copyOf(datagram.size - 1)))
    }

    @Test
    fun ackDatagramDecodesStatusAndFlags() {
        val key = ByteArray(32) { (it + 11).toByte() }
        val sessionId = 0x01020304
        val plain = ByteBuffer.allocate(PacketCodec.ACK_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            .put(PacketCodec.TYPE_ACK.toByte())
            .putInt(sessionId)
            .putInt(55)
            .putLong(1700000000555L)
            .putLong(1700000000000L)
            .put(0x01.toByte())
            .put(0x06.toByte())
            .array()
        val header = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
            .put("NC01".toByteArray(Charsets.US_ASCII)).putInt(sessionId).array()
        val nonce = ByteArray(12) { (it + 1).toByte() }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(header)
        val datagram = header + nonce + cipher.doFinal(plain)

        val ack = PacketCodec.decodeAck(key, sessionId, datagram)
        assertNotNull(ack)
        ack!!
        assertEquals(0x81, ack.type)
        assertEquals(sessionId, ack.sessionId)
        assertEquals(55, ack.ackSeq)
        assertEquals(1700000000555L, ack.serverTimeMs)
        assertEquals(1700000000000L, ack.echoClientMs)
        assertTrue(ack.activeController)
        assertTrue(ack.gameRunning)
        assertTrue(ack.bridgeReady)

        assertNull(PacketCodec.decodeAck(key, sessionId + 1, datagram))
        val tampered = datagram.copyOf()
        tampered[10] = (tampered[10].toInt() xor 0x40).toByte()
        assertNull(PacketCodec.decodeAck(key, sessionId, tampered))
        assertNull(PacketCodec.decodeAck(key, sessionId, datagram.copyOf(datagram.size - 2)))
    }

    @Test
    fun wireConstantsMatchBackend() {
        assertEquals(1, PacketCodec.TYPE_INPUT)
        assertEquals(2, PacketCodec.TYPE_HEARTBEAT)
        assertEquals(3, PacketCodec.TYPE_PING)
        assertEquals(4, PacketCodec.TYPE_BYE)
        assertEquals(0x81, PacketCodec.TYPE_ACK)
        assertEquals(8, PacketCodec.HEADER_SIZE)
        assertEquals(12, PacketCodec.NONCE_SIZE)
        assertEquals(16, PacketCodec.TAG_SIZE)
        assertEquals("NC01", String(PacketCodec.MAGIC, Charsets.US_ASCII))
    }
}
