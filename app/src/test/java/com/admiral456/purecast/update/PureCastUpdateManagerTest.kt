package com.admiral456.purecast.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PureCastUpdateManagerTest {
    private val validDigest = "0123456789abcdef".repeat(4)

    @Test
    fun updaterRedirectsAreLimitedToGithubAssetHosts() {
        assertTrue(PureCastUpdateManager.isAllowedRedirectHost("release-assets.githubusercontent.com"))
        assertTrue(PureCastUpdateManager.isAllowedRedirectHost("objects.githubusercontent.com"))
        assertFalse(PureCastUpdateManager.isAllowedRedirectHost("attacker.example"))
        assertFalse(PureCastUpdateManager.isAllowedRedirectHost("github.com"))
    }

    @Test
    fun acceptsOnlyAReleaseWithHigherVersionCode() {
        assertTrue(PureCastUpdateManager.isUpdateAvailable(38, 37))
        assertFalse(PureCastUpdateManager.isUpdateAvailable(37, 37))
        assertFalse(PureCastUpdateManager.isUpdateAvailable(36, 37))
    }

    @Test
    fun parsesSha256FileWithStandardSha256sumSuffix() {
        assertEquals(
            validDigest,
            PureCastUpdateManager.parseSha256Checksum("$validDigest  PureCast.apk")
        )
    }

    @Test
    fun checksumParserNormalizesUppercase() {
        assertEquals(
            validDigest,
            PureCastUpdateManager.parseSha256Checksum(validDigest.uppercase())
        )
    }

    @Test
    fun rejectsMalformedChecksum() {
        assertEquals(null, PureCastUpdateManager.parseSha256Checksum("not-a-checksum"))
        assertEquals(null, PureCastUpdateManager.parseSha256Checksum("A".repeat(63)))
        assertEquals(null, PureCastUpdateManager.parseSha256Checksum("G".repeat(64)))
    }
}
