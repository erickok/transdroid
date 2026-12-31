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

import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManager
import okhttp3.OkHttpClient
import okhttp3.Request
import org.transdroid.protocol.deluge.DelugeAdapter
import org.transdroid.protocol.qbittorrent.QbittorrentAdapter
import org.transdroid.protocol.rtorrent.RtorrentAdapter
import org.transdroid.protocol.transmission.TransmissionAdapter

/**
 * A connection to one torrent daemon. Implementations are stateless beyond connection/session
 * bookkeeping and safe to call from any dispatcher; all calls block on network I/O internally
 * on the IO dispatcher. All methods throw [DaemonException] on failure.
 */
interface DaemonAdapter {
    val config: DaemonConfig

    /** Verifies connectivity and credentials, returning a daemon version description. */
    suspend fun testConnection(): String

    suspend fun listTorrents(): List<Torrent>

    /** Labels from the client's server-side registry, when this adapter can query it. */
    suspend fun listConfiguredLabels(): List<String> = emptyList()

    /**
     * Adds a torrent by magnet link or a URL to a .torrent file. With [startPaused] the
     * torrent is added stopped, so files can be deselected before starting it. A blank or null
     * [downloadLocation] leaves the server's own default directory in effect; otherwise every
     * client is asked to place the torrent there directly at add time (see each adapter's
     * implementation for how - rTorrent has no add-time parameter for this and instead passes an
     * extra `d.directory.set` command alongside the load call).
     *
     * A blank or null [label] adds the torrent without one. qBittorrent and rTorrent set it in
     * the add request itself; Transmission and Deluge need a follow-up call with the new
     * torrent's id. If only that follow-up fails, the torrent is added and a
     * [DaemonException.LabelNotSet] is thrown.
     */
    suspend fun addByUrl(url: String, startPaused: Boolean = false, downloadLocation: String? = null, label: String? = null)

    /** Adds a torrent from the raw bytes of a .torrent file. See [addByUrl] for [downloadLocation] and [label]. */
    suspend fun addByFile(
        fileName: String,
        contents: ByteArray,
        startPaused: Boolean = false,
        downloadLocation: String? = null,
        label: String? = null,
    )

    suspend fun start(torrentId: String)

    suspend fun pause(torrentId: String)

    /** Whether [forceStart] applies to this client. */
    val supportsForceStart: Boolean get() = false

    /**
     * Starts a queued torrent now, skipping the client's queue (Transmission's Resume Now,
     * qBittorrent's Force Resume).
     */
    suspend fun forceStart(torrentId: String): Unit =
        throw UnsupportedOperationException("Force start is not supported")

    suspend fun remove(torrentId: String, deleteData: Boolean)

    suspend fun listFiles(torrentId: String): List<TorrentFile>

    /**
     * Changes one file's download priority. Clients without a LOW level treat LOW as
     * NORMAL; OFF always means "do not download".
     */
    suspend fun setFilePriority(torrentId: String, fileIndex: Int, priority: FilePriority)

    suspend fun listTrackers(torrentId: String): List<Tracker>

    /** Whether [removeTracker] or [setTrackerEnabled] applies to this client, if either. */
    val trackerEditing: TrackerEditing get() = TrackerEditing.NONE

    /** Removes [tracker] from the torrent; only where [trackerEditing] is [TrackerEditing.REMOVE]. */
    suspend fun removeTracker(torrentId: String, tracker: Tracker): Unit =
        throw UnsupportedOperationException("Removing trackers is not supported")

    /** Switches [tracker] off or back on; only where [trackerEditing] is [TrackerEditing.DISABLE]. */
    suspend fun setTrackerEnabled(torrentId: String, tracker: Tracker, enabled: Boolean): Unit =
        throw UnsupportedOperationException("Disabling trackers is not supported")

    /** Connected peers for this torrent, normalized across client types; empty when none are connected. */
    suspend fun listPeers(torrentId: String): List<Peer>

    /**
     * The .torrent's free-text comment (often the tracker's page for the release), or null when
     * it has none. rTorrent only knows it for torrents ruTorrent added, which saves it in custom2.
     */
    suspend fun getComment(torrentId: String): String? = null

    /**
     * Sets (replaces) the torrent's label; a blank string clears it. Every client supports some
     * notion of a per-torrent label, but the exact model differs - qBittorrent and Deluge keep a
     * server-side registry that a label must be created in before it can be assigned (handled
     * internally here), while Transmission and rTorrent just accept an arbitrary string.
     */
    suspend fun setLabel(torrentId: String, label: String)

    /**
     * Forces a data recheck: re-hashes the torrent's downloaded pieces against the .torrent
     * file's piece hashes to verify integrity. Every client supports this natively.
     */
    suspend fun checkData(torrentId: String)

    /**
     * Moves the torrent's download directory to [location]. Transmission, qBittorrent and
     * Deluge physically move the files on disk; rTorrent has no RPC call that does this and can
     * only repoint where it looks for the data (see RtorrentAdapter's implementation) - existing
     * files are not moved on disk for rTorrent servers, so [location] must already contain them.
     */
    suspend fun setDownloadLocation(torrentId: String, location: String)

    /** Whether this client exposes an alternative ("turtle") speed limits toggle at all. */
    val supportsAltSpeedLimits: Boolean get() = false

    /** Whether alternative speed limits are currently active. Only meaningful when [supportsAltSpeedLimits]. */
    suspend fun isAltSpeedLimitsEnabled(): Boolean = false

    /** Enables or disables alternative ("turtle") speed limits. No-op where unsupported. */
    suspend fun setAltSpeedLimitsEnabled(enabled: Boolean) {}

    /** Whether [getSpeedLimits] and [setSpeedLimits] apply to this client. */
    val supportsSpeedLimits: Boolean get() = false

    /** The daemon's global (normal, not alternative) download and upload limits. */
    suspend fun getSpeedLimits(): SpeedLimits =
        throw UnsupportedOperationException("Speed limits are not supported")

    /** Sets the daemon's global download and upload limits; a null limit removes it. */
    suspend fun setSpeedLimits(limits: SpeedLimits): Unit =
        throw UnsupportedOperationException("Speed limits are not supported")
}

object DaemonAdapterFactory {

    /** A default client with timeouts suited for home servers and seedboxes. */
    fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    /**
     * [clientKeyManager] authenticates this server connection with a client certificate (mTLS).
     * It is only used for the daemon itself, never for downloading .torrent files from elsewhere.
     */
    fun create(
        config: DaemonConfig,
        httpClient: OkHttpClient = defaultHttpClient(),
        clientKeyManager: KeyManager? = null,
    ): DaemonAdapter {
        val pin = config.pinnedCertSha256?.takeIf { it.isNotBlank() }
        var client = when {
            pin != null -> Tls.clientWithPinnedCertificate(httpClient, pin, clientKeyManager)
            clientKeyManager != null -> Tls.clientWithClientCertificate(httpClient, clientKeyManager)
            else -> httpClient
        }
        if (config.customHeaders.isNotEmpty()) {
            client = client.newBuilder().addInterceptor { chain ->
                chain.proceed(withCustomHeaders(chain.request(), config.customHeaders))
            }.build()
        }
        return when (config.type) {
            DaemonType.TRANSMISSION -> TransmissionAdapter(config, client)
            DaemonType.QBITTORRENT -> QbittorrentAdapter(config, client)
            DaemonType.RTORRENT -> RtorrentAdapter(config, client, downloadClient = httpClient)
            DaemonType.DELUGE -> DelugeAdapter(config, client)
        }
    }

    /**
     * Custom headers never clobber what the adapter itself set: its session cookie or
     * Authorization must survive (a replaced Cookie loses the qBittorrent/Deluge session and
     * every request fails as "unauthorized"), so a same-named Cookie is appended to the
     * adapter's and any other header the adapter already sent is left alone.
     */
    internal fun withCustomHeaders(request: Request, custom: Map<String, String>): Request {
        val builder = request.newBuilder()
        custom.forEach { (name, value) ->
            val existing = request.header(name)
            when {
                existing == null -> builder.header(name, value)
                name.equals("Cookie", ignoreCase = true) -> builder.header(name, "$existing; $value")
                else -> Unit
            }
        }
        return builder.build()
    }
}
