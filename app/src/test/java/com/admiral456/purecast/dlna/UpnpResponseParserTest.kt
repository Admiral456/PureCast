package com.admiral456.purecast.dlna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpnpResponseParserTest {
    @Test
    fun parsesPrefixedAvTransportPositionResponse() {
        val xml = """
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"
                xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
              <s:Body>
                <u:GetPositionInfoResponse>
                  <u:TrackDuration>00:02:45</u:TrackDuration>
                  <u:RelTime>00:00:37</u:RelTime>
                </u:GetPositionInfoResponse>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        assertEquals(DlnaPositionInfo(37L, 165L), UpnpResponseParser.positionInfo(xml))
    }

    @Test
    fun parsesUnprefixedAvTransportPositionResponse() {
        val xml = """
            <Envelope><Body><GetPositionInfoResponse>
              <TrackDuration>00:01:00</TrackDuration>
              <RelTime>00:00:10</RelTime>
            </GetPositionInfoResponse></Body></Envelope>
        """.trimIndent()
        assertEquals(DlnaPositionInfo(10L, 60L), UpnpResponseParser.positionInfo(xml))
    }

    @Test
    fun parsesPrefixedTransportStateAndStatus() {
        val xml = """
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"
                xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
              <s:Body><u:GetTransportInfoResponse>
                <u:CurrentTransportState>PLAYING</u:CurrentTransportState>
                <u:CurrentTransportStatus>OK</u:CurrentTransportStatus>
              </u:GetTransportInfoResponse></s:Body>
            </s:Envelope>
        """.trimIndent()
        assertEquals(DlnaTransportInfo("PLAYING", "OK"), UpnpResponseParser.transportInfo(xml))
    }

    @Test
    fun defaultsMissingTransportFieldsToUnknown() {
        assertEquals(
            DlnaTransportInfo("UNKNOWN", "UNKNOWN"),
            UpnpResponseParser.transportInfo("<Envelope><Body/></Envelope>")
        )
    }

    @Test
    fun parsesSinkProtocolsAndEmptySink() {
        val xml = """
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"
                xmlns:u="urn:schemas-upnp-org:service:ConnectionManager:1">
              <s:Body><u:GetProtocolInfoResponse>
                <u:Sink>http-get:*:image/jpeg:*, http-get:*:video/mp4:*</u:Sink>
              </u:GetProtocolInfoResponse></s:Body>
            </s:Envelope>
        """.trimIndent()
        assertEquals(
            listOf("http-get:*:image/jpeg:*", "http-get:*:video/mp4:*"),
            UpnpResponseParser.sinkProtocolInfo(xml)
        )
        assertNull(UpnpResponseParser.sinkProtocolInfo("<Envelope><Body/></Envelope>"))
    }
}
