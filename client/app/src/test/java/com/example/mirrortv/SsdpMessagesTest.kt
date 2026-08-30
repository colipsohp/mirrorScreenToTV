package com.example.mirrortv

import com.example.mirrortv.ssdp.SsdpIdentity
import com.example.mirrortv.ssdp.SsdpMessages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SsdpMessagesTest {

    private val identity = SsdpIdentity(
        location = "http://192.168.1.100:8090/rootDesc.xml",
        server = "Android/10 UPnP/1.0 MirrorScreenTV/1.0",
        uuid = "uuid:12345678-1234-1234-1234-123456789abc",
        deviceType = "urn:schemas-upnp-org:device:MediaRenderer:1",
        serviceTypes = listOf(
            "urn:schemas-upnp-org:service:AVTransport:1",
            "urn:schemas-upnp-org:service:ConnectionManager:1",
            "urn:schemas-upnp-org:service:RenderingControl:1",
        ),
    )

    @Test
    fun `parse valid M-SEARCH`() {
        val raw = "M-SEARCH * HTTP/1.1\r\n" +
            "HOST: 239.255.255.250:1900\r\n" +
            "MAN: \"ssdp:discover\"\r\n" +
            "MX: 2\r\n" +
            "ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n"
        val m = SsdpMessages.parseMSearch(raw)
        assertEquals("urn:schemas-upnp-org:device:MediaRenderer:1", m?.st)
        assertEquals("ssdp:discover", m?.man)
        assertEquals(2, m?.mx)
    }

    @Test
    fun `parse non M-SEARCH returns null`() {
        val m = SsdpMessages.parseMSearch("GET / HTTP/1.1\r\n\r\n")
        assertNull(m)
    }

    @Test
    fun `stMatches covers device and all`() {
        assertTrue(SsdpMessages.stMatches("urn:schemas-upnp-org:device:MediaRenderer:1", identity))
        assertTrue(SsdpMessages.stMatches("ssdp:all", identity))
        assertTrue(SsdpMessages.stMatches("upnp:rootdevice", identity))
        assertTrue(SsdpMessages.stMatches("urn:schemas-upnp-org:service:AVTransport:1", identity))
        assertFalse(SsdpMessages.stMatches("urn:schemas-upnp-org:device:MediaServer:1", identity))
    }

    @Test
    fun `stMatches accepts version-2 searches`() {
        // 芒果TV 等部分 App 搜索 v2 类型
        assertTrue(SsdpMessages.stMatches("urn:schemas-upnp-org:device:MediaRenderer:2", identity))
        assertTrue(SsdpMessages.stMatches("urn:schemas-upnp-org:service:AVTransport:2", identity))
        assertTrue(SsdpMessages.stMatches("urn:schemas-upnp-org:service:ConnectionManager:2", identity))
        assertTrue(SsdpMessages.stMatches("urn:schemas-upnp-org:service:RenderingControl:2", identity))
        assertFalse(SsdpMessages.stMatches("urn:schemas-upnp-org:device:MediaServer:2", identity))
    }

    @Test
    fun `mSearchResponse contains required headers`() {
        val resp = String(
            SsdpMessages.mSearchResponse(identity, identity.deviceType),
            Charsets.UTF_8,
        )
        assertTrue(resp.startsWith("HTTP/1.1 200 OK"))
        assertTrue(resp.contains("LOCATION: http://192.168.1.100:8090/rootDesc.xml"))
        assertTrue(resp.contains("ST: urn:schemas-upnp-org:device:MediaRenderer:1"))
        assertTrue(resp.contains("USN: uuid:12345678-1234-1234-1234-123456789abc::urn:schemas-upnp-org:device:MediaRenderer:1"))
        assertTrue(resp.contains("CACHE-CONTROL: max-age=1800"))
    }

    @Test
    fun `notify alive has correct NT and NTS`() {
        val data = String(
            SsdpMessages.notify(identity, "upnp:rootdevice", "ssdp:alive"),
            Charsets.UTF_8,
        )
        assertTrue(data.startsWith("NOTIFY * HTTP/1.1"))
        assertTrue(data.contains("HOST: 239.255.255.250:1900"))
        assertTrue(data.contains("NT: upnp:rootdevice"))
        assertTrue(data.contains("NTS: ssdp:alive"))
        assertTrue(data.contains("USN: uuid:12345678-1234-1234-1234-123456789abc::upnp:rootdevice"))
    }
}
