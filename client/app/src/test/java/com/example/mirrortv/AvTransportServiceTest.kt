package com.example.mirrortv

import com.example.mirrortv.service.AvTransportService
import com.example.mirrortv.service.TransportState
import com.example.mirrortv.service.UPnPException
import com.example.mirrortv.service.UpnpError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvTransportServiceTest {

    private val gateway = FakePlaybackGateway()
    private val service = AvTransportService(gateway)

    @Test
    fun `initial state is NO_MEDIA_PRESENT`() {
        assertEquals(TransportState.NO_MEDIA_PRESENT, service.transportState)
    }

    @Test
    fun `setCurrentUri transitions to TRANSITIONING and prepares`() {
        service.setCurrentUri("http://example.com/a.m3u8", "")
        assertEquals(TransportState.TRANSITIONING, service.transportState)
        assertEquals("http://example.com/a.m3u8", gateway.preparedUri)
        assertEquals("http://example.com/a.m3u8", service.currentUri)
    }

    @Test(expected = UPnPException::class)
    fun `invalid uri returns 716`() {
        try {
            service.setCurrentUri("file:///local.mp4", "")
        } catch (e: UPnPException) {
            assertEquals(UpnpError.INVALID_CURRENT_URI, e.errorCode)
            throw e
        }
    }

    @Test
    fun `play from TRANSITIONING works`() {
        service.setCurrentUri("http://example.com/a.mp4", "")
        service.play()
        assertEquals(TransportState.PLAYING, service.transportState)
        assertEquals(1, gateway.playCount)
    }

    @Test(expected = UPnPException::class)
    fun `play without media returns 701`() {
        try {
            service.play()
        } catch (e: UPnPException) {
            assertEquals(UpnpError.TRANSITION_NOT_AVAILABLE, e.errorCode)
            throw e
        }
    }

    @Test
    fun `pause only from PLAYING`() {
        service.setCurrentUri("http://example.com/a.mp4", "")
        service.play()
        service.pause()
        assertEquals(TransportState.PAUSED_PLAYBACK, service.transportState)
        assertEquals(1, gateway.pauseCount)
    }

    @Test(expected = UPnPException::class)
    fun `pause when not playing returns 701`() {
        try {
            service.pause()
        } catch (e: UPnPException) {
            assertEquals(UpnpError.TRANSITION_NOT_AVAILABLE, e.errorCode)
            throw e
        }
    }

    @Test
    fun `stop returns to STOPPED`() {
        service.setCurrentUri("http://example.com/a.mp4", "")
        service.play()
        service.stop()
        assertEquals(TransportState.STOPPED, service.transportState)
    }

    @Test
    fun `seek parses time and seeks`() {
        service.setCurrentUri("http://example.com/a.mp4", "")
        service.play()
        service.seek("REL_TIME", "0:01:30")
        assertEquals(90_000L, gateway.lastSeek)
    }

    @Test(expected = UPnPException::class)
    fun `seek with invalid time returns 402`() {
        service.setCurrentUri("http://example.com/a.mp4", "")
        service.play()
        try {
            service.seek("REL_TIME", "abc")
        } catch (e: UPnPException) {
            assertEquals(UpnpError.INVALID_ARGS, e.errorCode)
            throw e
        }
    }

    @Test
    fun `parseTime handles H M S and fraction`() {
        assertEquals(90_000L, AvTransportService.parseTime("0:01:30"))
        assertEquals(3_723_000L, AvTransportService.parseTime("1:02:03"))
        assertEquals(90_500L, AvTransportService.parseTime("0:01:30.500"))
        assertNull(AvTransportService.parseTime("abc"))
        assertNull(AvTransportService.parseTime("0:99:00"))
    }

    @Test
    fun `formatTime formats correctly`() {
        assertEquals("0:00:00", AvTransportService.formatTime(0))
        assertEquals("0:01:30", AvTransportService.formatTime(90_000))
        assertEquals("1:02:03", AvTransportService.formatTime(3_723_000))
        assertEquals("0:00:00", AvTransportService.formatTime(-1))
    }

    @Test
    fun `getPositionInfo returns track info`() {
        service.setCurrentUri("http://example.com/a.mp4", "")
        gateway.positionMs = 30_000
        val info = service.getPositionInfo()
        assertEquals("1", info["Track"])
        assertEquals("0:02:00", info["TrackDuration"])
        assertEquals("0:00:30", info["RelTime"])
        assertEquals("http://example.com/a.mp4", info["TrackURI"])
    }

    @Test
    fun `getPositionInfo never fails when gateway throws`() {
        // 回归：优酷轮询 GetPositionInfo 时播放器属性访问异常，绝不能返回 500（否则手机端中止投屏）
        val throwing = object : FakePlaybackGateway() {
            override fun currentPositionMs(): Long = throw IllegalStateException("wrong thread")
            override fun durationMs(): Long = throw IllegalStateException("wrong thread")
        }
        val svc = AvTransportService(throwing)
        val info = svc.getPositionInfo()
        assertEquals("0:00:00", info["RelTime"])
        assertEquals("0:00:00", info["TrackDuration"])
    }

    @Test
    fun `natural end transitions to STOPPED`() {
        service.setCurrentUri("http://example.com/a.mp4", "")
        service.play()
        service.onPlaybackEnded()
        assertEquals(TransportState.STOPPED, service.transportState)
    }

    @Test
    fun `pollPositionChange returns true when position advanced 1s`() {
        service.setCurrentUri("http://example.com/a.mp4", "")
        service.play()
        gateway.positionMs = 1_000
        assertTrue(service.pollPositionChange())
    }

    @Test
    fun `title extracted from metadata`() {
        service.setCurrentUri(
            "http://example.com/a.mp4",
            "&lt;DIDL-Lite&gt;&lt;dc:title&gt;我的视频&lt;/dc:title&gt;&lt;/DIDL-Lite&gt;",
        )
        assertEquals("我的视频", service.currentTitle)
    }
}
