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
import org.junit.Assert.assertFalse
import org.junit.Test
import org.transdroid.protocol.Torrent
import org.transdroid.protocol.TorrentStatus
import org.transdroid.widget.WidgetListOptions
import org.transdroid.widget.WidgetTorrent

class TorrentSortTest {

    private fun torrent(
        name: String,
        size: Long = 0,
        progress: Float = 0f,
        down: Long = 0,
        up: Long = 0,
        ratio: Float = 0f,
        added: Long? = null,
        completed: Long? = null,
        seeders: Int = 0,
        leechers: Int = 0,
    ) = Torrent(
        id = name, name = name, status = TorrentStatus.SEEDING, progress = progress,
        downloadRate = down, uploadRate = up, sizeBytes = size, downloadedBytes = 0, uploadedBytes = 0,
        ratio = ratio, addedTimestamp = added, completedTimestamp = completed,
        seedersConnected = seeders, leechersConnected = leechers,
    )

    private fun List<Torrent>.sortedNames(sort: TorrentSort, descending: Boolean = sort.defaultDescending) =
        sortedWith(sort.comparator(descending)).map { it.name }

    @Test
    fun `only name starts ascending`() {
        TorrentSort.entries.forEach { assertEquals(it.name, it != TorrentSort.NAME, it.defaultDescending) }
        assertFalse(TorrentSort.NAME.defaultDescending)
    }

    @Test
    fun `numeric fields sort largest first by default`() {
        val torrents = listOf(
            torrent("a", size = 1, progress = 0.2f, down = 30, up = 300, ratio = 2f, seeders = 5, leechers = 1),
            torrent("b", size = 3, progress = 0.9f, down = 10, up = 100, ratio = 1f, seeders = 9, leechers = 0),
            torrent("c", size = 2, progress = 0.5f, down = 20, up = 200, ratio = 3f, seeders = 0, leechers = 4),
        )
        assertEquals(listOf("b", "c", "a"), torrents.sortedNames(TorrentSort.SIZE))
        assertEquals(listOf("b", "c", "a"), torrents.sortedNames(TorrentSort.PROGRESS))
        assertEquals(listOf("a", "c", "b"), torrents.sortedNames(TorrentSort.DOWNLOAD_SPEED))
        assertEquals(listOf("a", "c", "b"), torrents.sortedNames(TorrentSort.UPLOAD_SPEED))
        assertEquals(listOf("c", "a", "b"), torrents.sortedNames(TorrentSort.RATIO))
        assertEquals(listOf("b", "a", "c"), torrents.sortedNames(TorrentSort.SEEDERS))
        assertEquals(listOf("c", "a", "b"), torrents.sortedNames(TorrentSort.LEECHERS))
        assertEquals(listOf("c", "a", "b"), torrents.sortedNames(TorrentSort.SEEDERS, descending = false))
        assertEquals(listOf("b", "c", "a"), torrents.sortedNames(TorrentSort.UPLOAD_SPEED, descending = false))
    }

    @Test
    fun `date completed keeps unfinished torrents last in both directions`() {
        val torrents = listOf(
            torrent("unfinished"),
            torrent("older", completed = 100),
            torrent("newer", completed = 200),
        )
        assertEquals(listOf("newer", "older", "unfinished"), torrents.sortedNames(TorrentSort.DATE_COMPLETED))
        assertEquals(listOf("older", "newer", "unfinished"), torrents.sortedNames(TorrentSort.DATE_COMPLETED, descending = false))
    }

    @Test
    fun `widget orders like the torrent list`() {
        val torrents = listOf(
            torrent("unfinished", size = 5, progress = 0.5f, up = 50, ratio = 0.5f, added = 3, seeders = 2, leechers = 7),
            torrent("older", size = 9, progress = 1f, up = 10, ratio = 2f, added = 1, completed = 100, seeders = 8, leechers = 3),
            torrent("newer", size = 1, progress = 1f, up = 90, ratio = 1f, added = 2, completed = 200, seeders = 4, leechers = 0),
        )
        val widgetTorrents = torrents.map {
            WidgetTorrent(
                id = it.id, name = it.name, status = it.status, progress = it.progress,
                downloadRate = it.downloadRate, uploadRate = it.uploadRate, addedTimestamp = it.addedTimestamp,
                ratio = it.ratio, completedTimestamp = it.completedTimestamp, sizeBytes = it.sizeBytes,
                seeders = it.seedersConnected, leechers = it.leechersConnected,
            )
        }
        TorrentSort.entries.forEach { sort ->
            listOf(true, false).forEach { descending ->
                val options = WidgetListOptions(sort, descending, showInactive = true)
                assertEquals(
                    "$sort descending=$descending",
                    torrents.sortedWith(sort.comparator(descending).thenBy { it.name.lowercase() }).map { it.name },
                    options.select(widgetTorrents).map { it.name },
                )
            }
        }
    }
}
