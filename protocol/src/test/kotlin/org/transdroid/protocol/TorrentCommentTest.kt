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
import org.transdroid.protocol.internal.torrentComment

class TorrentCommentTest {

    private fun comment(bencode: String) = torrentComment(bencode.toByteArray())

    @Test
    fun readsTheCommentAfterSkippingEarlierValues() {
        assertEquals(
            "https://t.example/1 é",
            comment("d8:announce3:url13:announce-listll1:aee13:creation datei1700000000e7:comment22:https://t.example/1 é4:infod1:xi1eee"),
        )
    }

    @Test
    fun noCommentOrMalformedGivesNull() {
        assertNull(comment("d8:announce3:url4:infod1:xi1eee"))
        assertNull(comment("d7:comment99:short"))
        assertNull(comment("not bencode"))
        assertNull(comment(""))
    }
}
