package com.example.mirrortv

import com.example.mirrortv.service.LastChangeBuilder
import com.example.mirrortv.service.TransportState
import org.junit.Assert.assertTrue
import org.junit.Test

class LastChangeBuilderTest {

    @Test
    fun `AVT event contains playing state and position`() {
        val xml = LastChangeBuilder.avTransport(
            state = TransportState.PLAYING,
            durationMs = 120_000,
            positionMs = 30_000,
            uri = "http://example.com/a.mp4",
        )
        assertTrue(xml.contains("xmlns=\"urn:schemas-upnp-org:metadata-1-0/AVT/\""))
        assertTrue(xml.contains("<TransportState val=\"PLAYING\"/>"))
        assertTrue(xml.contains("<TransportStatus val=\"OK\"/>"))
        assertTrue(xml.contains("<CurrentTransportActions val=\"Stop,Pause,Seek\"/>"))
        assertTrue(xml.contains("<CurrentTrackDuration val=\"0:02:00\"/>"))
        assertTrue(xml.contains("<RelativeTimePosition val=\"0:00:30\"/>"))
        assertTrue(xml.contains("http://example.com/a.mp4"))
    }

    @Test
    fun `RCS event contains volume and mute`() {
        val xml = LastChangeBuilder.rendering(volume = 55, mute = false)
        assertTrue(xml.contains("xmlns=\"urn:schemas-upnp-org:metadata-1-0/RCS/\""))
        assertTrue(xml.contains("<Volume channel=\"Master\" val=\"55\"/>"))
        assertTrue(xml.contains("<Mute channel=\"Master\" val=\"0\"/>"))
    }
}
