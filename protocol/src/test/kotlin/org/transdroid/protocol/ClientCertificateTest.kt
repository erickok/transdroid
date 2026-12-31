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

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.transdroid.protocol.internal.CLIENT_CERTIFICATE_ALERT
import org.transdroid.protocol.internal.executeOnIo

class ClientCertificateTest {

    private val serverCertificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
    private val clientCertificate = HeldCertificate.Builder().commonName("phone").build()
    private val serverPin = Tls.sha256Hex(serverCertificate.certificate.encoded)
    private val clientKeys = HandshakeCertificates.Builder().heldCertificate(clientCertificate).build().keyManager
    private val server = MockWebServer()

    @Before
    fun setUp() {
        val serverTls = HandshakeCertificates.Builder()
            .heldCertificate(serverCertificate)
            .addTrustedCertificate(clientCertificate.certificate)
            .build()
        server.useHttps(serverTls.sslSocketFactory(), false)
        server.requireClientAuth()
        // Over HTTP/2 on loopback the server can close before the preface is written, losing its alert
        server.protocols = listOf(Protocol.HTTP_1_1)
        server.start()
        server.enqueue(MockResponse().setBody("hello"))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private suspend fun OkHttpClient.fetch(): String =
        executeOnIo(Request.Builder().url(server.url("/")).build()).use { it.body!!.string() }

    private suspend inline fun <reified T : DaemonException> assertFails(client: OkHttpClient) {
        try {
            client.fetch()
            fail("Expected " + T::class.simpleName)
        } catch (e: DaemonException) {
            if (e !is T) throw e
        }
    }

    @Test
    fun `client certificate is sent to a pinned server`() = runTest {
        val client = Tls.clientWithPinnedCertificate(OkHttpClient(), serverPin, clientKeys)

        assertEquals("hello", client.fetch())
        assertEquals(
            clientCertificate.certificate,
            server.takeRequest().handshake!!.peerCertificates.first(),
        )
    }

    @Test
    fun `client certificate is sent to a CA-verified server`() = runTest {
        val trust = HandshakeCertificates.Builder().addTrustedCertificate(serverCertificate.certificate).build()

        val client = Tls.clientWithClientCertificate(OkHttpClient(), clientKeys, trust.trustManager)

        assertEquals("hello", client.fetch())
    }

    @Test
    fun `a server requiring a certificate is not reported as untrusted`() = runTest {
        assertFails<DaemonException.ClientCertificate>(Tls.clientWithPinnedCertificate(OkHttpClient(), serverPin))
    }

    @Test
    fun `a certificate the server does not trust is reported as such`() = runTest {
        val other = HandshakeCertificates.Builder().heldCertificate(HeldCertificate.Builder().build()).build()

        val client = Tls.clientWithPinnedCertificate(OkHttpClient(), serverPin, other.keyManager)

        assertFails<DaemonException.ClientCertificate>(client)
    }

    @Test
    fun `an unverifiable server is still reported as untrusted`() = runTest {
        assertFails<DaemonException.UntrustedServer>(Tls.clientWithClientCertificate(OkHttpClient(), clientKeys))
    }

    @Test
    fun `nginx's error page is reported as a certificate problem`() = runTest {
        server.shutdown()
        val nginx = MockWebServer()
        val serverTls = HandshakeCertificates.Builder().heldCertificate(serverCertificate).build()
        nginx.useHttps(serverTls.sslSocketFactory(), false)
        nginx.enqueue(MockResponse().setResponseCode(400).setBody("<center>No required SSL certificate was sent</center>"))
        nginx.start()
        try {
            Tls.clientWithPinnedCertificate(OkHttpClient(), serverPin)
                .executeOnIo(Request.Builder().url(nginx.url("/")).build())
            fail("Expected ClientCertificate")
        } catch (expected: DaemonException.ClientCertificate) {
        } finally {
            nginx.shutdown()
        }
    }

    @Test
    fun `the fingerprint of a server requiring a certificate can still be read`() = runTest {
        assertEquals(serverPin, Tls.fetchCertificate(server.hostName, server.port).sha256)
    }

    @Test
    fun `Android's wording of a refused client certificate is recognised`() {
        // As logged by BoringSSL on an API 34 emulator
        val boring = "Read error: ssl=0xb4: Failure in SSL library, usually a protocol error\nerror:10000410:SSL routines:OPENSSL_internal:"
        assertTrue(CLIENT_CERTIFICATE_ALERT.containsMatchIn(boring + "SSLV3_ALERT_HANDSHAKE_FAILURE"))
        assertTrue(CLIENT_CERTIFICATE_ALERT.containsMatchIn(boring + "TLSV1_CERTIFICATE_REQUIRED"))
        assertTrue(CLIENT_CERTIFICATE_ALERT.containsMatchIn(boring + "TLSV1_ALERT_UNKNOWN_CA"))
        // A server certificate this phone does not trust is a local failure, not an alert
        assertFalse(CLIENT_CERTIFICATE_ALERT.containsMatchIn("Trust anchor for certification path not found."))
    }
}
