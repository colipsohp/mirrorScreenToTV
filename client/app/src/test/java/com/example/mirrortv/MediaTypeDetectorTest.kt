package com.example.mirrortv

import com.example.mirrortv.player.MediaTypeDetector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 针对"HLS 地址带鉴权参数被误判为 MP4"黑屏问题的回归测试。
 */
class MediaTypeDetectorTest {

    @Test
    fun `plain m3u8 detected as HLS`() {
        assertTrue(MediaTypeDetector.isHls("http://example.com/video.m3u8"))
    }

    @Test
    fun `m3u8 with query params detected as HLS`() {
        // 国内视频 App 常见：带 sign/t 等鉴权参数
        assertTrue(MediaTypeDetector.isHls("http://example.com/index.m3u8?sign=abc&t=123"))
        assertTrue(MediaTypeDetector.isHls("https://cdn.example.com/playlist.m3u8?token=xyz&expires=9999"))
    }

    @Test
    fun `m3u8 with fragment detected as HLS`() {
        assertTrue(MediaTypeDetector.isHls("http://example.com/index.m3u8#frag"))
    }

    @Test
    fun `m3u8 uppercase detected as HLS`() {
        assertTrue(MediaTypeDetector.isHls("http://example.com/VIDEO.M3U8?sign=1"))
    }

    @Test
    fun `youku style m3u8 without dot detected as HLS`() {
        // 优酷投屏地址：最后一段是 m3u8（无点号）+ 大量鉴权参数
        assertTrue(MediaTypeDetector.isHls("http://pl.youku.com/playlist/m3u8?ctype=12&ep=abc&key=def"))
        assertTrue(MediaTypeDetector.isHls("http://pl.youku.com/playlist/m3u8"))
        assertTrue(MediaTypeDetector.isHls("http://cdn.example.com/stream/M3U8?sign=1"))
    }

    @Test
    fun `mp4 and other URLs not HLS`() {
        assertFalse(MediaTypeDetector.isHls("http://example.com/video.mp4?sign=abc"))
        assertFalse(MediaTypeDetector.isHls("http://example.com/video"))
        assertFalse(MediaTypeDetector.isHls("http://example.com/"))
        // m3u9 不是 m3u8，不应误判
        assertFalse(MediaTypeDetector.isHls("http://example.com/a/b/c/index.m3u9"))
    }

    @Test
    fun `dash detected correctly`() {
        assertTrue(MediaTypeDetector.isDash("http://example.com/manifest.mpd?sign=abc"))
        assertFalse(MediaTypeDetector.isDash("http://example.com/manifest.m3u8"))
    }

    @Test
    fun `path with directories and query`() {
        assertTrue(MediaTypeDetector.isHls("http://example.com/a/b/c/index.m3u8?token=123"))
        assertFalse(MediaTypeDetector.isHls("http://example.com/a/b/c/index.m3u9"))
    }
}
