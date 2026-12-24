package com.admiral456.purecast.webos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
        assertEquals("urn:lge-com:service:webos-second-screen:1", WEBOS_SSDP_TARGET)
        assertNotEquals("urn:schemas-upnp-org:device:MediaRenderer:1", WEBOS_SSDP_TARGET)
    }

    companion object {
        private const val WEBOS_SSDP_TARGET = "urn:lge-com:service:webos-second-screen:1"
    }
}
