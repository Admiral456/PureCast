package com.admiral456.purecast.group

import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Locale

internal object CertificateFingerprint {
    private val HEX_PATTERN = Regex("^[0-9A-F]{64}$")

    fun normalize(value: String): String {
        val normalized = value.trim()
            .replace(":", "")
            .replace(" ", "")
            .uppercase(Locale.US)
        require(HEX_PATTERN.matches(normalized)) {
            "Otisk certifikátu musí obsahovat přesně 64 hexadecimálních znaků SHA-256."
        }
        return normalized
    }

    fun of(certificate: X509Certificate): String =
        MessageDigest.getInstance("SHA-256")
            .digest(certificate.encoded)
            .toHex()

    fun matches(certificate: X509Certificate, expectedFingerprint: String): Boolean =
        runCatching {
            matchesEncoded(certificate.encoded, expectedFingerprint)
        }.getOrDefault(false)

    internal fun matchesEncoded(certificateBytes: ByteArray, expectedFingerprint: String): Boolean {
        val expected = normalize(expectedFingerprint).hexToBytes()
        val actual = MessageDigest.getInstance("SHA-256").digest(certificateBytes)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02X".format(it.toInt() and 0xff) }

    private fun String.hexToBytes(): ByteArray =
        chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
