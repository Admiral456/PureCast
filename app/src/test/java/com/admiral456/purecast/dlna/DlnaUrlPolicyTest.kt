package com.admiral456.purecast.dlna

import java.net.InetAddress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DlnaUrlPolicyTest {
    private val renderer = InetAddress.getByName("192.168.1.40")

    @Test
    fun acceptsLocationOnlyWhenItMatchesSsdpSourceAddress() {
        assertTrue(DlnaUrlPolicy.isLocationFromSource("http://192.168.1.40:8200/device.xml", renderer))
        assertFalse(DlnaUrlPolicy.isLocationFromSource("http://192.168.1.41:8200/device.xml", renderer))
        assertFalse(DlnaUrlPolicy.isLocationFromSource("https://example.com/device.xml", renderer))
    }

    @Test
    fun rejectsNonLocalSsdpSourceAndUrlsWithUserInfo() {
        assertFalse(
            DlnaUrlPolicy.isLocationFromSource(
                "http://192.168.1.40:8200/device.xml",
                InetAddress.getByName("8.8.8.8")
            )
        )
        assertFalse(
            DlnaUrlPolicy.isLocationFromSource(
                "http://user@192.168.1.40:8200/device.xml",
                renderer
            )
        )
    }

    @Test
    fun pinsAdvertisedLocationToTheActualSsdpSourceAddress() {
        assertEquals(
            "http://192.168.1.40:8200/device.xml?root=1",
            DlnaUrlPolicy.locationForSource("http://lg-tv.local:8200/device.xml?root=1", renderer)
        )
    }

    @Test
    fun refusesToBuildLocationFromNonLocalSourceOrUnsafeUri() {
        assertNull(
            DlnaUrlPolicy.locationForSource(
                "http://lg-tv.local:8200/device.xml",
                InetAddress.getByName("8.8.8.8")
            )
        )
        assertNull(DlnaUrlPolicy.locationForSource("http://user@lg-tv.local/device.xml", renderer))
        assertNull(DlnaUrlPolicy.locationForSource("http://lg-tv.local:0/device.xml", renderer))
    }
    @Test
    fun controlUrlMustStayOnTheDiscoveredRendererHost() {
        val location = "http://192.168.1.40:8200/device.xml"
        assertTrue(DlnaUrlPolicy.isSameDeviceUrl(location, "http://192.168.1.40:1400/control"))
        assertFalse(DlnaUrlPolicy.isSameDeviceUrl(location, "http://192.168.1.41:1400/control"))
        assertFalse(DlnaUrlPolicy.isSameDeviceUrl(location, "http://attacker.example/control"))
        assertFalse(DlnaUrlPolicy.isSameDeviceUrl("http://attacker.example/device.xml", "http://attacker.example/control"))
        assertFalse(DlnaUrlPolicy.isSameDeviceUrl(location, "https://192.168.1.40/control"))
        assertFalse(DlnaUrlPolicy.isSameDeviceUrl(location, "http://user@192.168.1.40/control"))
    }
}
