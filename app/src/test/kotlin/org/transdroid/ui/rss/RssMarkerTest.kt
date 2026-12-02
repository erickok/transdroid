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
package org.transdroid.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.transdroid.protocol.rss.RssItem

class RssMarkerTest {

    private fun item(timestamp: Long?) = RssItem(title = "t", link = null, torrentUrl = null, timestamp = timestamp, sizeBytes = null)

    @Test
    fun `the marker takes the newest date, also from an oldest-first feed`() {
        assertEquals(30L, advancedMarker(listOf(item(10), item(20), item(30)), current = 5))
    }

    @Test
    fun `the marker never moves backwards`() {
        assertNull(advancedMarker(listOf(item(10), item(20)), current = 25))
        assertNull(advancedMarker(listOf(item(10), item(20)), current = 20))
    }

    @Test
    fun `a feed without dates keeps the marker`() {
        assertNull(advancedMarker(listOf(item(null)), current = 5))
    }

    @Test
    fun `items stay new against the session marker after the stored one moved on`() {
        // First fetch: marker 20 was stored before, so 30 is new; the stored marker then moves to 30.
        // A refresh still compares against the session marker 20, so 30 stays new.
        assertTrue(isNewItem(item(30), sessionMarker = 20))
        assertFalse(isNewItem(item(20), sessionMarker = 20))
    }

    @Test
    fun `nothing is new on the very first view, or without a date`() {
        assertFalse(isNewItem(item(30), sessionMarker = null))
        assertFalse(isNewItem(item(null), sessionMarker = 20))
    }
}
