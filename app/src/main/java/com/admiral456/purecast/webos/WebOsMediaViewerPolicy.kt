package com.admiral456.purecast.webos

import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI

/**
 * Limits the native LG Media Viewer to original media hosted by PureCast
 * on the sender's private LAN. The viewer must never be given arbitrary URLs.
 */
internal object WebOsMediaViewerPolicy {
    fun isAllowedMediaUrl(value: String, mimeType: String): Boolean {
        val normalizedMime = mimeType.substringBefore(';').trim().lowercase()
        if (!normalizedMime.startsWith("image/") && !normalizedMime.startsWith("video/")) {
            return false
        }

        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        if (!uri.scheme.equals("http", ignoreCase = true) ||
            uri.userInfo != null ||
            uri.host.isNullOrBlank() ||
            !uri.host.matches(Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")) ||
            uri.port !in -1..65535 ||
            uri.rawQuery != null ||
            uri.rawFragment != null ||
            !uri.rawPath.matches(Regex("^/media/[A-Za-z0-9_-]{43}$"))
        ) return false

        val address = runCatching { InetAddress.getByName(uri.host) }.getOrNull()
            ?: return false
        return address is Inet4Address &&
            address.isSiteLocalAddress &&
            !address.isLoopbackAddress &&
            !address.isLinkLocalAddress
    }
}
