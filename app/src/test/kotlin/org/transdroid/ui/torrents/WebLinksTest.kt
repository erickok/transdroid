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
package org.transdroid.ui.torrents

import org.junit.Assert.assertEquals
import org.junit.Test

class WebLinksTest {

    private fun links(text: String) = findWebLinks(text).map { text.substring(it) }

    @Test
    fun findsLinksAndLeavesOffTrailingPunctuation() {
        assertEquals(
            listOf("https://tracker.example/torrents.php?id=1", "http://b.example/x"),
            links("See https://tracker.example/torrents.php?id=1. Mirror (http://b.example/x)"),
        )
    }

    @Test
    fun plainTextHasNoLinks() {
        assertEquals(emptyList<String>(), links("Created by mktorrent"))
    }
}
