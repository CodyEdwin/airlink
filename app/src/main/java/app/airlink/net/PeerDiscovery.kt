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
    private val lastReplyAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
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
            launch { sweepLoop(s) }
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
        val payload = beaconPayload()
        trySend(s, payload, InetAddress.getByName("255.255.255.255"))
        directedBroadcast()?.let { trySend(s, payload, it) }
        trySend(s, payload, InetAddress.getByName(MULTICAST_GROUP))
    }

    private fun beaconPayload(): ByteArray = JSONObject()
        .put("proto", PROTOCOL)
        .put("id", selfId)
        .put("name", selfName().take(48))
        .put("model", selfModel.take(48))
        .put("port", selfPort())
        .toString()
        .toByteArray(Charsets.UTF_8)

    /**
     * Some routers drop broadcast and multicast between clients while still
     * allowing unicast. Sweep the local subnet and talk to each host directly
     * so AirLink keeps working on those networks.
     */
    private suspend fun sweepLoop(s: DatagramSocket) {
        while (scope.isActive && running) {
            val net = localNetwork()
            if (net != null) {
                val payload = beaconPayload()
                var sent = 0
                var host = net.first
                while (host <= net.last && running) {
                    if (host != net.ip) {
                        trySend(s, payload, intToInetAddress(host))
                        sent++
                        if (sent % 16 == 0) delay(20)
                    }
                    host++
                }
            }
            delay(if (_peers.value.isEmpty()) SWEEP_INTERVAL_MS else SWEEP_WITH_PEERS_MS)
        }
    }

    private data class LocalNetwork(val ip: Long, val first: Long, val last: Long)

    private fun localNetwork(): LocalNetwork? {
        return try {
            val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
            val dhcp = wifi.dhcpInfo ?: return null
            if (dhcp.ipAddress == 0 || dhcp.netmask == 0) return null

            val ip = dhcp.ipAddress.toLong() and 0xFFFFFFFFL
            val mask = dhcp.netmask.toLong() and 0xFFFFFFFFL
            if (mask == 0xFFFFFFFFL) return null

            val network = ip and mask
            var first = network + 1
            var last = (network or (mask.inv() and 0xFFFFFFFFL)) - 1
            if (last < first) return null

            // A /16 (or wider) would be too many probes; fall back to the local /24.
            if (last - first > 512L) {
                val prefix = ip and 0xFFFFFF00L
                first = prefix + 1
                last = prefix + 254
            }
            LocalNetwork(ip = ip, first = first, last = last)
        } catch (_: Throwable) {
            null
        }
    }

    private fun intToInetAddress(value: Long): InetAddress = InetAddress.getByAddress(
        byteArrayOf(
            (value and 0xFF).toByte(),
            ((value shr 8) and 0xFF).toByte(),
            ((value shr 16) and 0xFF).toByte(),
            ((value shr 24) and 0xFF).toByte()
        )
    )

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
            intToInetAddress(broadcast.toLong() and 0xFFFFFFFFL)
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
                handlePacket(packet, s)
            } catch (_: Throwable) {
                if (!running) break
                delay(200)
            }
        }
    }

    private fun handlePacket(packet: DatagramPacket, s: DatagramSocket) {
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

        // Reply directly so a peer whose broadcast/multicast is filtered still
        // learns about us. Rate-limited per IP to avoid beacon ping-pong.
        val now = System.currentTimeMillis()
        val lastReply = lastReplyAt[rawIp] ?: 0L
        if (now - lastReply >= REPLY_COOLDOWN_MS) {
            lastReplyAt[rawIp] = now
            trySend(s, beaconPayload(), packet.address)
        }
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
        private const val SWEEP_INTERVAL_MS = 8_000L
        private const val SWEEP_WITH_PEERS_MS = 25_000L
        private const val REPLY_COOLDOWN_MS = 8_000L
    }
}
