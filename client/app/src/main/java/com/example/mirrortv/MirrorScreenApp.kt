package com.example.mirrortv

import android.app.Application
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.example.mirrortv.core.AppLog

class MirrorScreenApp : Application() {

    override fun onCreate() {
        super.onCreate()
        installUncaughtExceptionHandler()
    }

    /**
     * 全局崩溃捕获：把堆栈写入应用日志（可 TV 查看 / adb 取），
     * 并尝试用 Toast 把崩溃原因显示到屏幕上（Toast 由系统渲染，Activity 崩溃后仍能显示）。
     */
    private fun installUncaughtExceptionHandler() {
        AppLog.init(this)
        val default = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val detail = throwable.javaClass.name + ": " + (throwable.message ?: "") +
                    "\n" + Log.getStackTraceString(throwable)
                AppLog.e("CRASH in ${thread.name}\n$detail")
                if (Looper.getMainLooper().thread === thread) {
                    Toast.makeText(
                        this,
                        "应用异常：${throwable.message ?: throwable.javaClass.simpleName}",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } catch (_: Exception) {
            }
            default?.uncaughtException(thread, throwable)
        }
    }
}
