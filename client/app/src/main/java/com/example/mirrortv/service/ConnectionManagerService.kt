package com.example.mirrortv.service

/**
 * ConnectionManager 服务（PRD §8.3.2 / §8.3.4）。
 */
object ConnectionManagerService {

    const val SOURCE_PROTOCOLS =
        "http-get:*:video/mp4:*,http-get:*:video/x-msvideo:*,http-get:*:application/vnd.apple.mpegurl:*," +
            "http-get:*:application/x-mpegURL:*,http-get:*:audio/mpeg:*,http-get:*:audio/x-ms-wma:*," +
            "http-get:*:image/jpeg:*,http-get:*:image/png:*"

    const val SINK_PROTOCOLS =
        "http-get:*:video/mp4:*,http-get:*:application/vnd.apple.mpegurl:*," +
            "http-get:*:application/x-mpegURL:*,http-get:*:video/x-mpegurl:*," +
            "http-get:*:video/mp2t:*,http-get:*:video/x-mp2t:*,http-get:*:video/x-flv:*," +
            "http-get:*:audio/mpeg:*,http-get:*:audio/x-wav:*,http-get:*:audio/aac:*,http-get:*:audio/x-aac:*," +
            "http-get:*:video/3gpp:*," +
            "http-get:*:image/jpeg:*,http-get:*:image/png:*,http-get:*:image/gif:*"

    fun getProtocolInfo(): Map<String, String> = mapOf(
        "Source" to SOURCE_PROTOCOLS,
        "Sink" to SINK_PROTOCOLS,
    )

    fun getCurrentConnectionIds(): Map<String, String> = mapOf("ConnectionIDs" to "0")

    fun getCurrentConnectionInfo(): Map<String, String> = mapOf(
        "RcsID" to "0",
        "AVTransportID" to "0",
        "ProtocolInfo" to SOURCE_PROTOCOLS,
        "PeerConnectionManager" to "",
        "PeerConnectionID" to "-1",
        "Direction" to "Output",
        "Status" to "OK",
    )

    /** 支持 PrepareForConnection：返回固定连接实例（移除 701 中止点，部分 App 会先建连再投屏）。 */
    fun prepareForConnection(): Map<String, String> = mapOf(
        "ConnectionID" to "0",
        "AVTransportID" to "0",
        "RcsID" to "0",
    )
}
