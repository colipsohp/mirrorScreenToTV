package com.example.mirrortv.soap

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** 一次 SOAP 控制请求的解析结果。 */
data class SoapRequest(
    val action: String,
    val serviceType: String,
    val args: Map<String, String>,
) {
    fun arg(name: String): String = args[name] ?: ""

    /** InstanceID 宽松处理（PRD §8.6-8）：缺失按 0；非 0 且无此实例抛 718。 */
    fun instanceId(): Int {
        val raw = args["InstanceID"] ?: return 0
        return raw.trim().toIntOrNull() ?: throw com.example.mirrortv.service.UPnPException(718, "Invalid InstanceID")
    }
}

/**
 * SOAP 1.1 Envelope 解析（PRD §8.3.5）：
 * - 忽略命名空间（前缀可能不是 s/u）；
 * - 支持缺失 encodingStyle；
 * - 用 DOM 解析（Android 与 JVM 均可用，便于单元测试）。
 */
object SoapParser {

    fun parse(body: String): SoapRequest? {
        return try {
            val dbf = DocumentBuilderFactory.newInstance()
            dbf.isNamespaceAware = true
            safeSet(dbf, "http://apache.org/xml/features/disallow-doctype-decl", true)
            safeSet(dbf, "http://xml.org/sax/features/external-general-entities", false)
            safeSet(dbf, "http://xml.org/sax/features/external-parameter-entities", false)
            dbf.setExpandEntityReferences(false)
            val doc = dbf.newDocumentBuilder().parse(ByteArrayInputStream(body.toByteArray(Charsets.UTF_8)))
            val root = doc.documentElement ?: return null
            // 标准：Envelope > Body > Action；宽容回退：无 Body 时把根元素当动作（PRD §8.6 容错）
            val bodyEl = firstChildByLocalName(root, "Body")
            var actionEl: Element? = null
            if (bodyEl != null) {
                actionEl = firstElementChild(bodyEl)
            } else if (localName(root) != "Envelope") {
                actionEl = root
            }
            if (actionEl == null) return null
            val action = localName(actionEl) ?: return null
            val serviceType = actionEl.namespaceURI ?: ""
            val args = LinkedHashMap<String, String>()
            for (i in 0 until actionEl.childNodes.length) {
                val node = actionEl.childNodes.item(i)
                if (node is Element) {
                    val name = localName(node)
                    if (name != null) {
                        args[name] = node.textContent?.trim() ?: ""
                    }
                }
            }
            SoapRequest(action, serviceType, args)
        } catch (e: Exception) {
            null
        }
    }

    private fun safeSet(dbf: DocumentBuilderFactory, feature: String, value: Boolean) {
        try {
            dbf.setFeature(feature, value)
        } catch (e: Exception) {
            // 某些实现不支持的特性忽略
        }
    }

    private fun localName(el: Element): String? = el.localName ?: el.tagName

    private fun firstChildByLocalName(parent: Element, name: String): Element? {
        for (i in 0 until parent.childNodes.length) {
            val n = parent.childNodes.item(i)
            if (n is Element && localName(n) == name) return n
        }
        return null
    }

    private fun firstElementChild(parent: Element): Element? {
        for (i in 0 until parent.childNodes.length) {
            val n = parent.childNodes.item(i)
            if (n is Element) return n
        }
        return null
    }

    /** 供测试使用：检查一个元素节点树中是否含指定 localName。 */
    fun containsLocalName(node: Node, name: String): Boolean {
        if (node is Element && localName(node) == name) return true
        for (i in 0 until node.childNodes.length) {
            if (containsLocalName(node.childNodes.item(i), name)) return true
        }
        return false
    }
}
