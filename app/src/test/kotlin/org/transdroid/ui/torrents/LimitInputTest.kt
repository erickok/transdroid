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
import org.junit.Assert.assertNull
import org.junit.Test

class LimitInputTest {

    private fun LimitInput.type(keys: String) = keys.fold(this) { input, key -> input.press(key) }

    @Test
    fun `loaded limits show as whole or one-decimal MB, else KB`() {
        assertEquals(LimitInput("1", megabytes = true, unlimited = false), LimitInput.from(1024L * 1024))
        assertEquals(LimitInput("2.5", megabytes = true, unlimited = false), LimitInput.from(1024L * 1024 * 5 / 2))
        assertEquals(LimitInput("512", megabytes = false, unlimited = false), LimitInput.from(512L * 1024))
        // A Transmission server counting 1000-byte kB: 500 kB/s shows as the nearest KB
        assertEquals(LimitInput("488", megabytes = false, unlimited = false), LimitInput.from(500_000))
        // ...but 1.5 MB/s sent as 1573 kB comes back as 1.5 MB/s
        assertEquals(LimitInput("1.5", megabytes = true, unlimited = false), LimitInput.from(1_573_000))
        assertEquals(LimitInput("", megabytes = true, unlimited = true), LimitInput.from(null))
    }

    @Test
    fun `typed values convert to bytes per second`() {
        val empty = LimitInput("", megabytes = true, unlimited = false)
        assertEquals(1024L * 1024 * 3 / 2, empty.type("1.5").bytesPerSecond)
        assertEquals(200L * 1024, empty.copy(megabytes = false).type("200").bytesPerSecond)
        // Nothing, or 0, means no limit rather than a limit of 0
        assertNull(empty.bytesPerSecond)
        assertNull(empty.type("0").bytesPerSecond)
    }

    @Test
    fun `keys edit the value like a calculator`() {
        val empty = LimitInput("", megabytes = true, unlimited = false)
        assertEquals("0.", empty.type(".").text)
        assertEquals("1.5", empty.type("1.5.").text) // a second point is ignored
        assertEquals("7", empty.type("07").text) // a leading 0 is replaced
        assertEquals("12", empty.type("123<").text)
        assertEquals("123456", empty.type("1234567").text) // at most 6 digits
    }

    @Test
    fun `typing into an unlimited field starts a new value`() {
        val unlimited = LimitInput.from(null)
        assertEquals(LimitInput("5", megabytes = true, unlimited = false), unlimited.press('5'))
        assertEquals(LimitInput("", megabytes = true, unlimited = false), unlimited.press('<'))
        assertEquals("0.", unlimited.press('.').text)
    }
}
