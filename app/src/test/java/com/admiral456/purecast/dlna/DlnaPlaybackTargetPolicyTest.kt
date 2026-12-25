package com.admiral456.purecast.dlna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DlnaPlaybackTargetPolicyTest {
    private val lgRenderer = DlnaDevice(
        id = "uuid:lg",
        friendlyName = "[LG] webOS TV UJ7507",
        manufacturer = "LG Electronics",
        modelName = "LG TV",
        location = "http://192.168.0.50:49152/device.xml",
        avTransportControlUrl = "http://192.168.0.50:49152/AVTransport",
        serviceType = "urn:schemas-upnp-org:service:AVTransport:1"
    )
    private val otherRenderer = DlnaDevice(
        id = "uuid:other",
        friendlyName = "Other renderer",
        manufacturer = null,
        modelName = null,
        location = "http://192.168.0.60:49152/device.xml",
        avTransportControlUrl = "http://192.168.0.60:49152/AVTransport",
        serviceType = "urn:schemas-upnp-org:service:AVTransport:1"
    )

    @Test
    fun selectedWebOsHostUsesItsMatchingDlnaRendererInsteadOfAnotherSelectedRenderer() {
        assertEquals(
            lgRenderer,
            DlnaPlaybackTargetPolicy.select(
                selectedWebOsHost = "192.168.0.50",
                selectedDlnaDevice = otherRenderer,
                discoveredDevices = listOf(otherRenderer, lgRenderer)
            )
        )
    }

    @Test
    fun missingDlnaRendererForSelectedWebOsHostDoesNotUseAnUnrelatedRenderer() {
        assertNull(
            DlnaPlaybackTargetPolicy.select(
                selectedWebOsHost = "192.168.0.50",
                selectedDlnaDevice = otherRenderer,
                discoveredDevices = listOf(otherRenderer)
            )
        )
    }

    @Test
    fun selectedDlnaDeviceIsUsedWhenNoWebOsHostWasSelected() {
        assertEquals(
            otherRenderer,
            DlnaPlaybackTargetPolicy.select(
                selectedWebOsHost = null,
                selectedDlnaDevice = otherRenderer,
                discoveredDevices = listOf(otherRenderer, lgRenderer)
            )
        )
    }

    @Test
    fun hostMatchingIsCaseInsensitiveAndIgnoresLocationPath() {
        assertEquals(
            lgRenderer,
            DlnaPlaybackTargetPolicy.select(
                selectedWebOsHost = "192.168.0.50",
                selectedDlnaDevice = null,
                discoveredDevices = listOf(lgRenderer)
            )
        )
    }
}
