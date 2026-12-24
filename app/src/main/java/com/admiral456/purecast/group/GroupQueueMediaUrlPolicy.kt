package com.admiral456.purecast.group

import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI

internal object GroupQueueMediaUrlPolicy {
    fun isValid(value: String, expectedSourceAddress: String?): Boolean {
        if (value.length !in 1..2_048 || expectedSourceAddress.isNullOrBlank()) return false
        return try {
            val uri = URI(value)
            if (uri.scheme != "http" || uri.userInfo != null || uri.port !in 1..65535 ||
                uri.query != null || uri.fragment != null ||
                !Regex("^/media/[A-Za-z0-9_-]{43}$").matches(uri.path.orEmpty())
            ) return false
            val host = uri.host ?: return false
            if (!Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$").matches(host)) return false
            val address = InetAddress.getByName(host)
            if (address !is Inet4Address || !address.isSiteLocalAddress ||
                address.isLoopbackAddress || address.isLinkLocalAddress ||
                address.isAnyLocalAddress || address.isMulticastAddress ||
                address.hostAddress != expectedSourceAddress
            ) return false
            address.address.any { (it.toInt() and 0xff) != 255 }
        } catch (_: Exception) {
            false
        }
    }
}
