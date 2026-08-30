package com.example.mirrortv.player

/**
 * 媒体类型检测（纯逻辑，可 JVM 单元测试）。
 *
 * 关键：不能用 `uri.endsWith(".m3u8")` 判断——国内视频 App 投屏地址几乎都带鉴权参数，
 * 形如 `http://xxx/index.m3u8?sign=abc&t=123`，结尾不是 `.m3u8`，会把 HLS 误判成 MP4 导致黑屏。
 * 必须先去掉 query / fragment，再取最后一个路径段判断扩展名。
 *
 * 特例：优酷（Youku）投屏地址最后一段是 `m3u8`（无点号）：
 *   `http://pl.youku.com/playlist/m3u8?ctype=12&ep=xxx&key=xxx`
 * 必须同时匹配 `m3u8`（无点）与 `.m3u8`（带点）两种形式。
 */
object MediaTypeDetector {

    fun isHls(uri: String): Boolean {
        val seg = lastSegment(uri)
        return seg.equals("m3u8", ignoreCase = true) || seg.endsWith(".m3u8", ignoreCase = true)
    }

    fun isDash(uri: String): Boolean {
        val seg = lastSegment(uri)
        return seg.equals("mpd", ignoreCase = true) || seg.endsWith(".mpd", ignoreCase = true)
    }

    /** 取 URL 最后一个路径段（去掉 query 与 fragment，大小写不敏感）。 */
    private fun lastSegment(uri: String): String {
        val noQuery = uri.substringBefore('?').substringBefore('#')
        val trimmed = noQuery.trimEnd('/')
        return trimmed.substringAfterLast('/')
    }
}
