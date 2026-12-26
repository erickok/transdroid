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
package org.transdroid.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test
import org.transdroid.protocol.Torrent
import org.transdroid.protocol.TorrentStatus

class StatusColorsTest {

    private val colors = LightStatusColors

    private fun torrent(status: TorrentStatus, progress: Float) = Torrent(
        id = "t",
        name = "Torrent",
        status = status,
        progress = progress,
        downloadRate = 0,
        uploadRate = 0,
        sizeBytes = 100,
        downloadedBytes = (progress * 100).toLong(),
        uploadedBytes = 0,
        ratio = 0f,
    )

    @Test
    fun aPausedTorrentThatFinishedReadsAsFinished() {
        val paused = torrent(TorrentStatus.PAUSED, 1f)
        assertEquals(colors.finished, colors.accent(paused))
        assertEquals(colors.finishedTrack, colors.track(paused))
    }

    @Test
    fun aPausedTorrentPartWayStaysIdle() {
        val paused = torrent(TorrentStatus.PAUSED, 0.5f)
        assertEquals(colors.idle, colors.accent(paused))
        assertEquals(colors.idleTrack, colors.track(paused))
    }

    @Test
    fun otherStatesKeepTheirStatusColor() {
        for (status in TorrentStatus.entries.filter { it != TorrentStatus.PAUSED }) {
            assertEquals(colors.accent(status), colors.accent(torrent(status, 1f)))
            assertEquals(colors.track(status), colors.track(torrent(status, 1f)))
        }
    }
}
