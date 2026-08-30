package com.example.mirrortv.ssdp

/**
 * SSDP 设备身份（用于生成 LOCATION/USN/SERVER）。
 */
data class SsdpIdentity(
    val location: String,
    val server: String,
    val uuid: String,
    val deviceType: String,
    val serviceTypes: List<String>,
) {
    fun usn(st: String): String = when (st) {
        "upnp:rootdevice" -> "$uuid::$st"
        deviceType -> "$uuid::$deviceType"
        in serviceTypes -> "$uuid::$st"
        else -> uuid
    }
}

/**
 * SSDP 报文构造与解析（纯逻辑，不依赖 Android，可 JVM 单元测试）。
 * PRD §8.1。
 */
object SsdpMessages {

    data class MSearch(
        val st: String?,
        val man: String?,
        val mx: Int,
    )

    /** 解析 M-SEARCH 请求；非 M-SEARCH 返回 null。 */
    fun parseMSearch(raw: String): MSearch? {
        val lines = raw.split("\r\n", "\n")
        if (lines.isEmpty() || !lines[0].trim().startsWith("M-SEARCH")) return null
        val headers = mutableMapOf<String, String>()
        for (line in lines.drop(1)) {
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }
        val mx = headers["mx"]?.toIntOrNull()?.coerceIn(1, 5) ?: 1
        return MSearch(
            st = stripQuotes(headers["st"]),
            // MAN 标准写法带引号：MAN: "ssdp:discover"
            man = stripQuotes(headers["man"]),
            mx = mx,
        )
    }

    private fun stripQuotes(v: String?): String? {
        if (v.isNullOrBlank()) return v
        var s = v.trim()
        if (s.length >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            s = s.substring(1, s.length - 1)
        }
        return s
    }

    /** 判断请求的 ST 是否命中本设备。版本号宽容：MediaRenderer:1/:2、AVTransport:1/:2 等均视为命中。 */
    fun stMatches(st: String?, identity: SsdpIdentity): Boolean {
        if (st.isNullOrEmpty() || st == "ssdp:all" || st == "upnp:rootdevice") return true
        if (st == identity.deviceType || st in identity.serviceTypes) return true
        return st.startsWith("urn:schemas-upnp-org:device:MediaRenderer:") ||
            st.startsWith("urn:schemas-upnp-org:service:AVTransport:") ||
            st.startsWith("urn:schemas-upnp-org:service:ConnectionManager:") ||
            st.startsWith("urn:schemas-upnp-org:service:RenderingControl:")
    }

    /** 构造 M-SEARCH 单播应答。 */
    fun mSearchResponse(
        identity: SsdpIdentity,
        st: String,
        cacheControl: String = "max-age=1800",
    ): ByteArray = buildString {
        append("HTTP/1.1 200 OK\r\n")
        append("CACHE-CONTROL: $cacheControl\r\n")
        append("EXT:\r\n")
        append("LOCATION: ${identity.location}\r\n")
        append("SERVER: ${identity.server}\r\n")
        append("ST: $st\r\n")
        append("USN: ${identity.usn(st)}\r\n")
        append("\r\n")
    }.toByteArray(Charsets.UTF_8)

    /** 构造 NOTIFY 宣告（alive/byebye）。 */
    fun notify(
        identity: SsdpIdentity,
        nt: String,
        nts: String,
        cacheControl: String = "max-age=1800",
    ): ByteArray = buildString {
        append("NOTIFY * HTTP/1.1\r\n")
        append("HOST: 239.255.255.250:1900\r\n")
        append("CACHE-CONTROL: $cacheControl\r\n")
        append("LOCATION: ${identity.location}\r\n")
        append("NT: $nt\r\n")
        append("NTS: $nts\r\n")
        append("SERVER: ${identity.server}\r\n")
        append("USN: ${identity.usn(nt)}\r\n")
        append("\r\n")
    }.toByteArray(Charsets.UTF_8)
}
