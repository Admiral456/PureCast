package com.admiral456.purecast.dlna

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Namespace-tolerant parser for UPnP SOAP response bodies.
 * Renderers differ in whether they prefix response elements, even when the
 * payload represents the same AVTransport/ConnectionManager fields.
 */
object UpnpResponseParser {
    fun positionInfo(xml: String): DlnaPositionInfo {
        val document = parse(xml)
        return DlnaPositionInfo(
            positionSeconds = UpnpTime.parseSeconds(document.firstText("RelTime")),
            durationSeconds = UpnpTime.parseSeconds(document.firstText("TrackDuration"))
        )
    }

    fun transportInfo(xml: String): DlnaTransportInfo {
        val document = parse(xml)
        return DlnaTransportInfo(
            state = document.firstText("CurrentTransportState")
                ?.trim().orEmpty().ifBlank { "UNKNOWN" },
            status = document.firstText("CurrentTransportStatus")
                ?.trim().orEmpty().ifBlank { "UNKNOWN" }
        )
    }

    fun sinkProtocolInfo(xml: String): List<String>? {
        val sink = parse(xml).firstText("Sink").orEmpty()
        return sink.split(',')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .ifEmpty { null }
    }

    private fun parse(xml: String): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            isXIncludeAware = false
            isExpandEntityReferences = false
        }
        return factory.newDocumentBuilder()
            .parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
    }

    private fun Document.firstText(localName: String): String? {
        val namespaced = getElementsByTagNameNS("*", localName)
        val nodes = if (namespaced.length > 0) namespaced else getElementsByTagName(localName)
        return nodes.firstText()
    }

    @Suppress("unused")
    private fun Element.firstText(localName: String): String? {
        val namespaced = getElementsByTagNameNS("*", localName)
        val nodes = if (namespaced.length > 0) namespaced else getElementsByTagName(localName)
        return nodes.firstText()
    }

    private fun NodeList.firstText(): String? =
        if (length > 0) item(0)?.textContent?.trim() else null
}
