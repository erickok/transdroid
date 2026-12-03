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
 * [DaemonException.Connection] and TLS trust failures to [DaemonException.UntrustedServer].
 * The caller owns closing the returned response.
 */
internal suspend fun OkHttpClient.executeOnIo(request: Request): Response =
    withContext(Dispatchers.IO) {
        try {
            newCall(request).execute()
        } catch (e: SSLException) {
            throw DaemonException.UntrustedServer(
                "TLS to ${request.url.host}:${request.url.port} failed; the certificate may be self-signed", e,
            )
        } catch (e: IOException) {
            throw DaemonException.Connection("Cannot reach ${request.url.host}:${request.url.port}", e)
        }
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
