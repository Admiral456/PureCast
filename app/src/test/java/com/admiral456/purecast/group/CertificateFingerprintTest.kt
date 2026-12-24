package com.admiral456.purecast.group

import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CertificateFingerprintTest {
    @Test
    fun normalizesColonSeparatedLowercaseFingerprint() {
        val bytes = ByteArray(32) { it.toByte() }
        val fingerprint = MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

        assertEquals(
            fingerprint.uppercase().chunked(2).joinToString(":"),
            CertificateFingerprint.normalize(fingerprint.chunked(2).joinToString(":"))
                .chunked(2).joinToString(":")
        )
    }

    @Test
    fun rejectsShortOrMalformedFingerprint() {
        assertThrows(IllegalArgumentException::class.java) {
            CertificateFingerprint.normalize("0123456789")
        }
        assertThrows(IllegalArgumentException::class.java) {
            CertificateFingerprint.normalize("Z".repeat(64))
        }
    }

    @Test
    fun pinMatchesOnlyExactCertificateBytes() {
        val certificateBytes = "PureCast certificate".toByteArray()
        val fingerprint = MessageDigest.getInstance("SHA-256")
            .digest(certificateBytes)
            .joinToString("") { "%02X".format(it.toInt() and 0xff) }

        assertTrue(CertificateFingerprint.matchesEncoded(certificateBytes, fingerprint))
        assertFalse(CertificateFingerprint.matchesEncoded("different certificate".toByteArray(), fingerprint))
    }
}
