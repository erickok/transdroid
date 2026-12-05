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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.transdroid.protocol.internal.readTorrentFile

class TorrentFileTest {

    private fun read(bencode: String) = readTorrentFile(bencode.toByteArray())

    @Test
    fun readsTheCommentAfterSkippingEarlierValues() {
        assertEquals(
            "https://t.example/1 é",
            read("d8:announce3:url13:announce-listll1:aee13:creation datei1700000000e7:comment22:https://t.example/1 é4:infod1:xi1eee")?.comment,
        )
    }

    @Test
    fun aTorrentWithoutCommentHasNullComment() {
        assertNull(read("d8:announce3:url4:infod1:xi1eee")!!.comment)
    }

    @Test
    fun anythingButATorrentGivesNull() {
        assertNull(read("d7:comment3:abce")) // no info
        assertNull(read("d7:comment99:short4:infodee")) // length past the end
        assertNull(read("d4:infod1:xi1ee")) // truncated
        assertNull(read("<html>Please log in</html>"))
        assertNull(read(""))
    }
}
