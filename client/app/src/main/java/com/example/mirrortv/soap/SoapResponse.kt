package com.example.mirrortv.soap

/**
 * SOAP 响应构造（纯逻辑，PRD §8.3）。
 */
object SoapResponse {

    /** 成功响应（可带输出参数）。 */
    fun success(action: String, serviceNamespace: String, outParams: Map<String, String> = emptyMap()): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="utf-8"?>""").append('\n')
        sb.append("""<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">""").append('\n')
        sb.append("  <s:Body>").append('\n')
        sb.append("    <u:${action}Response xmlns:u=\"${xmlEscape(serviceNamespace)}\">").append('\n')
        for ((k, v) in outParams) {
            sb.append("      <$k>${xmlEscape(v)}</$k>").append('\n')
        }
        sb.append("    </u:${action}Response>").append('\n')
        sb.append("  </s:Body>").append('\n')
        sb.append("</s:Envelope>")
        return sb.toString()
    }

    /** UPnP 错误响应（SOAP Fault，HTTP 500）。 */
    fun fault(serviceNamespace: String, errorCode: Int, errorDescription: String): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="utf-8"?>""").append('\n')
        sb.append("""<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">""").append('\n')
        sb.append("  <s:Body>").append('\n')
        sb.append("    <s:Fault>").append('\n')
        sb.append("      <faultcode>s:Client</faultcode>").append('\n')
        sb.append("      <faultstring>UPnPError</faultstring>").append('\n')
        sb.append("      <detail>").append('\n')
        sb.append("        <UPnPError xmlns=\"urn:schemas-upnp-org:control-1-0\">").append('\n')
        sb.append("          <errorCode>$errorCode</errorCode>").append('\n')
        sb.append("          <errorDescription>${xmlEscape(errorDescription)}</errorDescription>").append('\n')
        sb.append("        </UPnPError>").append('\n')
        sb.append("      </detail>").append('\n')
        sb.append("    </s:Fault>").append('\n')
        sb.append("  </s:Body>").append('\n')
        sb.append("</s:Envelope>")
        return sb.toString()
    }

    fun xmlEscape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
