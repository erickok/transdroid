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
package org.transdroid.widget

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.transdroid.protocol.Torrent
import org.transdroid.protocol.TorrentStatus

private val Context.widgetDataStore by preferencesDataStore(name = "widget_state")

/** Only the fields the widget's torrent list rows actually render, kept deliberately small. */
@Serializable
data class WidgetTorrent(
    val id: String,
    val name: String,
    val status: TorrentStatus,
    val progress: Float,
    val downloadRate: Long,
    val uploadRate: Long,
    // Defaults let snapshots stored before widget sorting existed still decode
    val addedTimestamp: Long? = null,
    val ratio: Float = 0f,
    val completedTimestamp: Long? = null,
    val sizeBytes: Long = 0,
    val seeders: Int = 0,
    val leechers: Int = 0,
    /** See [Torrent.canStart]; a running rTorrent torrent can be in ERROR. */
    val canStart: Boolean = status.canStart,
)

@Serializable
data class WidgetState(
    val serverName: String? = null,
    val downloadingCount: Int = 0,
    val seedingCount: Int = 0,
    val totalCount: Int = 0,
    val downloadRate: Long = 0,
    val uploadRate: Long = 0,
    /**
     * The torrents any placed widget instance may list, in no particular order: each instance
     * filters and sorts them itself, see [WidgetListOptions.select].
     */
    val torrents: List<WidgetTorrent> = emptyList(),
    val updatedAtMillis: Long? = null,
)

/** Caps how many torrents are shown in the widget's scrollable list (and stored per list options in use). */
internal const val MAX_WIDGET_TORRENTS = 30

/**
 * A small snapshot of the last successful torrent list per server, written on every refresh
 * (foreground poll, the widget's own refresh button, or the background worker) and read by the
 * home screen widget - each widget instance picks which server's snapshot it shows, and in what
 * order, via [WidgetConfigureActivity]. No credentials are stored here - it is unencrypted
 * preference data - and each server's torrent list is limited to the top [MAX_WIDGET_TORRENTS]
 * for each combination of list options a placed widget uses, so a large library doesn't bloat
 * every write.
 */
class WidgetStateRepository(private val context: Context) {

    private val statesKey = stringPreferencesKey("widget_states_json")
    private val previewsVersionKey = intPreferencesKey("previews_published_for_version")

    private val json = Json { ignoreUnknownKeys = true }

    /** All servers' snapshots, keyed by server (profile) id. */
    val states: Flow<Map<String, WidgetState>> = context.widgetDataStore.data.map { prefs ->
        prefs[statesKey]?.let { raw ->
            try {
                json.decodeFromString<Map<String, WidgetState>>(raw)
            } catch (e: Exception) {
                emptyMap()
            }
        } ?: emptyMap()
    }

    /** The app version code the widget picker preview was last published for, see [publishWidgetPreviews]. */
    suspend fun previewsPublishedForVersion(): Int? = context.widgetDataStore.data.first()[previewsVersionKey]

    suspend fun setPreviewsPublishedForVersion(versionCode: Int) {
        context.widgetDataStore.edit { it[previewsVersionKey] = versionCode }
    }

    @Volatile
    private var lastWritten: Map<String, WidgetState> = emptyMap()

    suspend fun update(serverId: String, serverName: String, torrents: List<Torrent>) {
        // Nothing to show it on; a widget placed later fetches its own data first, see TransdroidWidget
        if (GlanceAppWidgetManager(context).getGlanceIds(TransdroidWidget::class.java).isEmpty()) return
        val all = torrents
            .map {
                WidgetTorrent(
                    id = it.id,
                    name = it.name,
                    status = it.status,
                    progress = it.progress,
                    downloadRate = it.downloadRate,
                    uploadRate = it.uploadRate,
                    addedTimestamp = it.addedTimestamp,
                    ratio = it.ratio,
                    completedTimestamp = it.completedTimestamp,
                    sizeBytes = it.sizeBytes,
                    seeders = it.seedersConnected,
                    leechers = it.leechersConnected,
                    canStart = it.canStart,
                )
            }
        val widgetTorrents = widgetConfiguredListOptions(context)
            .flatMap { options -> options.select(all) }
            .distinctBy { it.id }
        val snapshot = WidgetState(
            serverName = serverName,
            downloadingCount = torrents.count { it.status == TorrentStatus.DOWNLOADING },
            seedingCount = torrents.count { it.status == TorrentStatus.SEEDING },
            totalCount = torrents.size,
            downloadRate = torrents.sumOf { it.downloadRate },
            uploadRate = torrents.sumOf { it.uploadRate },
            torrents = widgetTorrents,
            updatedAtMillis = System.currentTimeMillis(),
        )
        val current = lastWritten.ifEmpty { states.first() }
        // Each server's list refreshes every few seconds while its app screen is open; skip the
        // write when nothing changed (comparing without the timestamp, which always differs).
        if (current[serverId]?.copy(updatedAtMillis = null) == snapshot.copy(updatedAtMillis = null)) return
        val updated = current + (serverId to snapshot)
        lastWritten = updated
        context.widgetDataStore.edit { prefs -> prefs[statesKey] = json.encodeToString(updated) }
        TransdroidWidget().updateAll(context)
    }

    /** Drops a deleted server's snapshot, so its torrent list isn't kept forever. */
    suspend fun forget(serverId: String) {
        val current = lastWritten.ifEmpty { states.first() }
        if (serverId !in current) return
        val updated = current - serverId
        lastWritten = updated
        context.widgetDataStore.edit { prefs -> prefs[statesKey] = json.encodeToString(updated) }
        TransdroidWidget().updateAll(context)
    }
}
