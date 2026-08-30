package com.example.mirrortv.http

import com.example.mirrortv.core.AppLog
import com.example.mirrortv.eventing.GenaEventManager
import com.example.mirrortv.service.AvTransportService
import com.example.mirrortv.service.ConnectionManagerService
import com.example.mirrortv.service.RenderingControlService
import com.example.mirrortv.service.UPnPException
import com.example.mirrortv.service.UpnpError
import com.example.mirrortv.soap.SoapParser
import com.example.mirrortv.soap.SoapRequest
import com.example.mirrortv.soap.SoapResponse
import com.example.mirrortv.upnp.DeviceDescription
import com.example.mirrortv.upnp.ScpdDocuments

/**
 * UPnP 控制服务器（PRD §8.2/§8.3/§8.5）：
 * - GET：rootDesc.xml / 三个 SCPD / 状态页；
 * - POST：SOAP 动作分发（AVTransport / ConnectionManager / RenderingControl）；
 * - SUBSCRIBE / UNSUBSCRIBE：GENA 事件订阅。
 */
class ControlHttpServer(
    private val avTransport: AvTransportService,
    private val renderingControl: RenderingControlService,
    private val gena: GenaEventManager,
    private val deviceUuid: String,
    private val deviceNameProvider: () -> String,
    private val preferredPort: Int,
) {

    private val server = MiniHttpServer(::handle)

    @Volatile
    var actualPort: Int = 0
        private set

    @Volatile
    var lastError: String? = null
        private set

    fun start(): Boolean {
        val ok = server.start(preferredPort)
        actualPort = server.actualPort
        lastError = server.lastError
        return ok
    }

    fun stop() {
        server.stop()
    }

    private fun handle(req: HttpRequest): HttpResponse {
        val resp = when (req.method) {
            "GET" -> handleGet(req)
            "POST" -> handleControl(req)
            "SUBSCRIBE" -> handleSubscribe(req)
            "UNSUBSCRIBE" -> handleUnsubscribe(req)
            else -> HttpResponse.of(405)
        }
        // 全链路日志：记录每个 HTTP 请求是否到达（诊断"手机已连但 App 未收到"类问题）
        AppLog.i("HTTP ${req.method} ${req.path} -> ${resp.status}")
        return resp
    }

    // ---- GET：描述与状态页 ----

    private fun handleGet(req: HttpRequest): HttpResponse = when (req.path) {
        "/rootDesc.xml" -> HttpResponse.xml(200, DeviceDescription.build(deviceUuid, deviceNameProvider()))
        "/AVTransportSCPD.xml" -> HttpResponse.xml(200, ScpdDocuments.avTransport())
        "/ConnectionManagerSCPD.xml" -> HttpResponse.xml(200, ScpdDocuments.connectionManager())
        "/RenderingControlSCPD.xml" -> HttpResponse.xml(200, ScpdDocuments.renderingControl())
        "/", "/index.html" -> HttpResponse.text(200, statusPage())
        else -> HttpResponse.of(404)
    }

    private fun statusPage(): String = buildString {
        append("<html><head><meta charset=\"utf-8\"><title>投屏助手</title></head><body>")
        append("<h1>${DeviceDescription.xmlEscape(deviceNameProvider())}</h1>")
        append("<p>状态：${avTransport.transportState.upnpValue()}</p>")
        append("<p>当前：${DeviceDescription.xmlEscape(avTransport.currentTitle)}</p>")
        append("<p>UUID：$deviceUuid</p>")
        append("</body></html>")
    }

    // ---- POST：SOAP 控制 ----

    private fun handleControl(req: HttpRequest): HttpResponse {
        val body = String(req.body, Charsets.UTF_8)
        val soap = SoapParser.parse(body)
        if (soap == null) {
            AppLog.w("SOAP parse failed: ${req.path} body=${body.take(200)}")
            return HttpResponse.text(400, "Bad SOAP request")
        }
        AppLog.i("SOAP action=${soap.action} path=${req.path}")
        return when (req.path) {
            PATH_AVT_CONTROL -> dispatch(DeviceDescription.AVT_TYPE, soap) {
                dispatchAvt(it)
            }
            PATH_CM_CONTROL -> dispatch(DeviceDescription.CM_TYPE, soap) {
                dispatchCm(it)
            }
            PATH_RC_CONTROL -> dispatch(DeviceDescription.RC_TYPE, soap) {
                dispatchRc(it)
            }
            else -> HttpResponse.of(404)
        }
    }

    /** 统一包装：成功 → SOAP 响应；UPnPException → SOAP Fault(500)；其他 → 501。 */
    private inline fun dispatch(ns: String, req: SoapRequest, block: (SoapRequest) -> HttpResponse): HttpResponse {
        return try {
            block(req)
        } catch (e: UPnPException) {
            AppLog.e("SOAP ${req.action} error=${e.errorCode} ${e.message}")
            HttpResponse(500, "text/xml; charset=utf-8",
                SoapResponse.fault(ns, e.errorCode, e.message ?: "UPnPError").toByteArray(Charsets.UTF_8))
        } catch (e: Exception) {
            AppLog.e("SOAP ${req.action} exception=${e.javaClass.simpleName}: ${e.message}")
            HttpResponse(500, "text/xml; charset=utf-8",
                SoapResponse.fault(ns, UpnpError.ACTION_FAILED, "Action Failed").toByteArray(Charsets.UTF_8))
        }
    }

    private fun dispatchAvt(req: SoapRequest): HttpResponse {
        val ns = DeviceDescription.AVT_TYPE
        val action = req.action
        return when (action) {
            "SetAVTransportURI" -> {
                req.requireInstance0()
                avTransport.setCurrentUri(req.arg("CurrentURI"), req.arg("CurrentURIMetaData"))
                ok(ns, action)
            }
            "SetNextAVTransportURI" -> {
                req.requireInstance0()
                avTransport.setNextUri(req.arg("NextURI"), req.arg("NextURIMetaData"))
                ok(ns, action)
            }
            "Play" -> {
                req.requireInstance0()
                avTransport.play()
                ok(ns, action)
            }
            "Pause" -> {
                req.requireInstance0()
                avTransport.pause()
                ok(ns, action)
            }
            "Stop" -> {
                req.requireInstance0()
                avTransport.stop()
                ok(ns, action)
            }
            "Seek" -> {
                req.requireInstance0()
                avTransport.seek(req.arg("Unit"), req.arg("Target"))
                ok(ns, action)
            }
            "Next" -> {
                req.requireInstance0()
                avTransport.next()
                ok(ns, action)
            }
            "Previous" -> {
                req.requireInstance0()
                avTransport.previous()
                ok(ns, action)
            }
            "GetTransportInfo" -> {
                req.requireInstance0()
                okWith(ns, action, avTransport.getTransportInfo())
            }
            "GetPositionInfo" -> {
                req.requireInstance0()
                okWith(ns, action, avTransport.getPositionInfo())
            }
            "GetTransportSettings" -> {
                req.requireInstance0()
                okWith(ns, action, avTransport.getTransportSettings())
            }
            "GetMediaInfo" -> {
                req.requireInstance0()
                okWith(ns, action, avTransport.getMediaInfo())
            }
            else -> throw UPnPException(UpnpError.INVALID_ACTION, "Invalid Action")
        }
    }

    private fun dispatchCm(req: SoapRequest): HttpResponse {
        val ns = DeviceDescription.CM_TYPE
        return when (req.action) {
            "GetProtocolInfo" -> okWith(ns, "GetProtocolInfo", ConnectionManagerService.getProtocolInfo())
            "GetCurrentConnectionIDs" -> okWith(ns, "GetCurrentConnectionIDs", ConnectionManagerService.getCurrentConnectionIds())
            "GetCurrentConnectionInfo" -> okWith(ns, "GetCurrentConnectionInfo", ConnectionManagerService.getCurrentConnectionInfo())
            "PrepareForConnection" ->
                okWith(ns, "PrepareForConnection", ConnectionManagerService.prepareForConnection())
            "ConnectionComplete" -> ok(ns, "ConnectionComplete")
            else -> throw UPnPException(UpnpError.INVALID_ACTION, "Invalid Action")
        }
    }

    private fun dispatchRc(req: SoapRequest): HttpResponse {
        val ns = DeviceDescription.RC_TYPE
        return when (req.action) {
            "GetVolume" -> {
                req.requireInstance0()
                okWith(ns, "GetVolume", mapOf("CurrentVolume" to renderingControl.getVolume().toString()))
            }
            "SetVolume" -> {
                req.requireInstance0()
                val v = req.arg("DesiredVolume").toIntOrNull()
                    ?: throw UPnPException(UpnpError.INVALID_ARGS, "Invalid Args")
                renderingControl.setVolume(v)
                ok(ns, "SetVolume")
            }
            "GetMute" -> {
                req.requireInstance0()
                okWith(ns, "GetMute", mapOf("CurrentMute" to if (renderingControl.getMute()) "1" else "0"))
            }
            "SetMute" -> {
                req.requireInstance0()
                renderingControl.setMute(req.arg("DesiredMute") == "1")
                ok(ns, "SetMute")
            }
            else -> throw UPnPException(UpnpError.INVALID_ACTION, "Invalid Action")
        }
    }

    private fun ok(ns: String, action: String): HttpResponse =
        HttpResponse(200, "text/xml; charset=utf-8",
            SoapResponse.success(action, ns).toByteArray(Charsets.UTF_8))

    private fun okWith(ns: String, action: String, params: Map<String, String>): HttpResponse =
        HttpResponse(200, "text/xml; charset=utf-8",
            SoapResponse.success(action, ns, params).toByteArray(Charsets.UTF_8))

    // ---- GENA 订阅 ----

    private fun handleSubscribe(req: HttpRequest): HttpResponse {
        val sid = req.headers["sid"]
        if (sid != null) {
            // 续约
            val s = gena.renew(req.path, sid, req.headers["timeout"])
                ?: return HttpResponse.of(412)
            return HttpResponse(200, "text/plain", null,
                mapOf("SID" to s.sid, "TIMEOUT" to "Second-${s.timeoutSec}"))
        }
        val nt = req.headers["nt"] ?: return HttpResponse.of(412)
        if (!nt.equals("upnp:event", ignoreCase = true)) return HttpResponse.of(412)
        val callback = req.headers["callback"] ?: return HttpResponse.of(412)
        val url = callback.trim().removePrefix("<").removeSuffix(">")
        if (!url.startsWith("http://")) return HttpResponse.of(412)
        val s = gena.subscribe(req.path, url, req.headers["timeout"])
        return HttpResponse(200, "text/plain", null,
            mapOf("SID" to s.sid, "TIMEOUT" to "Second-${s.timeoutSec}"))
    }

    private fun handleUnsubscribe(req: HttpRequest): HttpResponse {
        val sid = req.headers["sid"] ?: return HttpResponse.of(412)
        return if (gena.unsubscribe(req.path, sid)) {
            HttpResponse.of(200)
        } else {
            HttpResponse.of(412)
        }
    }

    private fun SoapRequest.requireInstance0() {
        if (instanceId() != 0) {
            throw UPnPException(UpnpError.INVALID_INSTANCE_ID, "Invalid InstanceID")
        }
    }

    companion object {
        const val PATH_AVT_CONTROL = "/upnp/control/AVTransport1"
        const val PATH_CM_CONTROL = "/upnp/control/ConnectionManager1"
        const val PATH_RC_CONTROL = "/upnp/control/RenderingControl1"
        const val PATH_AVT_EVENT = "/upnp/event/AVTransport1"
        const val PATH_RC_EVENT = "/upnp/event/RenderingControl1"
    }
}
