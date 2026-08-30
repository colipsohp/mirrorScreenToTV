package com.example.mirrortv

import com.example.mirrortv.upnp.DeviceDescription
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceDescriptionTest {

    @Test
    fun `rootDesc contains device type and three services`() {
        val xml = DeviceDescription.build("uuid:abc", "客厅电视")
        assertTrue(xml.contains("<deviceType>urn:schemas-upnp-org:device:MediaRenderer:1</deviceType>"))
        assertTrue(xml.contains("<friendlyName>客厅电视</friendlyName>"))
        assertTrue(xml.contains("<UDN>uuid:abc</UDN>"))
        assertTrue(xml.contains("urn:schemas-upnp-org:service:AVTransport:1"))
        assertTrue(xml.contains("urn:schemas-upnp-org:service:ConnectionManager:1"))
        assertTrue(xml.contains("urn:schemas-upnp-org:service:RenderingControl:1"))
        assertTrue(xml.contains("<controlURL>/upnp/control/AVTransport1</controlURL>"))
        assertTrue(xml.contains("<eventSubURL>/upnp/event/AVTransport1</eventSubURL>"))
    }

    @Test
    fun `friendly name is XML escaped`() {
        val xml = DeviceDescription.build("uuid:abc", "TV & <客厅>")
        assertTrue(xml.contains("<friendlyName>TV &amp; &lt;客厅&gt;</friendlyName>"))
        assertTrue(!xml.contains("<friendlyName>TV & <客厅></friendlyName>"))
    }
}
