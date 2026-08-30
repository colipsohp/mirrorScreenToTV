package com.example.mirrortv.ssdp

import android.content.Context
import android.net.wifi.WifiManager
import com.example.mirrortv.core.AppLog
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.util.concurrent.atomic.AtomicBoolean

/**
 * SSDP 服务器（PRD §8.1）：
 * - 监听 UDP 1900 组播 239.255.255.250，应答 M-SEARCH；
 * - 周期发送 NOTIFY ssdp:alive；
 * - 停止时发送 ssdp:byebye；
 * - 全程持有 MulticastLock。
 */
class SsdpServer(
    private val context: Context,
    private val identityProvider: () -> SsdpIdentity,
    private val aliveIntervalMs: Long = 180_000L,
) {

    private val running = AtomicBoolean(false)
    private var socket: MulticastSocket? = null
    private var receiveThread: Thread? = null
    private var aliveThread: Thread? = null

    private val multicastLock: WifiManager.MulticastLock =
        (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
            .createMulticastLock("mirrortv_ssdp")

    @Volatile
    var lastError: String? = null
        private set

    fun start() {
        if (running.getAndSet(true)) return
        multicastLock.setReferenceCounted(false)
        multicastLock.acquire()
        try {
            val sock = MulticastSocket(null)
            sock.reuseAddress = true
            sock.bind(InetSocketAddress(1900))
            sock.joinGroup(InetAddress.getByName(MULTICAST_ADDR))
            sock.soTimeout = 1000
            socket = sock
            receiveThread = Thread({ receiveLoop(sock) }, "ssdp-receive").apply { isDaemon = true; start() }
            aliveThread = Thread({ aliveLoop() }, "ssdp-alive").apply { isDaemon = true; start() }
            lastError = null
        } catch (e: Exception) {
            lastError = e.message
            running.set(false)
            releaseLock()
        }
    }

    private fun receiveLoop(sock: MulticastSocket) {
        val buf = ByteArray(8192)
        while (running.get()) {
            try {
                val packet = DatagramPacket(buf, buf.size)
                sock.receive(packet)
                val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                val m = SsdpMessages.parseMSearch(raw) ?: continue
                if (m.man != null && !m.man.equals("ssdp:discover", ignoreCase = true)) continue
                AppLog.i("SSDP M-SEARCH from ${packet.socketAddress} ST=${m.st ?: ""}")
                val identity = identityProvider()
                val sts = if (m.st == "ssdp:all" || m.st.isNullOrEmpty()) {
                    listOf("upnp:rootdevice", identity.deviceType) + identity.serviceTypes
                } else {
                    listOf(m.st)
                }
                for (st in sts) {
                    if (!SsdpMessages.stMatches(st, identity)) continue
                    val resp = SsdpMessages.mSearchResponse(identity, st)
                    sock.send(DatagramPacket(resp, resp.size, packet.socketAddress))
                }
            } catch (e: java.net.SocketTimeoutException) {
                // 正常超时，继续循环
            } catch (e: Exception) {
                if (running.get()) lastError = e.message
            }
        }
    }

    private fun aliveLoop() {
        while (running.get()) {
            try {
                Thread.sleep(aliveIntervalMs)
            } catch (e: InterruptedException) {
                break
            }
            if (!running.get()) break
            announce("ssdp:alive")
        }
    }

    /** 向组播地址宣告 alive / byebye。 */
    fun announce(nts: String) {
        val sock = socket ?: return
        val identity = identityProvider()
        val targets = listOf("upnp:rootdevice", identity.deviceType) + identity.serviceTypes
        for (nt in targets) {
            val data = SsdpMessages.notify(identity, nt, nts)
            try {
                sock.send(DatagramPacket(data, data.size, InetAddress.getByName(MULTICAST_ADDR), 1900))
            } catch (e: Exception) {
                // 忽略单条发送失败
            }
        }
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        try {
            announce("ssdp:byebye")
        } catch (_: Exception) {
        }
        try {
            socket?.leaveGroup(InetAddress.getByName(MULTICAST_ADDR))
        } catch (_: Exception) {
        }
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        receiveThread?.interrupt()
        aliveThread?.interrupt()
        socket = null
        receiveThread = null
        aliveThread = null
        releaseLock()
    }

    private fun releaseLock() {
        try {
            multicastLock.release()
        } catch (_: Exception) {
        }
    }

    companion object {
        const val MULTICAST_ADDR = "239.255.255.250"
        const val PORT = 1900
    }
}
