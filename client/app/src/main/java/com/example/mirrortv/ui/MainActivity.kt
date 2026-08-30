package com.example.mirrortv.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.mirrortv.core.AppLog
import com.example.mirrortv.databinding.ActivityMainBinding
import com.example.mirrortv.engine.CastEngine
import com.example.mirrortv.engine.UiState
import com.example.mirrortv.service.CastForegroundService
import com.example.mirrortv.service.TransportState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 主界面（PRD §10）：首页状态卡 + 全屏播放层 + OSD。
 * 遥控器操作：Back 退出全屏回首页（投屏继续）；OK 显示/隐藏 OSD。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var osdJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        requestNotificationPermissionIfNeeded()

        // 保证引擎就绪（服务未启动时也直接初始化），再启动前台服务保活；任何异常不崩 UI
        runCatching {
            CastEngine.start(applicationContext)
            val serviceIntent = Intent(this, CastForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            binding.playerView.player = CastEngine.player.exoPlayer
            binding.playerView.useController = false
            binding.playerView.keepScreenOn = true
        }.onFailure { e ->
            AppLog.e("MainActivity init error: ${e.message}")
            binding.tvStatus.text = "初始化失败：${e.message}"
        }

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.btnLog.setOnClickListener { showLogDialog() }

        lifecycleScope.launch {
            CastEngine.uiState.collect { state ->
                runCatching { render(state) }
                    .onFailure { e -> AppLog.e("render error: ${e.message}") }
            }
        }
    }

    /** 在 TV 屏幕上直接查看运行日志（最新在前），便于现场诊断。 */
    private fun showLogDialog() {
        val logs = AppLog.dump()
        AlertDialog.Builder(this)
            .setTitle("运行日志")
            .setMessage(if (logs.isEmpty()) "暂无日志" else logs.take(5000))
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun render(state: UiState) {
        binding.tvDeviceName.text = state.deviceName
        binding.tvIp.text = "IP: ${state.ip}"
        binding.tvStatus.text = state.statusText

        val casting = state.transportState == TransportState.PLAYING ||
            state.transportState == TransportState.PAUSED_PLAYBACK ||
            state.transportState == TransportState.TRANSITIONING

        if (casting) {
            binding.homeView.visibility = View.GONE
            binding.playerOverlay.visibility = View.VISIBLE
            binding.tvCastStatus.text = buildCastStatus(state)
            showOsd("正在投屏：${state.currentTitle.ifEmpty { "视频" }}")
        } else {
            binding.playerOverlay.visibility = View.GONE
            binding.homeView.visibility = View.VISIBLE
        }
    }

    /** 播放层常驻状态栏：状态 + 标题 + 源地址 + 错误（不自动隐藏，便于诊断）。 */
    /** 播放层常驻状态栏：状态 + 标题 + 错误（源地址等调试信息不展示）。 */
    private fun buildCastStatus(state: UiState): String = buildString {
        append(
            when (state.transportState) {
                TransportState.PLAYING -> "▶ 正在播放"
                TransportState.PAUSED_PLAYBACK -> "⏸ 已暂停"
                TransportState.TRANSITIONING -> "⏳ 连接/缓冲中…"
                else -> ""
            }
        )
        if (state.currentTitle.isNotEmpty()) append(" ｜ ").append(state.currentTitle)
        if (state.lastError.isNotEmpty()) {
            append("\n⚠ ").append(state.lastError)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_BACK -> {
                if (binding.playerOverlay.visibility == View.VISIBLE) {
                    // 退出全屏回首页，投屏继续（PRD §10.3）
                    binding.playerOverlay.visibility = View.GONE
                    binding.homeView.visibility = View.VISIBLE
                    return true
                }
            }
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            -> {
                if (binding.playerOverlay.visibility == View.VISIBLE) {
                    showOsd(binding.osdText.text.toString())
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun showOsd(text: String) {
        binding.osdText.text = text
        binding.osdText.visibility = View.VISIBLE
        osdJob?.cancel()
        osdJob = lifecycleScope.launch {
            delay(3000)
            binding.osdText.visibility = View.GONE
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATION)
        }
    }

    companion object {
        private const val REQ_NOTIFICATION = 100
    }
}
