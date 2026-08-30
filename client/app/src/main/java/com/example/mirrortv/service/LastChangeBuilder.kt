package com.example.mirrortv.service

import com.example.mirrortv.soap.SoapResponse

/**
 * GENA LastChange 事件体构造（PRD §8.5）。
 */
object LastChangeBuilder {

    /** AVTransport LastChange 事件体。 */
    fun avTransport(
        state: TransportState,
        durationMs: Long,
        positionMs: Long,
        uri: String?,
    ): String {
        val stateVal = state.upnpValue()
        val actions = when (state) {
            TransportState.PLAYING -> "Stop,Pause,Seek"
            TransportState.PAUSED_PLAYBACK -> "Stop,Play,Seek"
            TransportState.TRANSITIONING -> "Stop"
            TransportState.STOPPED, TransportState.NO_MEDIA_PRESENT -> "Play,Stop,Seek"
        }
        val duration = AvTransportService.formatTime(durationMs)
        val rel = AvTransportService.formatTime(positionMs.coerceAtLeast(0))
        return """<?xml version="1.0" encoding="utf-8"?>
<e:propertyset xmlns:e="urn:schemas-upnp-org:event-1-0">
  <e:property>
    <LastChange xmlns="urn:schemas-upnp-org:metadata-1-0/AVT/">
      <InstanceID val="0">
        <TransportState val="$stateVal"/>
        <TransportStatus val="OK"/>
        <CurrentTransportActions val="$actions"/>
        <CurrentTrackDuration val="$duration"/>
        <CurrentTrackURI val="${SoapResponse.xmlEscape(uri ?: "")}"/>
        <RelativeTimePosition val="$rel"/>
        <AbsoluteTimePosition val="$rel"/>
      </InstanceID>
    </LastChange>
  </e:property>
</e:propertyset>"""
    }

    /** RenderingControl LastChange 事件体。 */
    fun rendering(volume: Int, mute: Boolean): String {
        val muteVal = if (mute) "1" else "0"
        return """<?xml version="1.0" encoding="utf-8"?>
<e:propertyset xmlns:e="urn:schemas-upnp-org:event-1-0">
  <e:property>
    <LastChange xmlns="urn:schemas-upnp-org:metadata-1-0/RCS/">
      <InstanceID val="0">
        <Volume channel="Master" val="$volume"/>
        <Mute channel="Master" val="$muteVal"/>
      </InstanceID>
    </LastChange>
  </e:property>
</e:propertyset>"""
    }
}
