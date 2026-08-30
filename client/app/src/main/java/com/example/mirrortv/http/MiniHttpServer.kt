package com.example.mirrortv.http

import java.io.BufferedOutputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** 一次 HTTP 请求。 */
data class HttpRequest(
    val method: String,
    val path: String,
    val headers: Map<String, String>,
    val body: ByteArray,
)

/** 一次 HTTP 响应。 */
data class HttpResponse(
    val status: Int,
    val contentType: String,
    val body: ByteArray? = null,
    val headers: Map<String, String> = emptyMap(),
) {
    companion object {
        fun of(status: Int): HttpResponse = HttpResponse(status, "text/plain", null)
        fun text(status: Int, content: String): HttpResponse =
            HttpResponse(status, "text/plain; charset=utf-8", content.toByteArray(Charsets.UTF_8))
        fun xml(status: Int, content: String): HttpResponse =
            HttpResponse(status, "text/xml; charset=utf-8", content.toByteArray(Charsets.UTF_8))
    }
}

/**
 * 迷你 HTTP 服务器（零依赖，Android 可用）。
 * 支持任意方法（GET/POST/SUBSCRIBE/UNSUBSCRIBE），读取 Content-Length 请求体。
 * PRD §5.2：自研轻量方案（Android 不含 com.sun.net.httpserver）。
 */
class MiniHttpServer(
    private val handler: (HttpRequest) -> HttpResponse,
    private val maxBodyBytes: Int = 2 * 1024 * 1024,
) {

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val pool = Executors.newFixedThreadPool(8) { r ->
        Thread(r, "mini-http").apply { isDaemon = true }
    }

    @Volatile
    var actualPort: Int = 0
        private set

    @Volatile
    var lastError: String? = null
        private set

    /** 从 preferredPort 开始尝试绑定，失败自动 +1（PRD §8.2）。 */
    fun start(preferredPort: Int): Boolean {
        var port = preferredPort
        for (attempt in 0 until 20) {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(port))
                serverSocket = ss
                actualPort = port
                running.set(true)
                pool.execute { acceptLoop(ss) }
                lastError = null
                return true
            } catch (e: java.io.IOException) {
                port++
            }
        }
        lastError = "cannot bind port from $preferredPort"
        return false
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        pool.shutdownNow()
        serverSocket = null
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (running.get()) {
            try {
                val socket = ss.accept()
                pool.execute { handleSocket(socket) }
            } catch (e: Exception) {
                if (running.get()) lastError = e.message
            }
        }
    }

    private fun handleSocket(socket: Socket) {
        try {
            socket.soTimeout = 15000
            val req = readRequest(socket.getInputStream()) ?: return
            val resp = runCatching { handler(req) }
                .getOrElse { HttpResponse.of(500) }
            writeResponse(socket, resp)
        } catch (e: Exception) {
            // 客户端异常断开等，忽略
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun readRequest(input: InputStream): HttpRequest? {
        val requestLine = readLine(input) ?: return null
        val parts = requestLine.split(" ")
        if (parts.size < 2) return null
        val method = parts[0]
        val path = parts[1].substringBefore('?')

        val headers = LinkedHashMap<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }

        var body = ByteArray(0)
        val contentLength = headers["content-length"]?.toIntOrNull()
        if (contentLength != null && contentLength > 0) {
            if (contentLength > maxBodyBytes) return null
            body = readExact(input, contentLength)
        }
        return HttpRequest(method, path, headers, body)
    }

    private fun readExact(input: InputStream, length: Int): ByteArray {
        val buf = ByteArray(length)
        var off = 0
        while (off < length) {
            val n = input.read(buf, off, length - off)
            if (n < 0) break
            off += n
        }
        return buf.copyOf(off)
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        var c = input.read()
        if (c == -1) return null
        while (c != -1 && c != '\n'.code) {
            if (c != '\r'.code) sb.append(c.toChar())
            c = input.read()
        }
        return sb.toString()
    }

    private fun writeResponse(socket: Socket, resp: HttpResponse) {
        val out = BufferedOutputStream(socket.getOutputStream())
        val body = resp.body ?: ByteArray(0)
        val header = StringBuilder()
        header.append("HTTP/1.1 ").append(resp.status).append(' ').append(reason(resp.status)).append("\r\n")
        header.append("Content-Type: ").append(resp.contentType).append("\r\n")
        header.append("Content-Length: ").append(body.size).append("\r\n")
        for ((k, v) in resp.headers) {
            header.append(k).append(": ").append(v).append("\r\n")
        }
        header.append("Connection: close\r\n")
        header.append("\r\n")
        out.write(header.toString().toByteArray(Charsets.UTF_8))
        if (body.isNotEmpty()) out.write(body)
        out.flush()
    }

    private fun reason(code: Int): String = when (code) {
        200 -> "OK"
        400 -> "Bad Request"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        412 -> "Precondition Failed"
        500 -> "Internal Server Error"
        else -> "OK"
    }
}
