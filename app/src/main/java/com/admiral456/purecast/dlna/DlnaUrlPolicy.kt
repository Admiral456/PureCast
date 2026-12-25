package com.admiral456.purecast.dlna

import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI

/**
 * Restricts untrusted UPnP URLs to the IPv4 address that actually sent the SSDP response.
 * DLNA renderers on a local Wi-Fi/hotspot network are expected to advertise an IPv4 LOCATION.
 */
internal object DlnaUrlPolicy {
    fun isLocationFromSource(location: String, source: InetAddress): Boolean {
        if (source !is Inet4Address || !isLocalAddress(source)) return false
        val uri = parseHttpUri(location) ?: return false
        val host = uri.host ?: return false
        // Require the literal IPv4 address from the UDP packet; DNS names could be rebound
        // between discovery and the later SOAP request.
        return host == source.hostAddress
    }

    /**
     * Rewrites the advertised LOCATION to the literal address that sent the SSDP packet.
     * Some renderers announce a hostname or a stale interface address. The UDP source
     * address is the trusted endpoint, so the HTTP description request stays on that device.
     */
    fun locationForSource(location: String, source: InetAddress): String? {
        if (source !is Inet4Address || !isLocalAddress(source)) return null
        val uri = parseHttpUri(location) ?: return null
        return runCatching {
            URI(uri.scheme, null, source.hostAddress, uri.port, uri.path, uri.query, null).toASCIIString()
        }.getOrNull()
    }
    fun isSameDeviceUrl(deviceLocation: String, candidate: String): Boolean {
        val device = parseHttpUri(deviceLocation) ?: return false
        val target = parseHttpUri(candidate) ?: return false
        val deviceHost = device.host ?: return false
        if (!deviceHost.matches(Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$"))) return false
        val address = try {
            InetAddress.getByName(deviceHost)
        } catch (_: Exception) {
            return false
        }
        return address is Inet4Address && isLocalAddress(address) &&
            device.scheme.equals(target.scheme, ignoreCase = true) &&
            device.host.equals(target.host, ignoreCase = true)
    }

    private fun parseHttpUri(value: String): URI? = try {
        val uri = URI(value)
        if (uri.scheme !in setOf("http", "https") || uri.host.isNullOrBlank() ||
            uri.userInfo != null || uri.port == 0 || uri.port !in -1..65535 ||
            uri.rawAuthority?.contains("@") == true
        ) null else uri
    } catch (_: Exception) {
        null
    }

    private fun isLocalAddress(address: InetAddress): Boolean =
        address.isSiteLocalAddress || address.isLinkLocalAddress
}
