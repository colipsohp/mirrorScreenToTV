package com.example.mirrortv.service

/** AVTransport 状态（UPnP 标准取值）。 */
enum class TransportState {
    NO_MEDIA_PRESENT,
    STOPPED,
    PLAYING,
    PAUSED_PLAYBACK,
    TRANSITIONING;

    fun upnpValue(): String = when (this) {
        NO_MEDIA_PRESENT -> "NO_MEDIA_PRESENT"
        STOPPED -> "STOPPED"
        PLAYING -> "PLAYING"
        PAUSED_PLAYBACK -> "PAUSED_PLAYBACK"
        TRANSITIONING -> "TRANSITIONING"
    }
}

/**
 * AVTransport 服务（PRD §8.3.1 / §6.3 状态机）。
 * 纯逻辑：通过 [PlaybackGateway] 驱动播放器，通过 [Listener] 上报状态变化（GENA/UI）。
 */
class AvTransportService(
    private val gateway: PlaybackGateway,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    interface Listener {
        fun onTransportChanged()
    }

    @Volatile
    var transportState: TransportState = TransportState.NO_MEDIA_PRESENT
        private set

    @Volatile
    var currentUri: String? = null
        private set

    @Volatile
    var currentMetaData: String = ""
        private set

    @Volatile
    var nextUri: String? = null
        private set

    @Volatile
    var nextMetaData: String = ""
        private set

    @Volatile
    var currentTitle: String = ""
        private set

    @Volatile
    var lastError: String = ""
        private set

    @Volatile
    var listener: Listener? = null

    /** 内部错误回调（如播放器属性访问异常），由引擎接入应用日志；保持本类纯 JVM 可测。 */
    var errorSink: ((String) -> Unit)? = null

    private var lastPushedPositionMs = -1L

    /** SetAVTransportURI：立即返回成功，异步预加载（PRD §8.6-2）。 */
    @Synchronized
    fun setCurrentUri(uri: String, metaData: String) {
        if (!uri.startsWith("http://") && !uri.startsWith("https://")) {
            throw UPnPException(UpnpError.INVALID_CURRENT_URI, "Invalid CurrentURI")
        }
        currentUri = uri
        currentMetaData = metaData
        nextUri = null
        nextMetaData = ""
        currentTitle = DidlMetadataParser.title(metaData).ifEmpty { uri.substringAfterLast('/').ifEmpty { uri } }
        lastError = ""
        transportState = TransportState.TRANSITIONING
        gateway.stop()
        gateway.prepare(uri, extractHeaders(metaData))
        fire()
    }

    /** SetNextAVTransportURI（P1，用于连播）。 */
    @Synchronized
    fun setNextUri(uri: String, metaData: String) {
        if (!uri.startsWith("http://") && !uri.startsWith("https://")) {
            throw UPnPException(UpnpError.INVALID_NEXT_URI, "Invalid NextURI")
        }
        nextUri = uri
        nextMetaData = metaData
        fire()
    }

    @Synchronized
    fun play() {
        if (currentUri == null || transportState == TransportState.NO_MEDIA_PRESENT) {
            throw UPnPException(UpnpError.TRANSITION_NOT_AVAILABLE, "Transition not available")
        }
        transportState = TransportState.PLAYING
        gateway.play()
        fire()
    }

    @Synchronized
    fun pause() {
        if (transportState != TransportState.PLAYING) {
            throw UPnPException(UpnpError.TRANSITION_NOT_AVAILABLE, "Transition not available")
        }
        transportState = TransportState.PAUSED_PLAYBACK
        gateway.pause()
        fire()
    }

    @Synchronized
    fun stop() {
        transportState = TransportState.STOPPED
        gateway.stop()
        fire()
    }

    /** Seek：Unit=REL_TIME，Target=H:MM:SS(.mmm)。 */
    @Synchronized
    fun seek(unit: String, target: String) {
        if (unit.isNotEmpty() && !unit.equals("REL_TIME", ignoreCase = true)) {
            throw UPnPException(UpnpError.INVALID_ARGS, "Invalid Args")
        }
        val ms = parseTime(target)
            ?: throw UPnPException(UpnpError.INVALID_ARGS, "Invalid Args")
        if (transportState != TransportState.PLAYING && transportState != TransportState.PAUSED_PLAYBACK) {
            throw UPnPException(UpnpError.TRANSITION_NOT_AVAILABLE, "Transition not available")
        }
        gateway.seekTo(ms)
        fire()
    }

    @Synchronized
    fun next() {
        val next = nextUri
            ?: throw UPnPException(UpnpError.PLAYBACK_STOPPED, "Playback stopped")
        currentUri = next
        currentMetaData = nextMetaData
        nextUri = null
        nextMetaData = ""
        currentTitle = DidlMetadataParser.title(currentMetaData)
            .ifEmpty { currentUri?.substringAfterLast('/') ?: "" }
        transportState = TransportState.TRANSITIONING
        gateway.stop()
        gateway.prepare(currentUri!!, extractHeaders(currentMetaData))
        fire()
    }

    @Synchronized
    fun previous() = next()

    // ---- 查询（手机 App 高频轮询，需快速） ----

    @Synchronized
    fun getTransportInfo(): Map<String, String> = mapOf(
        "CurrentTransportState" to transportState.upnpValue(),
        "CurrentTransportStatus" to "OK",
        "CurrentSpeed" to "1",
    )

    @Synchronized
    fun getPositionInfo(): Map<String, String> {
        // 播放器属性读取永不抛出：读不到就返回 0/-1，避免 GetPositionInfo 500 导致手机端中止投屏
        val pos = safePositionMs()
        val dur = safeDurationMs()
        return mapOf(
            "Track" to "1",
            "TrackDuration" to formatTime(dur),
            "TrackMetaData" to currentMetaData,
            "TrackURI" to (currentUri ?: ""),
            "RelTime" to formatTime(pos),
            "AbsTime" to formatTime(pos),
            "RelCount" to "2147483647",
            "AbsCount" to "2147483647",
        )
    }

    private fun safePositionMs(): Long = try {
        gateway.currentPositionMs().coerceAtLeast(0)
    } catch (e: Exception) {
        errorSink?.invoke("getPosition failed: ${e.javaClass.simpleName}: ${e.message}")
        0L
    }

    private fun safeDurationMs(): Long = try {
        gateway.durationMs()
    } catch (e: Exception) {
        errorSink?.invoke("getDuration failed: ${e.javaClass.simpleName}: ${e.message}")
        -1L
    }

    @Synchronized
    fun getTransportSettings(): Map<String, String> = mapOf(
        "PlayMode" to "NORMAL",
        "RecQualityMode" to "NOT_IMPLEMENTED",
    )

    @Synchronized
    fun getMediaInfo(): Map<String, String> = mapOf(
        "NrTracks" to "1",
        "MediaDuration" to formatTime(safeDurationMs()),
        "CurrentURI" to (currentUri ?: ""),
        "CurrentURIMetaData" to currentMetaData,
        "NextURI" to (nextUri ?: ""),
        "NextURIMetaData" to nextMetaData,
        "PlayMedium" to "NONE",
        "RecordMedium" to "NOT_IMPLEMENTED",
        "WriteStatus" to "NOT_IMPLEMENTED",
    )

    // ---- 播放器回调 ----

    @Synchronized
    fun onPlayerReady() {
        if (transportState == TransportState.TRANSITIONING) {
            // 保持 TRANSITIONING，直到 App 调用 Play（PRD §9.2）
        }
        fire()
    }

    @Synchronized
    fun onPlaybackEnded() {
        if (transportState == TransportState.PLAYING || transportState == TransportState.PAUSED_PLAYBACK) {
            transportState = TransportState.STOPPED
        }
        fire()
    }

    @Synchronized
    fun onPlayerError(message: String) {
        transportState = TransportState.STOPPED
        lastError = message
        fire()
    }

    /**
     * 上报非致命错误（保持当前状态）：用于"已连接但加载/播放异常"的提示，
     * 不把状态踢回空闲，手机端仍显示已连接。空消息表示清除提示。
     */
    @Synchronized
    fun reportError(message: String) {
        if (lastError != message) {
            lastError = message
            fire()
        }
    }

    /** 播放中周期性检查进度变化（≥1s），供引擎推送 GENA LastChange。 */
    @Synchronized
    fun pollPositionChange(): Boolean {
        if (transportState != TransportState.PLAYING && transportState != TransportState.PAUSED_PLAYBACK) {
            return false
        }
        val pos = gateway.currentPositionMs().coerceAtLeast(0)
        val changed = pos < 0 || lastPushedPositionMs < 0 || (pos - lastPushedPositionMs) >= 1000
        if (changed) lastPushedPositionMs = pos
        return changed
    }

    @Synchronized
    fun reset() {
        currentUri = null
        currentMetaData = ""
        nextUri = null
        nextMetaData = ""
        currentTitle = ""
        lastError = ""
        transportState = TransportState.NO_MEDIA_PRESENT
        gateway.stop()
        fire()
    }

    private fun fire() {
        listener?.onTransportChanged()
    }

    companion object {
        /** 解析 H:MM:SS(.mmm) → 毫秒；失败返回 null。 */
        fun parseTime(s: String): Long? {
            val parts = s.trim().split(':')
            if (parts.size != 3) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val sec = parts[2].toDoubleOrNull() ?: return null
            if (h < 0 || m < 0 || m > 59 || sec < 0 || sec >= 60.0) return null
            return ((h * 3600L + m * 60L) * 1000L + (sec * 1000).toLong())
        }

        /** 毫秒 → H:MM:SS；未知时长返回 0:00:00。 */
        fun formatTime(ms: Long): String {
            if (ms <= 0) return "0:00:00"
            val totalSec = ms / 1000
            val h = totalSec / 3600
            val m = (totalSec % 3600) / 60
            val s = totalSec % 60
            return "%d:%02d:%02d".format(h, m, s)
        }

        /** 从元数据提取请求头（占位：后续可扩展 res@protocolInfo / Cookie 透传，PRD §8.6-5）。 */
        fun extractHeaders(metaData: String): Map<String, String> = emptyMap()
    }
}
