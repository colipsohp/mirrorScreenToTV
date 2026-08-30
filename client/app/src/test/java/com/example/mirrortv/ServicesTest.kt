package com.example.mirrortv

import com.example.mirrortv.service.ConnectionManagerService
import com.example.mirrortv.service.RenderingControlService
import com.example.mirrortv.service.UPnPException
import com.example.mirrortv.service.UpnpError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServicesTest {

    @Test
    fun `connection manager sink includes m3u8 mimes`() {
        val sink = ConnectionManagerService.getProtocolInfo()["Sink"] ?: ""
        assertTrue(sink.contains("application/vnd.apple.mpegurl"))
        assertTrue(sink.contains("application/x-mpegURL"))
        assertTrue(sink.contains("video/x-mpegurl"))
        assertTrue(sink.contains("video/mp4"))
    }

    @Test
    fun `rendering control set volume in range`() {
        val gateway = FakePlaybackGateway()
        val rc = RenderingControlService(gateway)
        rc.setVolume(80)
        assertEquals(80, rc.getVolume())
        rc.setMute(true)
        assertEquals(true, rc.getMute())
    }

    @Test(expected = UPnPException::class)
    fun `rendering control rejects out of range volume`() {
        val rc = RenderingControlService(FakePlaybackGateway())
        try {
            rc.setVolume(101)
        } catch (e: UPnPException) {
            assertEquals(UpnpError.INVALID_ARGS, e.errorCode)
            throw e
        }
    }

    @Test
    fun `parseTime handles edge inputs`() {
        assertEquals(0L, com.example.mirrortv.service.AvTransportService.parseTime("0:00:00"))
        assertEquals(3_600_000L, com.example.mirrortv.service.AvTransportService.parseTime("1:00:00"))
    }
}
