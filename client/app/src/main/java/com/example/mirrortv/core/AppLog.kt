package com.example.mirrortv.core

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue

/**
 * 应用内日志：
 * - 同时写 logcat（标签 MirrorTV，可 adb 抓取）与内存环形缓冲（可在 TV 上直接查看）；
 * - 落盘到 app 外部目录 `Android/data/<pkg>/files/mirrortv_log.txt`（adb pull 可取）。
 * 用于解决"电视黑屏看不到信息"类问题的现场诊断。
 */
object AppLog {

    private const val TAG = "MirrorTV"
    private const val MAX_LINES = 800
    private val buffer = ArrayBlockingQueue<String>(MAX_LINES)
    private var logFile: File? = null

    fun init(context: Context) {
        if (logFile != null) return
        try {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            logFile = File(dir, "mirrortv_log.txt")
            logFile?.appendText("==== 启动 ${stamp()} ====\n")
        } catch (e: Exception) {
            Log.w(TAG, "AppLog init failed: ${e.message}")
        }
    }

    fun i(msg: String) {
        Log.i(TAG, msg)
        append(msg)
    }

    fun w(msg: String) {
        Log.w(TAG, msg)
        append("W " + msg)
    }

    fun e(msg: String) {
        Log.e(TAG, msg)
        append("E " + msg)
    }

    @Synchronized
    private fun append(line: String) {
        val stamped = stamp() + " " + line
        if (buffer.size >= MAX_LINES) buffer.poll()
        buffer.offer(stamped)
        try {
            logFile?.appendText(stamped + "\n")
        } catch (_: Exception) {
        }
    }

    private fun stamp(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    /** 最近日志（内存环形缓冲，最新在前）。 */
    fun dump(): String = buffer.toList().reversed().joinToString("\n")
}
