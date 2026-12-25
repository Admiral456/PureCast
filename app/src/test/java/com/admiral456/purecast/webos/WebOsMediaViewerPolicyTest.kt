package com.admiral456.purecast.webos

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebOsMediaViewerPolicyTest {
    @Test
    fun acceptsPureCastImageFromPrivateLan() {
        assertTrue(
            WebOsMediaViewerPolicy.isAllowedMediaUrl(
                "http://192.168.0.225:38823/media/abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG",
                "image/jpeg"
            )
        )
    }

    @Test
    fun acceptsPureCastVideoFromPrivateLan() {
        assertTrue(
            WebOsMediaViewerPolicy.isAllowedMediaUrl(
                "http://10.0.0.2:38000/media/abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG",
                "video/mp4"
            )
        )
    }

    @Test
    fun rejectsExternalAndLoopbackHosts() {
        assertFalse(
            WebOsMediaViewerPolicy.isAllowedMediaUrl(
                "https://example.com/video.mp4",
                "video/mp4"
            )
        )
        assertFalse(
            WebOsMediaViewerPolicy.isAllowedMediaUrl(
                "http://127.0.0.1:38000/media/token",
                "image/jpeg"
            )
        )
    }

    @Test
    fun rejectsNonMediaMimeTypesAndUrlCredentials() {
        assertFalse(
            WebOsMediaViewerPolicy.isAllowedMediaUrl(
                "http://192.168.0.2:38000/media/token",
                "text/html"
            )
        )
        assertFalse(
            WebOsMediaViewerPolicy.isAllowedMediaUrl(
                "http://user:pass@192.168.0.2:38000/media/token",
                "image/png"
            )
        )
    }

    @Test
    fun rejectsQueryAndFragmentUrls() {
        assertFalse(
            WebOsMediaViewerPolicy.isAllowedMediaUrl(
                "http://192.168.0.2:38000/media/abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG?redirect=example.com",
                "video/mp4"
            )
        )
        assertFalse(
            WebOsMediaViewerPolicy.isAllowedMediaUrl(
                "http://192.168.0.2:38000/media/abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG#preview",
                "image/jpeg"
            )
        )
    }

    @Test
    fun rejectsNonIpHostsAndNonPureCastPaths() {
        assertFalse(
            WebOsMediaViewerPolicy.isAllowedMediaUrl(
                "http://localhost:38000/media/abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG",
                "image/jpeg"
            )
        )
        assertFalse(
            WebOsMediaViewerPolicy.isAllowedMediaUrl(
                "http://192.168.0.2:38000/tv/abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG",
                "video/mp4"
            )
        )
    }
}
