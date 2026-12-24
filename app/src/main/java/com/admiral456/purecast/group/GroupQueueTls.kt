package com.admiral456.purecast.group

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.net.InetSocketAddress
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Date
import java.util.UUID
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal

internal data class GroupQueueServerTls(
    val socket: SSLServerSocket,
    val fingerprint: String
)

internal object GroupQueueTls {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS_PREFIX = "purecast.group."
    private const val CERTIFICATE_VALIDITY_MS = 365L * 24L * 60L * 60L * 1_000L

    fun newKeyAlias(): String = KEY_ALIAS_PREFIX + UUID.randomUUID().toString()

    fun createServer(
        context: Context,
        keyAlias: String,
        address: InetSocketAddress
    ): GroupQueueServerTls {
        try {
            val now = System.currentTimeMillis()
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existingAliases = keyStore.aliases()
            while (existingAliases.hasMoreElements()) {
                val existingAlias = existingAliases.nextElement()
                if (existingAlias.startsWith(KEY_ALIAS_PREFIX)) {
                    keyStore.deleteEntry(existingAlias)
                }
            }

            val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE_PROVIDER)
            generator.initialize(
                KeyGenParameterSpec.Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
                )
                    .setKeySize(2048)
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(
                        KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,
                        KeyProperties.SIGNATURE_PADDING_RSA_PSS
                    )
                    .setCertificateSubject(X500Principal("CN=PureCast Shared Queue"))
                    .setCertificateSerialNumber(BigInteger.valueOf(now.coerceAtLeast(1L)))
                    .setCertificateNotBefore(Date(now - 60_000L))
                    .setCertificateNotAfter(Date(now + CERTIFICATE_VALIDITY_MS))
                    .setUserAuthenticationRequired(false)
                    .build()
            )
            generator.generateKeyPair()

            keyStore.load(null)
            val certificate = keyStore.getCertificate(keyAlias) as? X509Certificate
                ?: throw IllegalStateException("Android nevytvořil TLS certifikát pro sdílenou frontu.")
            val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).run {
                init(keyStore, null)
                keyManagers
            }
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(keyManagers, null, SecureRandom())
            }
            val socket = sslContext.serverSocketFactory.createServerSocket() as SSLServerSocket
            val allowedProtocols = socket.supportedProtocols.filter {
                it == "TLSv1.3" || it == "TLSv1.2"
            }
            if (allowedProtocols.isEmpty()) {
                socket.close()
                throw IllegalStateException("Zařízení nepodporuje TLS 1.2 nebo novější.")
            }
            socket.enabledProtocols = allowedProtocols.toTypedArray()
            val forwardSecretSuites = socket.supportedCipherSuites.filter {
                it.startsWith("TLS_ECDHE_RSA_WITH_") || it.startsWith("TLS_AES_")
            }
            if (forwardSecretSuites.isEmpty()) {
                socket.close()
                throw IllegalStateException("Zařízení nemá dostupnou bezpečnou TLS šifrovací sadu.")
            }
            socket.enabledCipherSuites = forwardSecretSuites.toTypedArray()
            socket.reuseAddress = true
            socket.bind(address)
            return GroupQueueServerTls(socket, CertificateFingerprint.of(certificate))
        } catch (error: Exception) {
            deleteKey(context, keyAlias)
            throw error
        }
    }

    fun createClientSocketFactory(fingerprint: String): SSLSocketFactory {
        val normalized = CertificateFingerprint.normalize(fingerprint)
        val trustManager = PinnedTrustManager(normalized)
        return SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        }.socketFactory
    }

    fun createHostnameVerifier(fingerprint: String): HostnameVerifier {
        val normalized = CertificateFingerprint.normalize(fingerprint)
        return HostnameVerifier { _, session ->
            val certificate = session.peerCertificates.firstOrNull() as? X509Certificate
            certificate != null && CertificateFingerprint.matches(certificate, normalized)
        }
    }

    fun deleteKey(context: Context, keyAlias: String) {
        runCatching {
            KeyStore.getInstance(KEYSTORE_PROVIDER).apply {
                load(null)
                if (containsAlias(keyAlias)) deleteEntry(keyAlias)
            }
        }
    }

    private class PinnedTrustManager(
        private val expectedFingerprint: String
    ) : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            throw CertificateException("Vzájemné ověřování klientským certifikátem není povoleno.")
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            val certificate = chain?.firstOrNull()
                ?: throw CertificateException("Hostitel neposlal TLS certifikát.")
            try {
                certificate.checkValidity()
            } catch (error: Exception) {
                throw CertificateException("TLS certifikát hostitele není časově platný.", error)
            }
            if (!CertificateFingerprint.matches(certificate, expectedFingerprint)) {
                throw CertificateException(
                    "Otisk TLS certifikátu nesouhlasí. Připojení bylo z bezpečnostních důvodů odmítnuto."
                )
            }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
