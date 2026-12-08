package app.airlink.net

import android.content.Context
import android.net.wifi.WifiManager
import app.airlink.data.Peer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface

/**
 * Discovers other AirLink devices on the same Wi-Fi.
 *
 * Every device beacons a small JSON packet over UDP broadcast (plus a multicast
 * fallback for networks that filter 255.255.255.255). Peers expire automatically.
 */
class PeerDiscovery(
    context: Context,
    private val selfId: String,
    private val selfName: () -> String,
    private val selfModel: String,
    private val selfPort: () -> Int
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers

    private val peerMap = LinkedHashMap<String, Peer>()
    private val lock = Any()
    private var socket: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var running = false
    private var job: Job? = null
    @Volatile private var lastBeaconAt = 0L

    fun start() {
        if (running) return
        running = true
        job = scope.launch {
            val s = try {
                MulticastSocket(null as java.net.SocketAddress?).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(PORT))
                }
            } catch (t: Throwable) {
                return@launch
            }
            socket = s
            try {
                joinMulticast(s)
                acquireMulticastLock()
            } catch (_: Throwable) {
            }
            launch { receiveLoop(s) }
            launch { beaconLoop(s) }
            launch { pruneLoop() }
        }
    }

    fun stop() {
        running = false
        job?.cancel()
        scope.cancel()
        runCatching { socket?.close() }
        socket = null
        runCatching { multicastLock?.release() }
        multicastLock = null
        synchronized(lock) {
            peerMap.clear()
            _peers.value = emptyList()
        }
    }

    /** Called when the display name changes so the next beacon is immediate. */
    fun announceNow() {
        lastBeaconAt = 0L
    }

    private suspend fun beaconLoop(s: DatagramSocket) {
        while (scope.isActive && running) {
            if (System.currentTimeMillis() - lastBeaconAt >= BEACON_INTERVAL_MS) {
                lastBeaconAt = System.currentTimeMillis()
                sendBeacon(s)
            }
            delay(500)
        }
    }

    private fun sendBeacon(s: DatagramSocket) {
        val payload = JSONObject()
            .put("proto", PROTOCOL)
            .put("id", selfId)
            .put("name", selfName().take(48))
            .put("model", selfModel.take(48))
            .put("port", selfPort())
            .toString()
            .toByteArray(Charsets.UTF_8)

        trySend(s, payload, InetAddress.getByName("255.255.255.255"))
        directedBroadcast()?.let { trySend(s, payload, it) }
        trySend(s, payload, InetAddress.getByName(MULTICAST_GROUP))
    }

    /**
     * Some Wi-Fi access points drop 255.255.255.255 but accept the subnet's
     * directed broadcast address, so send to both.
     */
    private fun directedBroadcast(): InetAddress? {
        return try {
            val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
            val dhcp = wifi.dhcpInfo ?: return null
            if (dhcp.ipAddress == 0 || dhcp.netmask == 0) return null
            val broadcast = (dhcp.ipAddress and dhcp.netmask) or dhcp.netmask.inv()
            InetAddress.getByAddress(
                byteArrayOf(
                    (broadcast and 0xFF).toByte(),
                    ((broadcast ushr 8) and 0xFF).toByte(),
                    ((broadcast ushr 16) and 0xFF).toByte(),
                    ((broadcast ushr 24) and 0xFF).toByte()
                )
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun trySend(s: DatagramSocket, payload: ByteArray, address: InetAddress) {
        try {
            s.send(DatagramPacket(payload, payload.size, address, PORT))
        } catch (_: Throwable) {
        }
    }

    private suspend fun receiveLoop(s: DatagramSocket) {
        val buffer = ByteArray(4096)
        while (scope.isActive && running) {
            try {
                val packet = DatagramPacket(buffer, buffer.size)
                s.receive(packet)
                handlePacket(packet)
            } catch (_: Throwable) {
                if (!running) break
                delay(200)
            }
        }
    }

    private fun handlePacket(packet: DatagramPacket) {
        if (packet.length <= 0 || packet.length > 2048) return
        val rawIp = packet.address?.hostAddress ?: return
        if (rawIp.contains(':')) return // IPv4 only for transfer connections

        val json = try {
            JSONObject(String(packet.data, 0, packet.length, Charsets.UTF_8))
        } catch (_: Throwable) {
            return
        }

        if (json.optInt("proto", 0) != PROTOCOL) return
        val id = json.optString("id")
        if (id.isBlank() || id == selfId) return
        val port = json.optInt("port", 0)
        if (port !in 1..65535) return

        val peer = Peer(
            id = id,
            name = json.optString("name").ifBlank { "Nearby device" }.take(48),
            model = json.optString("model").ifBlank { "Android" }.take(48),
            ip = rawIp,
            port = port,
            lastSeen = System.currentTimeMillis()
        )

        var changed = false
        synchronized(lock) {
            val previous = peerMap[id]
            peerMap[id] = peer
            val now = System.currentTimeMillis()
            val before = peerMap.size
            peerMap.entries.removeAll { now - it.value.lastSeen > PEER_TTL_MS }
            changed = previous == null ||
                peerMap.size != before ||
                previous.name != peer.name ||
                previous.model != peer.model ||
                previous.ip != peer.ip ||
                previous.port != peer.port
        }
        if (changed) publish()
    }

    private suspend fun pruneLoop() {
        while (scope.isActive && running) {
            delay(1500)
            val now = System.currentTimeMillis()
            val removed = synchronized(lock) {
                val before = peerMap.size
                peerMap.entries.removeAll { now - it.value.lastSeen > PEER_TTL_MS }
                before != peerMap.size
            }
            if (removed) publish()
        }
    }

    private fun publish() {
        val snapshot = synchronized(lock) {
            peerMap.values.sortedBy { it.name.lowercase() }
        }
        if (snapshot != _peers.value) _peers.value = snapshot
    }

    private fun joinMulticast(s: MulticastSocket) {
        val group = InetAddress.getByName(MULTICAST_GROUP)
        val iface = NetworkInterface.getNetworkInterfaces().toList().firstOrNull { nif ->
            nif.isUp && !nif.isLoopback && nif.supportsMulticast() &&
                nif.inetAddresses.toList().any { it is Inet4Address && !it.isLoopbackAddress }
        }
        if (iface != null) {
            runCatching { s.joinGroup(InetSocketAddress(group, PORT), iface) }
                .recoverCatching { s.joinGroup(group) }
        } else {
            runCatching { s.joinGroup(group) }
        }
    }

    private fun acquireMulticastLock() {
        val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
        multicastLock = wifi.createMulticastLock("airlink-discovery").apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }
    }

    companion object {
        const val PORT = 47821
        private const val PROTOCOL = 1
        private const val MULTICAST_GROUP = "224.0.0.167"
        private const val BEACON_INTERVAL_MS = 1500L
        private const val PEER_TTL_MS = 6500L
    }
}
