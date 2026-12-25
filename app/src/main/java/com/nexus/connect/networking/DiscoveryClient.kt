package com.nexus.connect.networking

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

data class DiscoveredServer(
    val host: String,
    val appName: String,
    val version: String,
    val protocol: Int,
    val httpPort: Int,
    val udpPort: Int,
    val discoveryPort: Int,
    val hostName: String
)

/**
 * Sends the plain-text NEXUS_CONNECT_DISCOVER broadcast on UDP 8767 and
 * collects JSON NEXUS_CONNECT_HERE replies from NEXUS Engine receivers on the LAN.
 */
class DiscoveryClient(private val context: Context) {
    suspend fun scan(timeoutMs: Long = 2600L): List<DiscoveredServer> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, DiscoveredServer>()
        var lock: WifiManager.MulticastLock? = null
        var socket: DatagramSocket? = null
        try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            lock = wifi?.createMulticastLock("nexus-connect-discovery")?.apply {
                setReferenceCounted(false)
                try {
                    acquire()
                } catch (_: Exception) {
                }
            }
            socket = DatagramSocket().apply {
                broadcast = true
                soTimeout = 350
            }
            val request = REQUEST.toByteArray(Charsets.US_ASCII)
            val targets = LinkedHashSet<InetAddress>()
            targets.add(InetAddress.getByName("255.255.255.255"))
            try {
                for (iface in NetworkInterface.getNetworkInterfaces()) {
                    if (!iface.isUp || iface.isLoopback) continue
                    for (address in iface.interfaceAddresses) {
                        address.broadcast?.let { targets.add(it) }
                    }
                }
            } catch (_: Exception) {
            }
            for (target in targets) {
                try {
                    socket.send(DatagramPacket(request, request.size, target, DISCOVERY_PORT))
                } catch (_: Exception) {
                }
            }
            val deadline = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(2048)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: Exception) {
                    break
                }
                val text = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                val obj = try {
                    if (text.startsWith("{")) JSONObject(text) else JSONObject(text.substringAfter("\n", ""))
                } catch (_: Exception) {
                    null
                } ?: continue
                if (obj.optString("reply") != REPLY) continue
                val senderHost = packet.address?.hostAddress.orEmpty()
                val host = obj.optString("host").takeIf { it.isNotBlank() && it != "127.0.0.1" }
                    ?: senderHost.takeIf { it.isNotBlank() && it != "127.0.0.1" }
                    ?: senderHost
                val server = DiscoveredServer(
                    host = host,
                    appName = obj.optString("app", "NEXUS Engine"),
                    version = obj.optString("version", ""),
                    protocol = obj.optInt("protocol", 0),
                    httpPort = obj.optInt("http_port", 8765),
                    udpPort = obj.optInt("udp_port", 8766),
                    discoveryPort = obj.optInt("discovery_port", DISCOVERY_PORT),
                    hostName = obj.optString("host_name", "")
                )
                found["$host:${server.httpPort}"] = server
            }
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            try {
                lock?.release()
            } catch (_: Exception) {
            }
        }
        found.values.toList()
    }

    companion object {
        const val REQUEST = "NEXUS_CONNECT_DISCOVER"
        const val REPLY = "NEXUS_CONNECT_HERE"
        const val DISCOVERY_PORT = 8767
    }
}
