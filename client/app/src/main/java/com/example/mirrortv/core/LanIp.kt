package com.example.mirrortv.core

import android.content.Context
import android.net.wifi.WifiManager
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/** 局域网 IP 获取工具（PRD §8.1 实现要点）。 */
object LanIp {

    /**
     * 返回本机局域网 IPv4 地址。
     * 优先取与默认路由同网卡的非回环、非链路本地地址；失败则回退 WifiManager。
     */
    fun getIpAddress(context: Context): String {
        getIpFromInterfaces()?.let { return it }
        return getIpFromWifi(context)
    }

    private fun getIpFromInterfaces(): String? {
        // 优先：默认路由所在网卡
        defaultInterface()?.let { iface ->
            ipv4Of(iface)?.let { return it }
        }
        // 兜底：任意非虚拟网卡
        for (iface in NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()) {
            if (iface.isVirtual || iface.name.contains("tun") || iface.name.contains("ppp")) continue
            ipv4Of(iface)?.let { return it }
        }
        return null
    }

    private fun ipv4Of(iface: NetworkInterface): String? =
        iface.inetAddresses.asSequence()
            .filter { it is Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress }
            .map { it.hostAddress }
            .firstOrNull()

    private fun defaultInterface(): NetworkInterface? = try {
        val socket = DatagramSocket()
        socket.connect(InetAddress.getByName("8.8.8.8"), 53)
        val local = socket.localAddress
        socket.close()
        NetworkInterface.getByInetAddress(local)
    } catch (e: Exception) {
        null
    }

    private fun getIpFromWifi(context: Context): String = try {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val ip = wifi.connectionInfo?.ipAddress ?: 0
        "${ip and 0xff}.${(ip shr 8) and 0xff}.${(ip shr 16) and 0xff}.${(ip shr 24) and 0xff}"
    } catch (e: Exception) {
        "0.0.0.0"
    }
}
