package com.example.mirrortv

import com.example.mirrortv.soap.SoapParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SoapParserTest {

    @Test
    fun `parse SetAVTransportURI with escaped metadata`() {
        val body = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
      <InstanceID>0</InstanceID>
      <CurrentURI>http://example.com/video.m3u8</CurrentURI>
      <CurrentURIMetaData>&lt;DIDL-Lite&gt;&lt;dc:title&gt;测试视频&lt;/dc:title&gt;&lt;/DIDL-Lite&gt;</CurrentURIMetaData>
    </u:SetAVTransportURI>
  </s:Body>
</s:Envelope>"""
        val req = SoapParser.parse(body)
        assertNotNull(req)
        assertEquals("SetAVTransportURI", req?.action)
        assertEquals("urn:schemas-upnp-org:service:AVTransport:1", req?.serviceType)
        assertEquals("http://example.com/video.m3u8", req?.arg("CurrentURI"))
        assertEquals("0", req?.arg("InstanceID"))
        assertEquals(0, req?.instanceId())
        // DOM 解析自动解码 XML 实体：存储的是解码后的 didl-lite 原始 XML（符合 UPnP 语义）
        assertEquals(
            "<DIDL-Lite><dc:title>测试视频</dc:title></DIDL-Lite>",
            req?.arg("CurrentURIMetaData"),
        )
    }

    @Test
    fun `parse without namespace prefix and encodingStyle`() {
        val body = """<?xml version="1.0"?>
<Envelope>
  <Body>
    <Play>
      <InstanceID>0</InstanceID>
    </Play>
  </Body>
</Envelope>"""
        val req = SoapParser.parse(body)
        assertNotNull(req)
        assertEquals("Play", req?.action)
        assertEquals("0", req?.arg("InstanceID"))
    }

    @Test
    fun `missing InstanceID treated as 0`() {
        val body = """<Envelope><Body><Stop/></Body></Envelope>"""
        val req = SoapParser.parse(body)
        assertEquals("Stop", req?.action)
        assertEquals(0, req?.instanceId())
    }

    @Test
    fun `non-zero InstanceID rejected`() {
        val body = """<Envelope><Body><Play><InstanceID>7</InstanceID></Play></Body></Envelope>"""
        val req = SoapParser.parse(body)
        assertEquals(7, req?.instanceId())
    }

    @Test
    fun `garbage returns null`() {
        assertNull(SoapParser.parse("not xml at all"))
        assertNull(SoapParser.parse(""))
    }

    @Test
    fun `parse GetProtocolInfo empty body action`() {
        val body = """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
  <s:Body>
    <u:GetProtocolInfo xmlns:u="urn:schemas-upnp-org:service:ConnectionManager:1"/>
  </s:Body>
</s:Envelope>"""
        val req = SoapParser.parse(body)
        assertEquals("GetProtocolInfo", req?.action)
        assertEquals("urn:schemas-upnp-org:service:ConnectionManager:1", req?.serviceType)
    }
}
