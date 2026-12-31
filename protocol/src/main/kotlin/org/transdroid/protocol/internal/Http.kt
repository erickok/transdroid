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
package org.transdroid.protocol.internal

import java.io.IOException
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.encodeToStream
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.Buffer
import okio.BufferedSink
import org.transdroid.protocol.DaemonException

/**
 * Executes [request] on the IO dispatcher, translating transport failures to
 * [DaemonException.Connection], TLS trust failures to [DaemonException.UntrustedServer] and a server
 * turning down the client's certificate (or lack of one) to [DaemonException.ClientCertificate].
 * The caller owns closing the returned response.
 */
internal suspend fun OkHttpClient.executeOnIo(request: Request): Response =
    withContext(Dispatchers.IO) {
        val server = "${request.url.host}:${request.url.port}"
        val response = try {
            newCall(request).execute()
        } catch (e: IOException) {
            throw when {
                e.isClientCertificateAlert() ->
                    DaemonException.ClientCertificate("$server did not accept the client certificate", e)
                e is SSLException ->
                    DaemonException.UntrustedServer("TLS to $server failed; the certificate may be self-signed", e)
                else -> DaemonException.Connection("Cannot reach $server", e)
            }
        }
        if (response.isClientCertificateRefusal()) {
            response.close()
            throw DaemonException.ClientCertificate("$server did not accept the client certificate")
        }
        response
    }

/**
 * [use], but on IO: closing an HTTPS body that wasn't read to its end reads the socket to discard
 * the rest, which throws NetworkOnMainThreadException on the main thread.
 */
internal suspend fun <T> Response.useOnIo(block: suspend (Response) -> T): T =
    withContext(Dispatchers.IO) { use { block(it) } }

/** [Response.close] on IO, for the same reason as [useOnIo]. */
internal suspend fun Response.closeOnIo() = withContext(Dispatchers.IO) { close() }

/**
 * TLS alerts the server sends about the client's certificate, as worded by the JDK ("Received
 * fatal alert: bad_certificate") and by Android's BoringSSL ("TLSV1_ALERT_UNKNOWN_CA", and
 * "TLSV1_CERTIFICATE_REQUIRED" for TLS 1.3's alert). Failures to verify the server are raised
 * locally and match neither. OpenSSL-based servers (HAProxy, Python) refuse a missing certificate
 * with a plain handshake_failure; on a modern server a cipher mismatch, its other cause, is rare.
 */
internal val CLIENT_CERTIFICATE_ALERT = Regex(
    "(Received fatal alert: |_ALERT_|TLSV1_)" +
        "(certificate_required|bad_certificate|unknown_ca|certificate_unknown|certificate_expired|" +
        "certificate_revoked|access_denied|handshake_failure)",
    RegexOption.IGNORE_CASE,
)

/**
 * Looks through suppressed exceptions too: for a host with several addresses OkHttp retries the
 * next one, and then reports that failure with the earlier alert attached to it.
 */
private fun Throwable.isClientCertificateAlert(depth: Int = 0): Boolean =
    CLIENT_CERTIFICATE_ALERT.containsMatchIn(message.orEmpty()) ||
        depth < 8 && (listOfNotNull(cause) + suppressed).any { it.isClientCertificateAlert(depth + 1) }

/** nginx completes the handshake and answers with an HTTP error page instead of a TLS alert. */
private fun Response.isClientCertificateRefusal(): Boolean {
    if (code != 400 || !request.isHttps) return false
    val body = peekBody(2048).string()
    return "No required SSL certificate was sent" in body || "The SSL certificate error" in body
}

/** Joins an optional base path and an endpoint into a normalized absolute path. */
internal fun joinPath(basePath: String?, endpoint: String): String {
    val base = basePath.orEmpty().trim('/')
    val end = endpoint.trim('/')
    return if (base.isEmpty()) "/$end" else "/$base/$end"
}

private val JSON_MEDIA_TYPE = "application/json".toMediaType()

/**
 * A JSON request body for [value]. Encodes straight into an Okio buffer (no intermediate Kotlin
 * String) while still declaring a real Content-Length: request payloads here are tiny regardless
 * of torrent count, and some servers (embedded/minimal HTTP stacks) don't handle a chunked
 * request body with no Content-Length at all.
 */
@OptIn(ExperimentalSerializationApi::class)
internal fun jsonRequestBody(value: JsonObject): RequestBody {
    val buffer = Buffer()
    Json.encodeToStream(value, buffer.outputStream())
    return object : RequestBody() {
        override fun contentType() = JSON_MEDIA_TYPE
        override fun contentLength() = buffer.size
        override fun writeTo(sink: BufferedSink) {
            sink.write(buffer.clone(), buffer.size)
        }
    }
}
