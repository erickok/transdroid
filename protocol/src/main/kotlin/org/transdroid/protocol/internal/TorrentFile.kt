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

/** What the app reads from a .torrent file. */
internal class TorrentFileInfo(
    /** The top-level free-text comment, or null when it has none. */
    val comment: String?,
)

/**
 * Reads [bytes] as a .torrent file: a bencoded dictionary with an "info" dictionary. Null when
 * it isn't one, like the login or error page a link may serve instead.
 */
internal fun readTorrentFile(bytes: ByteArray): TorrentFileInfo? {
    var pos = 0
    fun byteAt(i: Int): Char = bytes[i].toInt().toChar()
    /** Moves past a string and returns where its contents are. */
    fun skipString(): IntRange {
        var colon = pos
        while (byteAt(colon) != ':') colon++
        val length = String(bytes, pos, colon - pos, Charsets.US_ASCII).toInt()
        require(length >= 0 && colon + 1 + length <= bytes.size)
        pos = colon + 1 + length
        return colon + 1 until pos
    }
    fun readString(): String = String(bytes.copyOfRange(skipString().first, pos), Charsets.UTF_8)
    fun skipValue() {
        when (byteAt(pos)) {
            'i' -> { while (byteAt(pos) != 'e') pos++; pos++ }
            'l', 'd' -> { pos++; while (byteAt(pos) != 'e') skipValue(); pos++ }
            else -> skipString()
        }
    }
    return try {
        if (byteAt(0) != 'd') return null
        pos = 1
        var comment: String? = null
        var hasInfo = false
        while (byteAt(pos) != 'e') {
            when (readString()) {
                "comment" -> comment = readString().takeIf { it.isNotBlank() }
                "info" -> { hasInfo = byteAt(pos) == 'd'; skipValue() }
                else -> skipValue()
            }
        }
        if (hasInfo) TorrentFileInfo(comment) else null
    } catch (e: Exception) {
        null // Truncated or malformed: out-of-range index, bad length
    } catch (e: StackOverflowError) {
        null // Absurdly deep nesting
    }
}
