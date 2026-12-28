/*
 * Copyright 2010-2026 Eric Kok et al.
 *
 * Transdroid is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Transdroid is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Transdroid. If not, see <https://www.gnu.org/licenses/>.
 */
package org.transdroid.protocol

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A server certificate's identity, for the "trust this server?" flow. */
data class CertificateFingerprint(
    /** Lowercase hex SHA-256 of the DER-encoded certificate, no separators. */
    val sha256: String,
    val subject: String,
) {
    /** Human-readable form like AB:12:… for display in a trust dialog. */
    val displayFingerprint: String
        get() = sha256.uppercase().chunked(2).joinToString(":")
}

object Tls {

    /**
     * Wraps [base] so TLS accepts ONLY the certificate whose SHA-256 equals [certSha256]
     * (lowercase hex) — nothing else, not even CA-valid chains. Hostname verification is
     * safe to relax precisely because trust can only come from the exact pinned
     * certificate: an attacker cannot substitute any other identity, CA-signed or not,
     * without failing the pin. (A CA fallback here would let any publicly valid
     * certificate bypass the disabled hostname check and MITM the connection.)
     *
     * [clientKeyManager] supplies the certificate to send when the server asks for one (mTLS).
     */
    fun clientWithPinnedCertificate(
        base: okhttp3.OkHttpClient,
        certSha256: String,
        clientKeyManager: KeyManager? = null,
    ): okhttp3.OkHttpClient =
        withTls(base, PinnedTrustManager(certSha256.lowercase()), clientKeyManager)
            .hostnameVerifier { _, _ -> true }
            .build()

    /**
     * Wraps [base] so TLS sends the certificate from [clientKeyManager] when the server asks for
     * one (mTLS). The server is verified as usual: a CA-valid chain and a matching hostname.
     */
    fun clientWithClientCertificate(
        base: okhttp3.OkHttpClient,
        clientKeyManager: KeyManager,
        trustManager: X509TrustManager = platformTrustManager(),
    ): okhttp3.OkHttpClient = withTls(base, trustManager, clientKeyManager).build()

    private fun withTls(
        base: okhttp3.OkHttpClient,
        trustManager: X509TrustManager,
        clientKeyManager: KeyManager?,
    ): okhttp3.OkHttpClient.Builder {
        val keyManagers = clientKeyManager?.let { arrayOf(it) }
        val sslContext = SSLContext.getInstance("TLS").apply { init(keyManagers, arrayOf(trustManager), null) }
        return base.newBuilder().sslSocketFactory(sslContext.socketFactory, trustManager)
    }

    private fun platformTrustManager(): X509TrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    /**
     * Connects to [host]:[port], performs a TLS handshake without validating trust, and
     * returns the leaf certificate's fingerprint. Nothing but the handshake is exchanged;
     * the caller shows the fingerprint to the user before anything is trusted.
     */
    suspend fun fetchCertificate(host: String, port: Int): CertificateFingerprint = withContext(Dispatchers.IO) {
        // Captured while verifying, because a server that requires a client certificate fails the
        // handshake after it has already presented its own
        var presented: X509Certificate? = null
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                presented = chain.firstOrNull()
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
        val sslContext = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustAll), null) }
        val factory: SSLSocketFactory = sslContext.socketFactory
        try {
            Socket().use { raw ->
                raw.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                raw.soTimeout = CONNECT_TIMEOUT_MS
                (factory.createSocket(raw, host, port, true) as SSLSocket).use { socket ->
                    try {
                        socket.startHandshake()
                    } catch (e: IOException) {
                        if (presented == null) throw e
                    }
                    val leaf = presented ?: throw DaemonException.UntrustedServer("Server sent no certificate")
                    CertificateFingerprint(
                        sha256 = sha256Hex(leaf.encoded),
                        subject = leaf.subjectX500Principal.name,
                    )
                }
            }
        } catch (e: DaemonException) {
            throw e
        } catch (e: Exception) {
            throw DaemonException.Connection("Cannot read the certificate of $host:$port", e)
        }
    }

    internal fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private const val CONNECT_TIMEOUT_MS = 7_000
}

/**
 * Trusts exactly one certificate: the explicitly pinned one. Deliberately no CA fallback —
 * combined with the relaxed hostname verifier, a CA path would let any publicly valid
 * certificate impersonate the pinned server.
 */
private class PinnedTrustManager(private val pinnedSha256: String) : X509TrustManager {

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
        throw CertificateException("Not used to verify clients")
    }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        val leaf = chain.firstOrNull()
            ?: throw CertificateException("Server sent no certificate")
        if (Tls.sha256Hex(leaf.encoded) != pinnedSha256) {
            throw CertificateException("Server certificate does not match the pinned fingerprint")
        }
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
}
