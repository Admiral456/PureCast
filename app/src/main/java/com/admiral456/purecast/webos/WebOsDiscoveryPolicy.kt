package com.admiral456.purecast.webos

import java.net.URI

/**
 * Pure parsing rules for SSDP responses from LG webOS second-screen services.
 * Kept separate from socket handling so discovery responses can be regression-tested.
 */
internal object WebOsDiscoveryPolicy {
    const val SSDP_TARGET = "urn:lge-com:service:webos-second-screen:1"

    fun isTargetResponse(response: String): Boolean =
        response.lineSequence().firstOrNull()?.startsWith("HTTP/", ignoreCase = true) == true &&
            response.contains(SSDP_TARGET, ignoreCase = true)

    fun locationHost(response: String): String? {
        val location = response.lineSequence()
            .firstOrNull { it.substringBefore(':').trim().equals("LOCATION", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val uri = runCatching { URI(location) }.getOrNull() ?: return null
        if (!uri.scheme.equals("http", ignoreCase = true)) return null
        if (uri.userInfo != null || uri.host.isNullOrBlank()) return null
        return uri.host
    }
}
