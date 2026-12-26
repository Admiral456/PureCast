package com.admiral456.purecast.server

import java.net.InetAddress
import java.net.URI

/**
 * Small, pure helpers for UPnP GENA subscriptions.
 *
 * The MediaServer is intentionally limited to callbacks on the local network:
 * an event subscription must never make the phone send requests to public hosts.
 */
internal object DlnaEventing {
    private const val DEFAULT_TIMEOUT_SECONDS = 1_800
    private const val MAX_TIMEOUT_SECONDS = 1_800
    private val callbackPattern = Regex("<([^>]+)>")

    fun parseCallback(header: String): URI? {
        val rawUrl = callbackPattern.find(header)?.groupValues?.getOrNull(1) ?: return null
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        if (!uri.scheme.equals("http", ignoreCase = true) ||
            uri.host.isNullOrBlank() ||
            uri.rawUserInfo != null ||
            uri.rawFragment != null
        ) {
            return null
        }

        val address = runCatching { InetAddress.getByName(uri.host) }.getOrNull() ?: return null
        if (!address.isSiteLocalAddress && !address.isLinkLocalAddress && !address.isLoopbackAddress) {
            return null
        }
        return uri
    }

    fun timeoutSeconds(header: String?): Int {
        val value = header
            ?.let { Regex("(?i)Second-(\\d+|infinite)").find(it)?.groupValues?.getOrNull(1) }
            ?: return DEFAULT_TIMEOUT_SECONDS
        if (value.equals("infinite", ignoreCase = true)) return DEFAULT_TIMEOUT_SECONDS
        return value.toIntOrNull()
            ?.coerceIn(1, MAX_TIMEOUT_SECONDS)
            ?: DEFAULT_TIMEOUT_SECONDS
    }

    fun initialEventBody(
        serviceType: String,
        sourceProtocolInfo: String = ""
    ): String {
        val properties = when (serviceType) {
            DlnaSsdpProtocol.CONTENT_DIRECTORY ->
                "<e:property><SystemUpdateID>1</SystemUpdateID></e:property>"
            DlnaSsdpProtocol.CONNECTION_MANAGER ->
                "<e:property><SourceProtocolInfo>${DlnaMediaCatalog.xmlEscape(sourceProtocolInfo)}</SourceProtocolInfo></e:property>" +
                    "<e:property><SinkProtocolInfo></SinkProtocolInfo></e:property>" +
                    "<e:property><CurrentConnectionIDs>0</CurrentConnectionIDs></e:property>"
            else -> ""
        }
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
            "<e:propertyset xmlns:e=\"urn:schemas-upnp-org:event-1-0\">" +
            properties +
            "</e:propertyset>"
    }
}
