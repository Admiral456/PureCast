package com.admiral456.purecast.server

import java.io.ByteArrayInputStream
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.xml.sax.InputSource
import org.xml.sax.SAXException

/**
 * XML parser for UPnP SOAP bodies.
 *
 * Android's platform DocumentBuilderFactory does not implement every Xerces
 * feature URI. Unsupported hardening options must not prevent normal SOAP
 * parsing, so each optional setting is applied independently and defensively.
 * DOCTYPE / ENTITY declarations are rejected before parsing, while the
 * EntityResolver prevents any external resource from being fetched.
 */
internal object DlnaSoapXml {
    private val forbiddenDeclaration = Regex(
        "<!\\s*(?:DOCTYPE|ENTITY)\\b",
        RegexOption.IGNORE_CASE
    )

    fun parseDocument(body: ByteArray): Document {
        require(body.isNotEmpty()) { "Empty SOAP body" }

        // SOAP control messages in this implementation are UTF-8. Checking the
        // text before DOM parsing also protects parsers lacking the Xerces
        // disallow-doctype-decl feature.
        val xmlText = body.toString(Charsets.UTF_8)
        if (forbiddenDeclaration.containsMatchIn(xmlText)) {
            throw SAXException("DOCTYPE and ENTITY declarations are not allowed in SOAP requests.")
        }

        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true

        setFeatureIfSupported(factory, XMLConstants.FEATURE_SECURE_PROCESSING, true)
        setFeatureIfSupported(
            factory,
            "http://apache.org/xml/features/disallow-doctype-decl",
            true
        )
        setFeatureIfSupported(
            factory,
            "http://xml.org/sax/features/external-general-entities",
            false
        )
        setFeatureIfSupported(
            factory,
            "http://xml.org/sax/features/external-parameter-entities",
            false
        )
        setFeatureIfSupported(
            factory,
            "http://apache.org/xml/features/nonvalidating/load-external-dtd",
            false
        )
        setAttributeIfSupported(
            factory,
            "http://javax.xml.XMLConstants/property/accessExternalDTD",
            ""
        )
        setAttributeIfSupported(
            factory,
            "http://javax.xml.XMLConstants/property/accessExternalSchema",
            ""
        )
        runCatching { factory.isXIncludeAware = false }
        runCatching { factory.isExpandEntityReferences = false }

        val builder = factory.newDocumentBuilder()
        builder.setEntityResolver { _, _ -> InputSource(StringReader("")) }
        return builder.parse(ByteArrayInputStream(body))
    }

    private fun setFeatureIfSupported(
        factory: DocumentBuilderFactory,
        feature: String,
        value: Boolean
    ) {
        runCatching { factory.setFeature(feature, value) }
    }

    private fun setAttributeIfSupported(
        factory: DocumentBuilderFactory,
        attribute: String,
        value: Any
    ) {
        runCatching { factory.setAttribute(attribute, value) }
    }
}
