package com.easydonald.tvhgo

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 局域网设备发现与加密同步引擎：
 * - UDP 广播（端口 39871）自动发现同一局域网下打开数据同步页面的 TvhGO 设备
 * - TCP 服务端监听随机端口，接收 AES-256-GCM 加密的配置包并回调 UI 确认导入
 * - TCP 客户端将本机加密配置发送给选中的目标设备（亦支持手动 IP:端口直连）
 */
class LanSyncEngine(
    private val context: Context,
    private val profileCountProvider: () -> Int,
    private val onPeersUpdated: (List<Peer>) -> Unit,
    private val onIncomingPayload: (senderName: String, senderIp: String, encryptedBlob: ByteArray) -> Unit
) {

    data class Peer(
        val id: String,
        val name: String,
        val ip: String,
        val tcpPort: Int,
        val profileCount: Int,
        val lastSeenMs: Long
    )

    companion object {
        private const val DISCOVERY_PORT = 39871
        private const val MAGIC = "TVHGO_SYNC_V1"
        private const val PEER_TTL_MS = 6_000L
        private const val MAX_PAYLOAD_BYTES = 1024 * 1024 // 1 MB
    }

    val deviceId: String = UUID.randomUUID().toString().take(8)
    val deviceName: String = listOf(Build.BRAND, Build.MODEL)
        .filter { !it.isNullOrBlank() }
        .joinToString(" ")
        .trim()
        .ifEmpty { "Android" }

    @Volatile
    var tcpPort: Int = 0
        private set

    private val running = AtomicBoolean(false)
    private val peers = ConcurrentHashMap<String, Peer>()
    private var serverSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    fun localIpv4(): String {
        return try {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return "—"
            while (ifaces.hasMoreElements()) {
                val ni = ifaces.nextElement()
                if (!ni.isUp || ni.isLoopback) continue
                val addrs = ni.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress.orEmpty()
                    }
                }
            }
            "—"
        } catch (_: Throwable) {
            "—"
        }
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        acquireMulticastLock()

        val ss = ServerSocket(0)
        serverSocket = ss
        tcpPort = ss.localPort

        // 1. TCP 接收线程
        Thread({
            while (running.get()) {
                try {
                    val sock = ss.accept()
                    handleIncomingSocket(sock)
                } catch (_: Throwable) {
                    if (!running.get()) break
                }
            }
        }, "tvhgo-sync-tcp").start()

        // 2. UDP 监听线程
        Thread({
            try {
                val ds = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    soTimeout = 1200
                    bind(InetSocketAddress(DISCOVERY_PORT))
                }
                udpSocket = ds
                val buf = ByteArray(1024)
                while (running.get()) {
                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        ds.receive(pkt)
                        val msg = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        val parts = msg.split("|")
                        if (parts.size >= 5 && parts[0] == MAGIC) {
                            val id = parts[1]
                            if (id != deviceId) {
                                val port = parts[3].toIntOrNull() ?: 0
                                val count = parts[4].toIntOrNull() ?: 0
                                val ip = pkt.address?.hostAddress.orEmpty()
                                if (port > 0 && ip.isNotEmpty()) {
                                    peers[id] = Peer(
                                        id = id,
                                        name = parts[2].ifEmpty { ip },
                                        ip = ip,
                                        tcpPort = port,
                                        profileCount = count,
                                        lastSeenMs = System.currentTimeMillis()
                                    )
                                    notifyPeers()
                                }
                            }
                        }
                    } catch (_: Throwable) {
                        pruneStalePeers()
                    }
                }
            } catch (_: Throwable) {
            }
        }, "tvhgo-sync-udp-rx").start()

        // 3. UDP 定时广播线程
        Thread({
            var txSocket: DatagramSocket? = null
            try {
                txSocket = DatagramSocket().apply { broadcast = true }
                while (running.get()) {
                    val payload = "$MAGIC|$deviceId|${deviceName.replace("|", " ")}|$tcpPort|${profileCountProvider()}"
                    val bytes = payload.toByteArray(Charsets.UTF_8)
                    for (bcast in broadcastAddresses()) {
                        try {
                            txSocket.send(DatagramPacket(bytes, bytes.size, bcast, DISCOVERY_PORT))
                        } catch (_: Throwable) {
                        }
                    }
                    pruneStalePeers()
                    Thread.sleep(1500L)
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { txSocket?.close() }
            }
        }, "tvhgo-sync-udp-tx").start()
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { serverSocket?.close() }
        runCatching { udpSocket?.close() }
        serverSocket = null
        udpSocket = null
        peers.clear()
        releaseMulticastLock()
    }

    /** 加密发送本机配置到目标设备（在 IO 线程调用） */
    fun sendConfig(targetIp: String, targetPort: Int, encryptedBlob: ByteArray) {
        Socket().use { sock ->
            sock.connect(InetSocketAddress(targetIp, targetPort), 6000)
            sock.soTimeout = 10_000
            val dos = DataOutputStream(sock.getOutputStream())
            val dis = DataInputStream(sock.getInputStream())
            dos.writeUTF(MAGIC)
            dos.writeUTF(deviceName)
            dos.writeInt(encryptedBlob.size)
            dos.write(encryptedBlob)
            dos.flush()
            val ack = dis.readUTF()
            if (ack != "OK") throw IllegalStateException("Unexpected ack: $ack")
        }
    }

    private fun handleIncomingSocket(sock: Socket) {
        Thread({
            try {
                sock.use { s ->
                    s.soTimeout = 10_000
                    val dis = DataInputStream(s.getInputStream())
                    val dos = DataOutputStream(s.getOutputStream())
                    val magic = dis.readUTF()
                    if (magic != MAGIC) return@use
                    val senderName = dis.readUTF().take(64)
                    val len = dis.readInt()
                    if (len <= 0 || len > MAX_PAYLOAD_BYTES) return@use
                    val blob = ByteArray(len)
                    dis.readFully(blob)
                    dos.writeUTF("OK")
                    dos.flush()
                    val ip = s.inetAddress?.hostAddress.orEmpty()
                    onIncomingPayload(senderName.ifEmpty { ip }, ip, blob)
                }
            } catch (_: Throwable) {
            }
        }, "tvhgo-sync-rx-conn").start()
    }

    private fun pruneStalePeers() {
        val now = System.currentTimeMillis()
        var changed = false
        val it = peers.entries.iterator()
        while (it.hasNext()) {
            if (now - it.next().value.lastSeenMs > PEER_TTL_MS) {
                it.remove()
                changed = true
            }
        }
        if (changed) notifyPeers()
    }

    private fun notifyPeers() {
        onPeersUpdated(peers.values.sortedBy { it.name.lowercase() })
    }

    private fun broadcastAddresses(): List<InetAddress> {
        val out = LinkedHashSet<InetAddress>()
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces != null && ifaces.hasMoreElements()) {
                val ni = ifaces.nextElement()
                if (!ni.isUp || ni.isLoopback) continue
                for (ia in ni.interfaceAddresses) {
                    ia.broadcast?.let { out.add(it) }
                }
            }
        } catch (_: Throwable) {
        }
        runCatching { out.add(InetAddress.getByName("255.255.255.255")) }
        return out.toList()
    }

    private fun acquireMulticastLock() {
        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            multicastLock = wm.createMulticastLock("tvhgo-lan-sync").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Throwable) {
        }
    }

    private fun releaseMulticastLock() {
        try {
            multicastLock?.let { if (it.isHeld) it.release() }
        } catch (_: Throwable) {
        } finally {
            multicastLock = null
        }
    }
}
