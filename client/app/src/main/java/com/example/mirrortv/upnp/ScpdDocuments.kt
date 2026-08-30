package com.example.mirrortv.upnp

/**
 * 三个服务的 SCPD 文档生成（纯逻辑，PRD §8.4）。
 * 精简版：只声明已实现的动作与事件变量；LastChange 必须 sendEvents="yes"。
 */
object ScpdDocuments {

    fun avTransport(): String = buildScpd(
        actions = listOf(
            action("SetAVTransportURI",
                listOf(
                    arg("InstanceID", "ui4", false),
                    arg("CurrentURI", "string", false),
                    arg("CurrentURIMetaData", "string", false),
                ),
                emptyList()),
            action("SetNextAVTransportURI",
                listOf(
                    arg("InstanceID", "ui4", false),
                    arg("NextURI", "string", false),
                    arg("NextURIMetaData", "string", false),
                ),
                emptyList()),
            action("Play",
                listOf(arg("InstanceID", "ui4", false), arg("Speed", "string", false)),
                emptyList()),
            action("Pause", listOf(arg("InstanceID", "ui4", false)), emptyList()),
            action("Stop", listOf(arg("InstanceID", "ui4", false)), emptyList()),
            action("Seek",
                listOf(arg("InstanceID", "ui4", false), arg("Unit", "string", false), arg("Target", "string", false)),
                emptyList()),
            action("Next", listOf(arg("InstanceID", "ui4", false)), emptyList()),
            action("Previous", listOf(arg("InstanceID", "ui4", false)), emptyList()),
            action("GetTransportInfo",
                listOf(arg("InstanceID", "ui4", false)),
                listOf(
                    arg("CurrentTransportState", "string", true),
                    arg("CurrentTransportStatus", "string", true),
                    arg("CurrentSpeed", "string", true),
                )),
            action("GetPositionInfo",
                listOf(arg("InstanceID", "ui4", false)),
                listOf(
                    arg("Track", "ui4", true),
                    arg("TrackDuration", "string", true),
                    arg("TrackMetaData", "string", true),
                    arg("TrackURI", "string", true),
                    arg("RelTime", "string", true),
                    arg("AbsTime", "string", true),
                    arg("RelCount", "i4", true),
                    arg("AbsCount", "i4", true),
                )),
            action("GetTransportSettings",
                listOf(arg("InstanceID", "ui4", false)),
                listOf(arg("PlayMode", "string", true), arg("RecQualityMode", "string", true))),
            action("GetMediaInfo",
                listOf(arg("InstanceID", "ui4", false)),
                listOf(
                    arg("NrTracks", "ui4", true),
                    arg("MediaDuration", "string", true),
                    arg("CurrentURI", "string", true),
                    arg("CurrentURIMetaData", "string", true),
                    arg("NextURI", "string", true),
                    arg("NextURIMetaData", "string", true),
                    arg("PlayMedium", "string", true),
                    arg("RecordMedium", "string", true),
                    arg("WriteStatus", "string", true),
                )),
        ),
        stateVars = listOf(
            stateVar("LastChange", "string", sendEvents = true),
            stateVar("TransportState", "string"),
            stateVar("TransportStatus", "string"),
            stateVar("CurrentTransportActions", "string"),
            stateVar("AVTransportURI", "string"),
            stateVar("AVTransportURIMetaData", "string"),
            stateVar("CurrentTrackDuration", "string"),
            stateVar("RelativeTimePosition", "string"),
            stateVar("AbsoluteTimePosition", "string"),
            stateVar("CurrentTrackURI", "string"),
        ),
    )

    fun connectionManager(): String = buildScpd(
        actions = listOf(
            action("GetProtocolInfo", emptyList(),
                listOf(arg("Source", "string", true), arg("Sink", "string", true))),
            action("GetCurrentConnectionIDs", emptyList(),
                listOf(arg("ConnectionIDs", "string", true))),
            action("GetCurrentConnectionInfo",
                listOf(arg("ConnectionID", "i4", false)),
                listOf(
                    arg("RcsID", "i4", true),
                    arg("AVTransportID", "i4", true),
                    arg("ProtocolInfo", "string", true),
                    arg("PeerConnectionManager", "string", true),
                    arg("PeerConnectionID", "i4", true),
                    arg("Direction", "string", true),
                    arg("Status", "string", true),
                )),
        ),
        stateVars = listOf(stateVar("SourceProtocolInfo", "string"), stateVar("SinkProtocolInfo", "string")),
    )

    fun renderingControl(): String = buildScpd(
        actions = listOf(
            action("GetVolume",
                listOf(arg("InstanceID", "ui4", false), arg("Channel", "string", false)),
                listOf(arg("CurrentVolume", "ui2", true))),
            action("SetVolume",
                listOf(
                    arg("InstanceID", "ui4", false),
                    arg("Channel", "string", false),
                    arg("DesiredVolume", "ui2", false),
                ),
                emptyList()),
            action("GetMute",
                listOf(arg("InstanceID", "ui4", false), arg("Channel", "string", false)),
                listOf(arg("CurrentMute", "boolean", true))),
            action("SetMute",
                listOf(
                    arg("InstanceID", "ui4", false),
                    arg("Channel", "string", false),
                    arg("DesiredMute", "boolean", false),
                ),
                emptyList()),
        ),
        stateVars = listOf(
            stateVar("LastChange", "string", sendEvents = true),
            stateVar("Volume", "ui2"),
            stateVar("Mute", "boolean"),
        ),
    )

    // ---- 通用 SCPD 组装 ----

    private data class ArgSpec(val name: String, val type: String, val out: Boolean)
    private data class ActionSpec(val name: String, val args: List<ArgSpec>)
    private data class VarSpec(val name: String, val type: String, val sendEvents: Boolean)

    private fun arg(name: String, type: String, out: Boolean) = ArgSpec(name, type, out)
    private fun action(name: String, inArgs: List<ArgSpec>, outArgs: List<ArgSpec>) =
        ActionSpec(name, inArgs + outArgs)

    private fun stateVar(name: String, type: String, sendEvents: Boolean = false) =
        VarSpec(name, type, sendEvents)

    private fun buildScpd(actions: List<ActionSpec>, stateVars: List<VarSpec>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="utf-8"?>""").append("\n")
        sb.append("""<scpd xmlns="urn:schemas-upnp-org:service-1-0">""").append("\n")
        sb.append("  <specVersion><major>1</major><minor>0</minor></specVersion>").append("\n")
        sb.append("  <actionList>").append("\n")
        for (a in actions) {
            sb.append("    <action>").append("\n")
            sb.append("      <name>${a.name}</name>").append("\n")
            sb.append("      <argumentList>").append("\n")
            for (argSpec in a.args) {
                sb.append("        <argument>").append("\n")
                sb.append("          <name>${argSpec.name}</name>").append("\n")
                sb.append("          <direction>${if (argSpec.out) "out" else "in"}</direction>").append("\n")
                sb.append("          <relatedStateVariable>${argSpec.name}</relatedStateVariable>").append("\n")
                sb.append("        </argument>").append("\n")
            }
            sb.append("      </argumentList>").append("\n")
            sb.append("    </action>").append("\n")
        }
        sb.append("  </actionList>").append("\n")
        sb.append("  <serviceStateTable>").append("\n")
        for (v in stateVars) {
            val events = if (v.sendEvents) """ sendEvents="yes"""" else ""
            sb.append("    <stateVariable$events>").append("\n")
            sb.append("      <name>${v.name}</name>").append("\n")
            sb.append("      <dataType>${v.type}</dataType>").append("\n")
            sb.append("    </stateVariable>").append("\n")
        }
        sb.append("  </serviceStateTable>").append("\n")
        sb.append("</scpd>")
        return sb.toString()
    }
}
