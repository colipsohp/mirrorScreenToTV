package com.example.mirrortv

import com.example.mirrortv.upnp.ScpdDocuments
import org.junit.Assert.assertTrue
import org.junit.Test

class ScpdDocumentsTest {

    @Test
    fun `AVT scpd has key actions and LastChange event var`() {
        val xml = ScpdDocuments.avTransport()
        assertTrue(xml.contains("<name>SetAVTransportURI</name>"))
        assertTrue(xml.contains("<name>Play</name>"))
        assertTrue(xml.contains("<name>Pause</name>"))
        assertTrue(xml.contains("<name>Stop</name>"))
        assertTrue(xml.contains("<name>Seek</name>"))
        assertTrue(xml.contains("<name>GetPositionInfo</name>"))
        assertTrue(xml.contains("""<stateVariable sendEvents="yes">"""))
        assertTrue(xml.contains("<name>LastChange</name>"))
    }

    @Test
    fun `CM scpd has GetProtocolInfo`() {
        val xml = ScpdDocuments.connectionManager()
        assertTrue(xml.contains("<name>GetProtocolInfo</name>"))
        assertTrue(xml.contains("<name>Source</name>"))
        assertTrue(xml.contains("<name>Sink</name>"))
    }

    @Test
    fun `RC scpd has volume and mute with LastChange event`() {
        val xml = ScpdDocuments.renderingControl()
        assertTrue(xml.contains("<name>SetVolume</name>"))
        assertTrue(xml.contains("<name>GetVolume</name>"))
        assertTrue(xml.contains("<name>SetMute</name>"))
        assertTrue(xml.contains("<name>LastChange</name>"))
    }
}
