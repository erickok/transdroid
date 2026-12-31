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
import org.junit.Assert.assertTrue
import org.junit.Test
import org.transdroid.protocol.Torrent
import org.transdroid.protocol.TorrentStatus

class TorrentFiltersTest {

    private fun torrent(
        id: String,
        labels: List<String> = emptyList(),
        trackers: List<String> = emptyList(),
        status: TorrentStatus = TorrentStatus.SEEDING,
    ) = Torrent(
        id = id,
        name = id,
        status = status,
        progress = 1f,
        downloadRate = 0,
        uploadRate = 0,
        sizeBytes = 1,
        downloadedBytes = 1,
        uploadedBytes = 0,
        ratio = 0f,
        labels = labels,
        trackers = trackers,
    )

    @Test
    fun `selection drops torrents a filter hides`() {
        val ui = TorrentsUiState(
            torrents = listOf(torrent("a", labels = listOf("tv")), torrent("b", labels = listOf("film")), torrent("c")),
            selection = setOf("a", "b", "c"),
        )
        val filtered = ui.copy(labelFilters = setOf("tv")).withPrunedSelection()
        assertEquals(setOf("a"), filtered.selection)
        assertEquals(listOf("a"), filtered.selectedTorrents.map { it.id })
        // Hiding every selected torrent ends selection mode
        assertFalse(ui.copy(nameQuery = "zzz").withPrunedSelection().selecting)
    }

    @Test
    fun `drawer counts follow the other sections' filters but not their own`() {
        val ui = TorrentsUiState(
            torrents = listOf(
                torrent("a", labels = listOf("tv"), trackers = listOf("t1"), status = TorrentStatus.SEEDING),
                torrent("b", labels = listOf("tv"), trackers = listOf("t2"), status = TorrentStatus.DOWNLOADING),
                torrent("c", trackers = listOf("t1"), status = TorrentStatus.DOWNLOADING),
            ),
        )
        // Nothing selected: plain totals
        assertEquals(2, ui.countFor(TorrentFilter.DOWNLOADING))
        assertEquals(2, ui.countForTracker("t1"))

        val downloadingOnT1 = ui.copy(filter = TorrentFilter.DOWNLOADING, trackerFilters = setOf("t1"))
        // Status counts within tracker t1; own section ignored, so Seeding still shows its count
        assertEquals(1, downloadingOnT1.countFor(TorrentFilter.DOWNLOADING))
        assertEquals(1, downloadingOnT1.countFor(TorrentFilter.SEEDING))
        // Tracker counts within Downloading
        assertEquals(1, downloadingOnT1.countForTracker("t1"))
        assertEquals(1, downloadingOnT1.countForTracker("t2"))
        // Label counts within both
        assertEquals(0, downloadingOnT1.drawerCountForLabel("tv"))
        assertEquals(1, downloadingOnT1.drawerCountForLabel(NO_LABEL))
        // The label pickers keep server-wide counts
        assertEquals(2, downloadingOnT1.countForLabel("tv"))
        // The name filter narrows every section
        assertEquals(0, downloadingOnT1.copy(nameQuery = "a").countFor(TorrentFilter.DOWNLOADING))
    }

    @Test
    fun `stored filter names fall back to all`() {
        assertEquals(TorrentFilter.COMPLETED, TorrentFilter.fromName("COMPLETED"))
        assertEquals(TorrentFilter.ALL, TorrentFilter.fromName("RENAMED"))
        assertEquals(TorrentFilter.ALL, TorrentFilter.fromName(null))
    }

    @Test
    fun `drawer lists match the torrents when nothing stale is selected`() {
        val ui = TorrentsUiState(
            torrents = listOf(torrent("a", labels = listOf("tv"), trackers = listOf("t1")), torrent("b")),
            labelFilters = setOf("tv"),
        )
        assertEquals(listOf("tv"), ui.drawerLabels)
        assertTrue(ui.drawerShowsLabels)
        assertEquals(listOf("t1"), ui.drawerTrackers)
    }

    @Test
    fun `restored filters no torrent matches anymore stay in the drawer so they can be cleared`() {
        val ui = TorrentsUiState(
            torrents = listOf(torrent("a", labels = listOf("tv"), trackers = listOf("t1"))),
            labelFilters = setOf("movies", NO_LABEL),
            trackerFilters = setOf("gone.example"),
        )
        assertTrue(ui.visibleTorrents.isEmpty())
        assertEquals(listOf("movies", "tv"), ui.drawerLabels)
        assertTrue(ui.drawerShowsLabels)
        assertEquals(listOf("gone.example", "t1"), ui.drawerTrackers)
        // The label picker still only offers labels that exist on the server
        assertEquals(listOf("tv"), ui.availableLabels)
    }

    @Test
    fun `the labels section, with No label, shows whenever the server uses labels`() {
        val allLabelled = TorrentsUiState(torrents = listOf(torrent("a", labels = listOf("tv"))))
        assertTrue(allLabelled.drawerShowsLabels)
        assertEquals(0, allLabelled.countForLabel(NO_LABEL))
        // No labels on the server at all: "No label" would just match everything
        assertFalse(TorrentsUiState(torrents = listOf(torrent("a"))).drawerShowsLabels)
    }

    @Test
    fun `Start applies to queued torrents only where the client can force-start them`() {
        val queued = torrent("q", status = TorrentStatus.QUEUED)
        val deluge = TorrentsUiState(torrents = listOf(queued), selection = setOf("q"))
        assertFalse(deluge.canForceStart(queued))
        assertFalse(deluge.selectionCanStart)
        assertTrue("Pause still takes it out of the queue", deluge.selectionCanPause)

        val transmission = deluge.copy(forceStartSupported = true)
        assertTrue(transmission.canForceStart(queued))
        assertTrue(transmission.selectionCanStart)
        assertFalse(transmission.canForceStart(torrent("p", status = TorrentStatus.PAUSED)))
    }
}
