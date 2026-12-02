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
package org.transdroid.background

import org.junit.Assert.assertEquals
import org.junit.Test
import org.transdroid.background.FinishedTorrentsWorker.Companion.newlyFinished
import org.transdroid.protocol.Torrent
import org.transdroid.protocol.TorrentStatus

class NewlyFinishedTest {

    private fun torrent(id: String, progress: Float) = Torrent(
        id = id, name = id, status = TorrentStatus.SEEDING, progress = progress,
        downloadRate = 0, uploadRate = 0, sizeBytes = 0, downloadedBytes = 0, uploadedBytes = 0, ratio = 0f,
    )

    @Test
    fun `a torrent added and finished between two checks is announced`() {
        val torrents = listOf(torrent("old", 1f), torrent("quick", 1f))
        assertEquals(listOf("quick"), newlyFinished(torrents, setOf("old")).map { it.id })
    }

    @Test
    fun `a torrent that was downloading and now finished is announced`() {
        val torrents = listOf(torrent("a", 1f), torrent("b", 0.4f))
        assertEquals(listOf("a"), newlyFinished(torrents, emptySet()).map { it.id })
    }

    @Test
    fun `the first check only sets the baseline`() {
        assertEquals(emptyList<Torrent>(), newlyFinished(listOf(torrent("a", 1f)), null))
    }
}
