package com.example.mirrortv.player

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.example.mirrortv.core.AppLog
import com.example.mirrortv.service.PlaybackGateway
import com.example.mirrortv.service.VolumeGateway
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * ExoPlayer（Media3）桥接层（PRD §9）：
 * - 实现 [PlaybackGateway] 与 [VolumeGateway]；
 * - 支持 HLS / MP4 / DASH，自定义 User-Agent 与请求头；
 * - 暴露 [exoPlayer] 供 UI（PlayerView）与引擎监听状态。
 */
class MediaPlayerController(context: Context) : PlaybackGateway, VolumeGateway {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    // 静音状态自维护：isStreamMute 仅 API 23+ 存在，低版本盒子（API 21/22）需自行跟踪
    private var muted = false
    private var volumeBeforeMute = 0

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(appContext).build()

    /** Media3 要求播放器只能在主线程（application thread）访问，所有调用经此 Handler 派发。 */
    private val mainHandler = Handler(Looper.getMainLooper())

    /** 播放致命错误回调（已尝试换源重试后仍失败），由引擎转给 AVTransport 状态机。 */
    var onFatalError: ((String) -> Unit)? = null

    // 当前加载状态（用于失败后换源类型重试）
    private var pendingUri: String? = null
    private var pendingHeaders: Map<String, String> = emptyMap()
    private var loadAttempt = 0

    init {
        // 播放失败 → 先尝试换源类型重试；重试耗尽才通过 onFatalError 上报
        // addListener 也必须在主线程调用
        runOnMain {
            exoPlayer.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    handlePlaybackError(error)
                }
            })
        }
    }

    // ---- 主线程派发 ----

    /** 在主线程执行播放器命令（异步，不等待）。 */
    private fun runOnMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post { runCatching { action() }.onFailure { e -> AppLog.e("player cmd error: ${e.message}") } }
        }
    }

    /** 在主线程执行并同步等待返回值（用于查询，超时 3s）。 */
    private fun <T> callOnMain(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val latch = CountDownLatch(1)
        val resultRef = java.util.concurrent.atomic.AtomicReference<T?>()
        val failureRef = java.util.concurrent.atomic.AtomicReference<Throwable?>()
        mainHandler.post {
            try {
                resultRef.set(block())
            } catch (t: Throwable) {
                failureRef.set(t)
            } finally {
                latch.countDown()
            }
        }
        try {
            latch.await(3, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        failureRef.get()?.let { throw it }
        return resultRef.get() as T
    }

    override fun prepare(uri: String, requestHeaders: Map<String, String>) {
        pendingUri = uri
        pendingHeaders = requestHeaders
        loadAttempt = 0
        runOnMain { loadWithAttempt() }
    }

    /** 按当前尝试次数加载媒体源；失败时自动切换源类型重试（优酷等 URL 可能被误判）。必须在主线程调用。 */
    private fun loadWithAttempt() {
        val uri = pendingUri ?: return
        val src = sourceForAttempt(uri)
        // 重试时换浏览器 UA（部分 CDN 校验 User-Agent，如优酷 pl.youku.com）
        val ua = if (loadAttempt == 0) USER_AGENT else BROWSER_UA
        AppLog.i("load attempt #$loadAttempt type=$src ua=$ua uri=$uri")
        exoPlayer.setMediaSource(buildMediaSource(uri, pendingHeaders, src, ua))
        exoPlayer.prepare()
    }

    private fun sourceForAttempt(uri: String): SourceType {
        if (MediaTypeDetector.isDash(uri)) return SourceType.DASH
        if (loadAttempt == 0) {
            return if (MediaTypeDetector.isHls(uri)) SourceType.HLS else SourceType.PROGRESSIVE
        }
        // 第 1 次重试：换成另一种类型（国内视频 App 多为 HLS，未知类型优先再试 HLS）
        return if (MediaTypeDetector.isHls(uri)) SourceType.PROGRESSIVE else SourceType.HLS
    }

    private fun handlePlaybackError(error: PlaybackException) {
        val uri = pendingUri
        if (uri != null && loadAttempt < MAX_LOAD_ATTEMPTS - 1) {
            loadAttempt++
            AppLog.w("playback error ${error.errorCodeName}, retrying as alternate source (#$loadAttempt)")
            loadWithAttempt()
            return
        }
        AppLog.e("fatal playback error: ${error.errorCodeName}: ${error.message}")
        onFatalError?.invoke((error.errorCodeName ?: "ERROR") + ": " + (error.message ?: ""))
    }

    override fun play() {
        runOnMain { exoPlayer.play() }
    }

    override fun pause() {
        runOnMain { exoPlayer.pause() }
    }

    override fun stop() {
        runOnMain { exoPlayer.stop() }
    }

    override fun seekTo(positionMs: Long) {
        runOnMain { exoPlayer.seekTo(positionMs.coerceAtLeast(0)) }
    }

    override fun currentPositionMs(): Long = callOnMain {
        exoPlayer.currentPosition.takeIf { it != C.TIME_UNSET } ?: 0L
    }

    override fun durationMs(): Long = callOnMain {
        exoPlayer.duration.takeIf { it != C.TIME_UNSET && it >= 0 } ?: -1L
    }

    override fun isReady(): Boolean = callOnMain { exoPlayer.playbackState == Player.STATE_READY }

    override fun isPlaying(): Boolean = callOnMain { exoPlayer.isPlaying }

    override fun release() {
        runOnMain { exoPlayer.release() }
    }

    // ---- VolumeGateway ----

    override fun getVolume(): Int {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) return 0
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
    }

    override fun setVolume(volume: Int) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = (volume * max / 100).coerceIn(0, max)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        if (volume > 0) muted = false
    }

    override fun getMute(): Boolean = muted

    override fun setMute(mute: Boolean) {
        if (mute) {
            volumeBeforeMute = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
            muted = true
        } else {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volumeBeforeMute, 0)
            muted = false
        }
    }

    // ---- MediaSource 构建 ----

    private enum class SourceType { HLS, DASH, PROGRESSIVE }

    private fun buildMediaSource(
        uri: String,
        requestHeaders: Map<String, String>,
        type: SourceType,
        userAgent: String,
    ): MediaSource {
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(READ_TIMEOUT_MS)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(requestHeaders)
        val mediaItem = MediaItem.fromUri(uri)
        return when (type) {
            SourceType.HLS -> HlsMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
            SourceType.DASH -> DashMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
            SourceType.PROGRESSIVE -> ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
        }
    }

    companion object {
        const val TAG = "MirrorTV"
        // 重试时使用的浏览器 UA：部分 CDN 对非浏览器 UA 拒绝返回清单（如优酷）
        const val BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 10; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        const val USER_AGENT = "MirrorScreenTV/1.0 (Android)"
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 30_000
        private const val MAX_LOAD_ATTEMPTS = 2
    }
}
