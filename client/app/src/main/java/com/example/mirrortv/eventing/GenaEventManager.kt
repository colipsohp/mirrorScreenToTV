package com.example.mirrortv.eventing

import java.net.HttpURLConnection
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** GENA 订阅（PRD §8.5）。 */
data class Subscription(
    val sid: String,
    val callbackUrl: String,
    var expiresAtMs: Long,
    val timeoutSec: Long,
)

/**
 * GENA 事件管理：SUBSCRIBE / 续约 / UNSUBSCRIBE / NOTIFY 推送。
 * 以事件路径（eventSubURL）为键管理订阅；推送失败或过期即清理。
 */
class GenaEventManager(
    private val defaultTimeoutSec: Long = 1800,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val subs = ConcurrentHashMap<String, MutableList<Subscription>>()
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "gena-push").apply { isDaemon = true }
    }

    fun subscribe(eventPath: String, callbackUrl: String, timeoutHeader: String?): Subscription {
        val t = parseTimeout(timeoutHeader) ?: defaultTimeoutSec
        val s = Subscription("uuid:" + UUID.randomUUID(), callbackUrl, clock() + t * 1000, t)
        subs.computeIfAbsent(eventPath) { mutableListOf() }.add(s)
        return s
    }

    fun renew(eventPath: String, sid: String, timeoutHeader: String?): Subscription? {
        val t = parseTimeout(timeoutHeader) ?: defaultTimeoutSec
        val list = subs[eventPath] ?: return null
        val s = list.find { it.sid == sid } ?: return null
        s.expiresAtMs = clock() + t * 1000
        return s
    }

    fun unsubscribe(eventPath: String, sid: String): Boolean {
        val list = subs[eventPath] ?: return false
        val removed = list.removeAll { it.sid == sid }
        if (list.isEmpty()) subs.remove(eventPath)
        return removed
    }

    /** 向某事件路径的所有有效订阅推送事件体（异步）。 */
    fun notify(eventPath: String, body: String) {
        val now = clock()
        val list = subs[eventPath] ?: return
        val valid = list.filter { it.expiresAtMs > now }
        if (valid.size != list.size) {
            list.retainAll { it.expiresAtMs > now }
        }
        for (s in valid) {
            executor.execute {
                if (!postNotify(s.callbackUrl, body)) {
                    list.remove(s)
                }
            }
        }
    }

    private fun postNotify(callbackUrl: String, body: String): Boolean {
        return try {
            val conn = java.net.URI(callbackUrl).toURL().openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 3000
            conn.readTimeout = 3000
            conn.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            conn.setRequestProperty("NT", "upnp:event")
            conn.setRequestProperty("NTS", "upnp:propchange")
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            code in 200..299
        } catch (e: Exception) {
            false
        }
    }

    fun shutdown() {
        executor.shutdownNow()
        subs.clear()
    }

    private fun parseTimeout(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val v = header.trim().removePrefix("Second-").toLongOrNull() ?: return null
        return v.coerceIn(60, 86400)
    }
}
