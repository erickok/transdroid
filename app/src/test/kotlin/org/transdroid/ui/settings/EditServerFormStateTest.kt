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
package org.transdroid.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditServerFormStateTest {

    private fun formWithServer() = EditServerFormState(null).apply { applyParsedUrl("http://nas:9091") }

    @Test
    fun `a URL that doesn't parse blocks save instead of keeping the old host`() {
        val form = formWithServer()
        form.applyParsedUrl("http://my nas:9091")
        assertTrue("flagged while typing, so the panel hides stale values", form.urlUnparsed)
        assertFalse("but not shown as an error until save", form.urlError)
        assertFalse(form.validate())
        assertTrue(form.urlError)
    }

    @Test
    fun `a port out of range in the URL is a URL error, not a hidden port error`() {
        assertNull(parseServerUrl("http://nas:70000"))
        val form = formWithServer()
        form.applyParsedUrl("http://nas:70000")
        assertFalse(form.validate())
        assertTrue(form.urlError)
    }

    @Test
    fun `typing again clears the error and a good URL saves`() {
        val form = formWithServer()
        form.applyParsedUrl("http://my nas")
        form.validate()
        form.applyParsedUrl("http://nas2:9091")
        assertFalse(form.urlError)
        assertTrue(form.validate())
    }

    @Test
    fun `a local URL that doesn't parse blocks save`() {
        val form = formWithServer()
        form.localNetworkEnabled = true
        form.applyParsedLocalUrl("http://my nas")
        assertFalse(form.validate())
        assertTrue(form.localUrlError)
    }
}
