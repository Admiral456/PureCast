package com.admiral456.purecast.webos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class WebOsControllerPolicyTest {
    @Test
    fun discoveredLocationUsesItsHost() {
        val location = "http://192.168.1.40:3000/"
        assertEquals("192.168.1.40", URI(location).host)
    }

    @Test
    fun webOsServiceSearchTargetIsStable() {
        assertEquals("urn:lge-com:service:webos-second-screen:1", WebOsDiscoveryPolicy.SSDP_TARGET)
        assertNotEquals("urn:schemas-upnp-org:device:MediaRenderer:1", WebOsDiscoveryPolicy.SSDP_TARGET)
    }

    @Test
    fun acceptsValidWebOsSsdpResponseAndExtractsLocation() {
        val response = """HTTP/1.1 200 OK
ST: urn:lge-com:service:webos-second-screen:1
LOCATION: http://192.168.1.40:3000/
USN: uuid:test::urn:lge-com:service:webos-second-screen:1

"""
        assertTrue(WebOsDiscoveryPolicy.isTargetResponse(response))
        assertEquals("192.168.1.40", WebOsDiscoveryPolicy.locationHost(response))
    }

    @Test
    fun ignoresUnrelatedSsdpResponse() {
        val response = """HTTP/1.1 200 OK
ST: urn:schemas-upnp-org:device:MediaRenderer:1
LOCATION: http://192.168.1.40:1400/root.xml

"""
        assertFalse(WebOsDiscoveryPolicy.isTargetResponse(response))
    }

    @Test
    fun rejectsNonHttpOrMalformedLocation() {
        val response = """HTTP/1.1 200 OK
ST: urn:lge-com:service:webos-second-screen:1
LOCATION: file:///etc/passwd

"""
        assertNull(WebOsDiscoveryPolicy.locationHost(response))
    }

    companion object {
        private const val WEBOS_SSDP_TARGET = "urn:lge-com:service:webos-second-screen:1"
    }
}
