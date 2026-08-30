package com.example.mirrortv.engine

import android.content.Context
import android.content.Intent
import androidx.media3.common.Player
import com.example.mirrortv.core.AppLog
import com.example.mirrortv.core.DeviceConfig
import com.example.mirrortv.core.LanIp
import com.example.mirrortv.eventing.GenaEventManager
import com.example.mirrortv.http.ControlHttpServer
import com.example.mirrortv.player.MediaPlayerController
import com.example.mirrortv.service.AvTransportService
import com.example.mirrortv.service.LastChangeBuilder
import com.example.mirrortv.service.RenderingControlService
import com.example.mirrortv.service.TransportState
import com.example.mirrortv.ssdp.SsdpIdentity
import com.example.mirrortv.ssdp.SsdpServer
import com.example.mirrortv.ui.MainActivity
import com.example.mirrortv.upnp.DeviceDescription
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 主界面展示的引擎状态。 */
data class UiState(
    val deviceName: String = "",
    val ip: String = "",
    val statusText: String = "",
    val currentTitle: String = "",
    val currentUri: String = "",
    val transportState: TransportState = TransportState.NO_MEDIA_PRESENT,
    val lastError: String = "",
)

/**
 * 投屏引擎：协调 SSDP 发现、HTTP/UPnP 控制、GENA 事件与 ExoPlayer（PRD §5.3 / §6）。
 * 进程级单例，由前台服务启动，UI 通过 [uiState] 观察。
 */
object CastEngine {

    private const val POSITION_PUSH_INTERVAL_SEC = 5L

    @Volatile
    private var started = false

    @Volatile
    private var context: Context? = null

    lateinit var config: DeviceConfig
        private set
    lateinit var player: MediaPlayerController
        private set
    lateinit var avTransport: AvTransportService
        private set
    lateinit var renderingControl: RenderingControlService
        private set
    lateinit var gena: GenaEventManager
        private set
    lateinit var ssdp: SsdpServer
        private set
    lateinit var httpServer: ControlHttpServer
        private set

    private val ticker = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "position-ticker").apply { isDaemon = true }
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState

    @Volatile
    private var wasCasting = false

    @Volatile
    private var loadingStallMs = 0L

    // 仅状态变化时记录日志（避免播放中每 5s 刷屏）
    private var lastLoggedState: TransportState? = null
    private var lastLoggedTitle = ""
    private var lastLoggedErr = ""

    @Synchronized
    fun start(appContext: Context) {
        if (started) return
        context = appContext.applicationContext
        config = DeviceConfig(context!!)
        player = MediaPlayerController(context!!)
        avTransport = AvTransportService(player)
        avTransport.errorSink = { msg -> AppLog.w(msg) }
        renderingControl = RenderingControlService(player)
        gena = GenaEventManager()

        // 播放器事件 → AVTransport 状态机（错误走 MediaPlayerController.onFatalError，含换源重试）
        player.exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> avTransport.onPlayerReady()
                    Player.STATE_ENDED -> avTransport.onPlaybackEnded()
                }
            }
        })
        player.onFatalError = { msg -> avTransport.onPlayerError(msg) }

        // 更新 LAN IP 与 HTTP 端口
        val ip = LanIp.getIpAddress(context!!)
        config.lanIp = ip

        AppLog.init(context!!)
        AppLog.i("engine start: ip=$ip")

        httpServer = ControlHttpServer(
            avTransport = avTransport,
            renderingControl = renderingControl,
            gena = gena,
            deviceUuid = config.deviceUuid,
            deviceNameProvider = { config.deviceName },
            preferredPort = if (config.port > 0) config.port else DeviceConfig.DEFAULT_PORT,
        )
        httpServer.start()
        config.port = httpServer.actualPort

        // SSDP 发现
        ssdp = SsdpServer(context!!, ::ssdpIdentity)
        ssdp.start()
        ssdp.announce("ssdp:alive")

        // 状态变化 → GENA 推送 + UI
        avTransport.listener = object : AvTransportService.Listener {
            override fun onTransportChanged() {
                pushAvtEvent()
                updateUi()
            }
        }
        renderingControl.listener = object : RenderingControlService.Listener {
            override fun onRenderingChanged() {
                pushRcsEvent()
            }
        }

        // 播放中周期性推送进度（PRD §8.5：每 5s）+ 加载看门狗
        ticker.scheduleAtFixedRate(
            {
                runCatching {
                    // 看门狗：PLAYING/TRANSITIONING 但播放器长时间未就绪 → 提示加载异常（保持连接状态）
                    val st = avTransport.transportState
                    val ready = player.isReady()
                    if ((st == TransportState.PLAYING || st == TransportState.TRANSITIONING) && !ready) {
                        loadingStallMs += POSITION_PUSH_INTERVAL_SEC * 1000
                        if (loadingStallMs >= LOADING_TIMEOUT_MS) {
                            loadingStallMs = 0
                            avTransport.reportError("视频加载超时：可能需登录/防盗链，或片源格式不支持")
                        }
                    } else {
                        if (loadingStallMs != 0L) {
                            loadingStallMs = 0
                            avTransport.reportError("")
                        }
                    }
                    if (avTransport.pollPositionChange()) {
                        pushAvtEvent()
                        updateUi()
                    }
                }
            },
            POSITION_PUSH_INTERVAL_SEC,
            POSITION_PUSH_INTERVAL_SEC,
            TimeUnit.SECONDS,
        )

        started = true
        updateUi()
    }

    @Synchronized
    fun stop() {
        if (!started) return
        started = false
        ticker.shutdownNow()
        runCatching { ssdp.stop() }
        runCatching { httpServer.stop() }
        runCatching { gena.shutdown() }
        runCatching { player.release() }
    }

    /** 修改设备名称：立即生效并重新宣告（PRD FR-03）。 */
    @Synchronized
    fun setDeviceName(name: String) {
        config.deviceName = name
        runCatching {
            ssdp.announce("ssdp:byebye")
            ssdp.announce("ssdp:alive")
        }
        updateUi()
    }

    /** 恢复默认配置并重新宣告。 */
    @Synchronized
    fun resetConfig() {
        config.reset()
        runCatching {
            ssdp.announce("ssdp:byebye")
            ssdp.announce("ssdp:alive")
        }
        updateUi()
    }

    fun isRunning(): Boolean = started

    private fun ssdpIdentity(): SsdpIdentity {
        val ctx = context ?: return SsdpIdentity("", "", "uuid:0", DeviceDescription.DEVICE_TYPE, emptyList())
        val ip = LanIp.getIpAddress(ctx).ifEmpty { config.lanIp }
        return SsdpIdentity(
            location = "http://$ip:${config.port}/rootDesc.xml",
            server = "Android/10 UPnP/1.0 MirrorScreenTV/1.0",
            uuid = config.deviceUuid,
            deviceType = DeviceDescription.DEVICE_TYPE,
            serviceTypes = listOf(
                DeviceDescription.AVT_TYPE,
                DeviceDescription.CM_TYPE,
                DeviceDescription.RC_TYPE,
            ),
        )
    }

    private fun pushAvtEvent() {
        if (!started) return
        gena.notify(
            ControlHttpServer.PATH_AVT_EVENT,
            LastChangeBuilder.avTransport(
                state = avTransport.transportState,
                durationMs = player.durationMs(),
                positionMs = player.currentPositionMs(),
                uri = avTransport.currentUri,
            ),
        )
    }

    private fun pushRcsEvent() {
        if (!started) return
        gena.notify(
            ControlHttpServer.PATH_RC_EVENT,
            LastChangeBuilder.rendering(renderingControl.getVolume(), renderingControl.getMute()),
        )
    }

    private fun updateUi() {
        if (!started) return
        val state = avTransport.transportState
        val title = avTransport.currentTitle
        val err = avTransport.lastError
        val statusText = when (state) {
            TransportState.NO_MEDIA_PRESENT, TransportState.STOPPED ->
                if (err.isNotEmpty()) {
                    "播放失败：$err\n等待投屏：请在手机视频App点击投屏，选择「${config.deviceName}」"
                } else {
                    "等待投屏：请在手机视频App点击投屏，选择「${config.deviceName}」"
                }
            TransportState.TRANSITIONING -> "正在连接…"
            TransportState.PLAYING -> "正在投屏：$title"
            TransportState.PAUSED_PLAYBACK -> "已暂停：$title"
        }
        val casting = state == TransportState.PLAYING ||
            state == TransportState.PAUSED_PLAYBACK ||
            state == TransportState.TRANSITIONING
        // 收到投屏时自动把 App 拉回前台，保证视频 Surface 存在（用户按 Home 退出后也能出画面）
        if (casting && !wasCasting) {
            AppLog.i("casting started, bringing UI to front")
            bringUiToFront()
        }
        wasCasting = casting
        if (state != lastLoggedState || title != lastLoggedTitle || err != lastLoggedErr) {
            AppLog.i("state=$state title=$title err=$err")
            lastLoggedState = state
            lastLoggedTitle = title
            lastLoggedErr = err
        }
        _uiState.value = UiState(
            deviceName = config.deviceName,
            ip = config.lanIp,
            statusText = statusText,
            currentTitle = title,
            currentUri = avTransport.currentUri ?: "",
            transportState = state,
            lastError = err,
        )
    }

    private fun bringUiToFront() {
        val ctx = context ?: return
        try {
            val intent = Intent(ctx, MainActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            ctx.startActivity(intent)
        } catch (e: Exception) {
            AppLog.w("bringUiToFront failed: ${e.message}")
        }
    }

    private const val TAG = "MirrorTV"
    private const val LOADING_TIMEOUT_MS = 15_000L
}
