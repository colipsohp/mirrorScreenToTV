package com.example.mirrortv.service

/**
 * didl-lite 元数据解析：从 CurrentURIMetaData 提取标题/作者（PRD §10.1）。
 * 兼容转义形式（&lt;dc:title&gt;...）与原始 XML 形式。
 */
object DidlMetadataParser {

    private val titleRe = Regex("<dc:title>(.*?)</dc:title>", RegexOption.DOT_MATCHES_ALL)
    private val artistRe = Regex("<upnp:artist>(.*?)</upnp:artist>", RegexOption.DOT_MATCHES_ALL)

    fun title(metaData: String): String = extract(titleRe, metaData)

    fun artist(metaData: String): String = extract(artistRe, metaData)

    private fun extract(re: Regex, metaData: String): String {
        if (metaData.isBlank()) return ""
        val decoded = unescape(metaData)
        return re.find(decoded)?.groupValues?.get(1)?.trim() ?: ""
    }

    private fun unescape(s: String): String = s
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
}
