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

/**
 * The top-level "comment" of a .torrent file, or null when it has none or isn't valid bencode.
 * Walks only as far as that key; dictionary keys are sorted, so it never reaches "info".
 */
internal fun torrentComment(torrent: ByteArray): String? {
    var pos = 0
    fun byteAt(i: Int): Char = torrent[i].toInt().toChar()
    fun readString(): ByteArray {
        var colon = pos
        while (byteAt(colon) != ':') colon++
        val length = String(torrent, pos, colon - pos, Charsets.US_ASCII).toInt()
        pos = colon + 1 + length
        return torrent.copyOfRange(colon + 1, pos)
    }
    fun skipValue() {
        when (byteAt(pos)) {
            'i' -> { while (byteAt(pos) != 'e') pos++; pos++ }
            'l', 'd' -> { pos++; while (byteAt(pos) != 'e') skipValue(); pos++ }
            else -> readString()
        }
    }
    return try {
        if (byteAt(0) != 'd') return null
        pos = 1
        while (byteAt(pos) != 'e') {
            val key = String(readString(), Charsets.UTF_8)
            if (key == "comment") return String(readString(), Charsets.UTF_8).takeIf { it.isNotBlank() }
            skipValue()
        }
        null
    } catch (e: Exception) {
        null // Truncated or malformed: out-of-range index, bad length
    } catch (e: StackOverflowError) {
        null // Absurdly deep nesting
    }
}
