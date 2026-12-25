package com.admiral456.purecast.dlna

import java.net.URI

/**
 * Resolves the selected LG webOS television to its actual UPnP MediaRenderer.
 *
 * A webOS second-screen endpoint is not itself a media renderer. When the user
 * selected an LG TV, never send playback to some other renderer just because it
 * happened to be the first item in the DLNA list.
 */
object DlnaPlaybackTargetPolicy {
    fun select(
        selectedWebOsHost: String?,
        selectedDlnaDevice: DlnaDevice?,
        discoveredDevices: List<DlnaDevice>
    ): DlnaDevice? {
        val selectedHost = selectedWebOsHost
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return selectedDlnaDevice

        return discoveredDevices.firstOrNull { device ->
            hostFromLocation(device.location)?.equals(selectedHost, ignoreCase = true) == true
        }
    }

    internal fun hostFromLocation(location: String): String? =
        runCatching { URI(location) }
            .getOrNull()
            ?.takeIf { it.scheme.equals("http", true) || it.scheme.equals("https", true) }
            ?.takeIf { it.userInfo == null }
            ?.host
}
