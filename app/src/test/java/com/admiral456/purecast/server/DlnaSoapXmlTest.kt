package com.admiral456.purecast.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xml.sax.SAXException
import org.w3c.dom.Node

class DlnaSoapXmlTest {
    @Test
    fun parsesNamespaceAwareUpnpBrowseSoapBody() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
              <s:Body>
                <u:Browse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">
                  <ObjectID>0</ObjectID>
                  <BrowseFlag>BrowseDirectChildren</BrowseFlag>
                  <Filter>*</Filter>
                  <StartingIndex>0</StartingIndex>
                  <RequestedCount>0</RequestedCount>
                  <SortCriteria></SortCriteria>
                </u:Browse>
              </s:Body>
            </s:Envelope>
        """.trimIndent()

        val document = DlnaSoapXml.parseDocument(xml.toByteArray(Charsets.UTF_8))
        val bodies = document.getElementsByTagNameNS(
            "http://schemas.xmlsoap.org/soap/envelope/",
            "Body"
        )

        assertEquals(1, bodies.length)
        val body = bodies.item(0)
        assertNotNull(body)
        val browse = (0 until body.childNodes.length)
            .map { body.childNodes.item(it) }
            .first { it.nodeType == Node.ELEMENT_NODE }
        assertNotNull(browse)
        assertEquals("Browse", browse.localName)
        assertEquals(
            "urn:schemas-upnp-org:service:ContentDirectory:1",
            browse.namespaceURI
        )
        assertTrue(browse.textContent.contains("BrowseDirectChildren"))
    }

    @Test
    fun rejectsDoctypeBeforeAttemptingParserFeatureConfiguration() {
        val xml = """
            <?xml version="1.0"?>
            <!DOCTYPE s:Envelope [
              <!ENTITY xxe SYSTEM "file:///etc/passwd">
            ]>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
              <s:Body><u:Browse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">&xxe;</u:Browse></s:Body>
            </s:Envelope>
        """.trimIndent()

        try {
            DlnaSoapXml.parseDocument(xml.toByteArray(Charsets.UTF_8))
            throw AssertionError("SOAP parser must reject DOCTYPE declarations.")
        } catch (_: SAXException) {
            // Expected: external and internal entity declarations are forbidden.
        }
    }

    @Test
    fun rejectsEntityDeclarationEvenWithoutDoctype() {
        val xml = """<?xml version="1.0"?><!ENTITY x "value"><root/>"""

        try {
            DlnaSoapXml.parseDocument(xml.toByteArray(Charsets.UTF_8))
            throw AssertionError("SOAP parser must reject ENTITY declarations.")
        } catch (_: SAXException) {
            // Expected.
        }
    }
}
