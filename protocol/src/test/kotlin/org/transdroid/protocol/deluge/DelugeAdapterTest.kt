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
package org.transdroid.protocol.deluge

import org.transdroid.protocol.SpeedLimits
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.transdroid.protocol.DaemonConfig
import org.transdroid.protocol.DaemonException
import org.transdroid.protocol.DaemonType
import org.transdroid.protocol.FilePriority
import org.transdroid.protocol.TorrentStatus
import org.transdroid.protocol.Tracker
import org.transdroid.protocol.TrackerStatus

class DelugeAdapterTest {

    private lateinit var server: MockWebServer
    private lateinit var adapter: DelugeAdapter

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        adapter = DelugeAdapter(
            DaemonConfig(
                type = DaemonType.DELUGE,
                host = server.hostName,
                port = server.port,
                password = "deluge",
            ),
            OkHttpClient(),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/deluge/$name")) { "Missing fixture $name" }
            .bufferedReader().readText()

    private fun loginOk() = MockResponse()
        .setBody("""{"result": true, "error": null, "id": 1}""")
        .setHeader("Set-Cookie", "_session_id=abc123; Path=/json")

    /** web.connected reply saying the Web UI is already attached to a daemon - the common case. */
    private fun connectedOk() = MockResponse().setBody("""{"result": true, "error": null, "id": 2}""")

    @Test
    fun `logs in with password and passes session cookie`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody(fixture("torrents-status.json")))

        adapter.listTorrents()

        val login = server.takeRequest()
        assertEquals("/json", login.path)
        val loginBody = login.body.readUtf8()
        assertTrue(loginBody.contains("\"method\":\"auth.login\""))
        assertTrue(loginBody.contains("\"deluge\""))
        val connectedCheck = server.takeRequest()
        assertTrue(connectedCheck.body.readUtf8().contains("\"method\":\"web.connected\""))
        val status = server.takeRequest()
        assertEquals("_session_id=abc123", status.getHeader("Cookie"))
        assertTrue(status.body.readUtf8().contains("core.get_torrents_status"))
    }

    @Test
    fun `rejected login maps to authentication error`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result": false, "error": null, "id": 1}"""))

        try {
            adapter.listTorrents()
            fail("Expected DaemonException.Authentication")
        } catch (expected: DaemonException.Authentication) {
        }
    }

    @Test
    fun `connects to the daemon host when the web UI is not already connected`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(MockResponse().setBody("""{"result": false, "error": null, "id": 2}"""))
        server.enqueue(
            MockResponse().setBody(
                """{"result": [["405b6c37a1e3b5527fc0c4a2b0fea54f0bd0c000", "127.0.0.1", 58846, "Online"]], "error": null, "id": 3}"""
            )
        )
        server.enqueue(MockResponse().setBody("""{"result": [], "error": null, "id": 4}"""))
        server.enqueue(MockResponse().setBody(fixture("torrents-status.json")))

        val torrents = adapter.listTorrents()

        assertEquals(4, torrents.size)
        server.takeRequest() // login
        server.takeRequest() // web.connected -> false
        assertTrue(server.takeRequest().body.readUtf8().contains("\"method\":\"web.get_hosts\""))
        val connect = server.takeRequest().body.readUtf8()
        assertTrue(connect.contains("\"method\":\"web.connect\""))
        assertTrue(connect.contains("405b6c37a1e3b5527fc0c4a2b0fea54f0bd0c000"))
    }

    @Test
    fun `no configured daemon host is a diagnosable error`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(MockResponse().setBody("""{"result": false, "error": null, "id": 2}"""))
        server.enqueue(MockResponse().setBody("""{"result": [], "error": null, "id": 3}"""))

        try {
            adapter.listTorrents()
            fail("Expected DaemonException.UnexpectedResponse")
        } catch (expected: DaemonException.UnexpectedResponse) {
            assertTrue(expected.message!!.contains("no daemon host configured"))
        }
    }

    @Test
    fun `list torrents parses and normalizes fixture`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody(fixture("torrents-status.json")))

        val torrents = adapter.listTorrents().sortedByDescending { it.addedTimestamp }

        assertEquals(4, torrents.size)
        val downloading = torrents[0]
        assertEquals("8c212779b4abde7c6bc608063a0d008b7e40ce32", downloading.id)
        assertEquals(TorrentStatus.DOWNLOADING, downloading.status)
        assertEquals("percent scale normalized to 0..1", 0.4266f, downloading.progress, 0.001f)
        assertEquals(1220L, downloading.etaSeconds)
        assertEquals(34, downloading.peersConnected)
        assertEquals(22, downloading.seedersConnected)
        assertEquals("num_peers already excludes seeds", 12, downloading.leechersConnected)
        assertEquals("Label plugin value maps to a label", listOf("linux-isos"), downloading.labels)
        assertEquals(listOf("tracker.example.org", "backup.tracker.net"), downloading.trackers)

        val seeding = torrents[1]
        assertEquals(TorrentStatus.SEEDING, seeding.status)
        assertNull("eta 0 must normalize to null", seeding.etaSeconds)
        assertEquals(1753450000L, seeding.completedTimestamp)
        assertNull("completed_time 0 means not finished", downloading.completedTimestamp)
        assertEquals("no trackers field in the fixture must normalize to empty", emptyList<String>(), seeding.trackers)

        val paused = torrents[2]
        assertEquals(TorrentStatus.PAUSED, paused.status)
        assertEquals("negative ratio must clamp to 0", 0f, paused.ratio, 0.001f)
        assertNull("absent on Deluge 1.3", paused.completedTimestamp)

        val errored = torrents[3]
        assertEquals(TorrentStatus.ERROR, errored.status)
        assertEquals("Files missing", errored.error)
    }

    @Test
    fun `expired session re-authenticates once`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(
            MockResponse().setBody("""{"result": null, "error": {"message": "Not authenticated", "code": 1}, "id": 2}""")
        )
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody(fixture("torrents-status.json")))

        val torrents = adapter.listTorrents()

        assertEquals(4, torrents.size)
        assertEquals(6, server.requestCount)
    }

    @Test
    fun `list trackers marks only the active tracker with live status`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(
            MockResponse().setBody(
                """{"result": {
                    "trackers": [
                        {"url": "https://tracker.example.org/announce", "tier": 0},
                        {"url": "udp://backup.tracker.net:80/announce", "tier": 1}
                    ],
                    "tracker_status": "Announce OK",
                    "tracker_host": "tracker.example.org"
                }, "error": null, "id": 2}"""
            )
        )

        val trackers = adapter.listTrackers("abcdef")

        assertEquals(2, trackers.size)
        val active = trackers[0]
        assertEquals(TrackerStatus.WORKING, active.status)
        assertEquals("Announce OK", active.message)

        val inactive = trackers[1]
        assertEquals("Deluge only reports live status for the active tracker", TrackerStatus.IDLE, inactive.status)
        assertNull(inactive.message)
    }

    @Test
    fun `list trackers reads tracker errors as error status`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(
            MockResponse().setBody(
                """{"result": {
                    "trackers": [{"url": "https://tracker.example.org/announce", "tier": 0}],
                    "tracker_status": "Error: Unregistered torrent",
                    "tracker_host": "tracker.example.org"
                }, "error": null, "id": 2}"""
            )
        )

        val trackers = adapter.listTrackers("abcdef")

        assertEquals(TrackerStatus.ERROR, trackers[0].status)
    }

    @Test
    fun `list files maps sizes, progress and priorities, tolerating float numbers`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(
            MockResponse().setBody(
                """{"result": {
                    "files": [
                        {"index": 0, "path": "show/episode1.mkv", "size": 1000000, "offset": 0},
                        {"index": 1.0, "path": "show/sample.mkv", "size": 2000.0, "offset": 1000000}
                    ],
                    "file_progress": [0.5, 1],
                    "file_priorities": [7, 0.0]
                }, "error": null, "id": 2}"""
            )
        )

        val files = adapter.listFiles("abcdef")

        assertEquals(2, files.size)
        assertEquals("show/episode1.mkv", files[0].path)
        assertEquals(1000000L, files[0].sizeBytes)
        assertEquals(500000L, files[0].downloadedBytes)
        assertEquals(FilePriority.HIGH, files[0].priority)
        assertEquals(1, files[1].index)
        assertEquals(2000L, files[1].downloadedBytes)
        assertEquals(FilePriority.OFF, files[1].priority)
    }

    @Test
    fun `set file priority rewrites the complete priorities array`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": {"file_priorities": [4, 4.0, 1]}, "error": null, "id": 2}"""))
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 3}"""))

        adapter.setFilePriority("abcdef", 1, FilePriority.OFF)

        server.takeRequest() // login
        server.takeRequest() // web.connected
        assertTrue(server.takeRequest().body.readUtf8().contains("\"file_priorities\""))
        val set = server.takeRequest().body.readUtf8()
        assertTrue(set.contains("\"method\":\"core.set_torrent_options\""))
        assertTrue(set.contains("\"file_priorities\":[4,0,1]"))
    }

    @Test
    fun `list peers splits ip-port and maps optional country`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(
            MockResponse().setBody(
                """{"result": {
                    "peers": [
                        {"ip": "203.0.113.5:51413", "client": "qBittorrent", "progress": 0.75, "down_speed": 125000, "up_speed": 4000, "country": "NL", "seed": false},
                        {"ip": "198.51.100.20:6881", "client": "", "progress": 1.0, "down_speed": 0, "up_speed": 250000, "country": "", "seed": true},
                        {"ip": "2001:db8::1:6881", "client": "Transmission 4.0.5", "progress": 0.5, "down_speed": 1000, "up_speed": 0, "country": "", "seed": false}
                    ]
                }, "error": null, "id": 2}"""
            )
        )

        val peers = adapter.listPeers("abcdef")

        assertEquals(3, peers.size)
        val first = peers[0]
        assertEquals("IP:port must split on the last colon", "203.0.113.5", first.ip)
        assertEquals(51413, first.port)
        assertEquals("qBittorrent", first.clientName)
        assertEquals(0.75f, first.progress, 0.0001f)
        assertEquals("NL", first.countryCode)
        assertNull("Deluge has no separate country name field", first.countryName)
        assertNull("Deluge reports no per-peer encryption state", first.encrypted)

        val second = peers[1]
        assertNull("blank client must normalize to null", second.clientName)
        assertNull("empty country string (no GeoIP db configured) must normalize to null", second.countryCode)

        val ipv6 = peers[2]
        assertEquals("Deluge does not bracket IPv6, so only the last colon separates the port", "2001:db8::1", ipv6.ip)
        assertEquals(6881, ipv6.port)
        assertEquals("[2001:db8::1]:6881", ipv6.endpoint)
    }

    @Test
    fun `pause and resume use list parameters`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 2}"""))
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 3}"""))

        adapter.pause("abcdef")
        adapter.start("abcdef")

        server.takeRequest() // login
        server.takeRequest() // web.connected
        val pause = server.takeRequest().body.readUtf8()
        assertTrue(pause.contains("\"method\":\"core.pause_torrent\""))
        assertTrue(pause.contains("[[\"abcdef\"]]"))
        val resume = server.takeRequest().body.readUtf8()
        assertTrue(resume.contains("\"method\":\"core.resume_torrent\""))
    }

    @Test
    fun `remove sends id and delete flag`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": true, "error": null, "id": 2}"""))

        adapter.remove("abcdef", deleteData = true)

        server.takeRequest() // login
        server.takeRequest() // web.connected
        val remove = server.takeRequest().body.readUtf8()
        assertTrue(remove.contains("\"method\":\"core.remove_torrent\""))
        assertTrue(remove.contains("[\"abcdef\",true]"))
    }

    @Test
    fun `check data calls core-force_recheck with a list of ids`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 3}"""))

        adapter.checkData("abcdef")

        server.takeRequest() // login
        server.takeRequest() // web.connected
        val recheck = server.takeRequest().body.readUtf8()
        assertTrue(recheck.contains("\"method\":\"core.force_recheck\""))
        assertTrue(recheck.contains("[\"abcdef\"]"))
    }

    @Test
    fun `add by url with a download location includes it in the options`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": "abcdef", "error": null, "id": 3}"""))

        adapter.addByUrl("magnet:?xt=urn:btih:abcdef", downloadLocation = "/downloads/movies")

        server.takeRequest() // login
        server.takeRequest() // web.connected
        val add = server.takeRequest().body.readUtf8()
        assertTrue(add.contains("\"method\":\"core.add_torrent_magnet\""))
        assertTrue(add.contains("\"download_location\":\"/downloads/movies\""))
    }

    @Test
    fun `add by url without a download location omits the option entirely`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": "abcdef", "error": null, "id": 3}"""))

        adapter.addByUrl("magnet:?xt=urn:btih:abcdef")

        server.takeRequest() // login
        server.takeRequest() // web.connected
        val add = server.takeRequest().body.readUtf8()
        assertTrue("no options should mean an empty options object", !add.contains("download_location"))
    }

    @Test
    fun `set download location calls core-move_storage with ids and destination`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 3}"""))

        adapter.setDownloadLocation("abcdef", "/downloads/new")

        server.takeRequest() // login
        server.takeRequest() // web.connected
        val move = server.takeRequest().body.readUtf8()
        assertTrue(move.contains("\"method\":\"core.move_storage\""))
        assertTrue(move.contains("[[\"abcdef\"],\"/downloads/new\"]"))
    }

    @Test
    fun `set label adds the label then assigns it`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 3}"""))
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 4}"""))

        adapter.setLabel("abcdef", "Movies")

        server.takeRequest() // login
        server.takeRequest() // web.connected
        val add = server.takeRequest().body.readUtf8()
        assertTrue(add.contains("\"method\":\"label.add\""))
        // label.add lowercases the name itself, and label.set_torrent must use that same name
        assertTrue(add.contains("[\"movies\"]"))
        val set = server.takeRequest().body.readUtf8()
        assertTrue(set.contains("\"method\":\"label.set_torrent\""))
        assertTrue(set.contains("[\"abcdef\",\"movies\"]"))
    }

    @Test
    fun `add with a label labels the torrent id the add call returned`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": "abcdef", "error": null, "id": 3}"""))
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 4}"""))
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 5}"""))

        adapter.addByUrl("magnet:?xt=urn:btih:abcdef", label = "Film")

        server.takeRequest() // login
        server.takeRequest() // web.connected
        assertTrue(server.takeRequest().body.readUtf8().contains("\"method\":\"core.add_torrent_magnet\""))
        assertTrue(server.takeRequest().body.readUtf8().contains("\"method\":\"label.add\""))
        assertTrue(server.takeRequest().body.readUtf8().contains("[\"abcdef\",\"film\"]"))
    }

    @Test
    fun `set label survives label add failing because it already exists`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(
            MockResponse().setBody("""{"result": null, "error": {"message": "Label already exists", "code": 5}, "id": 3}""")
        )
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 4}"""))

        adapter.setLabel("abcdef", "Movies")

        server.takeRequest() // login
        server.takeRequest() // web.connected
        server.takeRequest() // label.add (fails)
        val set = server.takeRequest().body.readUtf8()
        assertTrue(set.contains("\"method\":\"label.set_torrent\""))
    }

    @Test
    fun `set label with a blank string clears it without adding a label`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 3}"""))

        adapter.setLabel("abcdef", "")

        server.takeRequest() // login
        server.takeRequest() // web.connected
        val set = server.takeRequest().body.readUtf8()
        assertTrue(set.contains("\"method\":\"label.set_torrent\""))
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `lost daemon connection is re-established and the call retried`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(MockResponse().setBody("""{"result": true, "error": null, "id": 2}""")) // web.connected
        server.enqueue(MockResponse().setBody("""{"result": null, "error": {"message": "Unknown method", "code": 2}, "id": 3}"""))
        server.enqueue(MockResponse().setBody("""{"result": false, "error": null, "id": 4}""")) // web.connected
        server.enqueue(MockResponse().setBody("""{"result": [["host1", "127.0.0.1", 58846, "Online"]], "error": null, "id": 5}"""))
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 6}""")) // web.connect
        server.enqueue(MockResponse().setBody(fixture("torrents-status.json")))

        val torrents = adapter.listTorrents()

        assertTrue(torrents.isNotEmpty())
        repeat(5) { server.takeRequest() }
        assertTrue(server.takeRequest().body.readUtf8().contains("\"web.connect\""))
        assertTrue(server.takeRequest().body.readUtf8().contains("core.get_torrents_status"))
    }

    @Test
    fun `daemon error maps to unexpected response`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(
            MockResponse().setBody("""{"result": null, "error": {"message": "Torrent not found", "code": 4}, "id": 2}""")
        )

        try {
            adapter.listTorrents()
            fail("Expected DaemonException.UnexpectedResponse")
        } catch (expected: DaemonException.UnexpectedResponse) {
            assertTrue(expected.message!!.contains("Torrent not found"))
        }
    }

    @Test
    fun `lists the label plugin's labels`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": ["movies", "tv"], "error": null, "id": 3}"""))

        assertEquals(listOf("movies", "tv"), adapter.listConfiguredLabels())
        server.takeRequest() // login
        server.takeRequest() // web.connected
        assertTrue(server.takeRequest().body.readUtf8().contains("\"method\":\"label.get_labels\""))
    }

    @Test
    fun `lists no labels when the label plugin is disabled`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(
            MockResponse().setBody("""{"result": null, "error": {"message": "Unknown method", "code": 2}, "id": 3}"""),
        )

        assertTrue(adapter.listConfiguredLabels().isEmpty())
    }

    @Test
    fun `remove tracker sets the list without it, keeping tiers`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(
            MockResponse().setBody(
                """{"result": {"trackers": [
                    {"url": "https://tracker.example.org/announce", "tier": 0},
                    {"url": "https://dead.example/announce", "tier": 1},
                    {"url": "udp://backup.tracker.net:80/announce", "tier": 2}
                ]}, "error": null, "id": 3}"""
            )
        )
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 4}"""))

        adapter.removeTracker("abcdef", Tracker(url = "https://dead.example/announce", status = TrackerStatus.ERROR))

        server.takeRequest() // login
        server.takeRequest() // web.connected
        server.takeRequest() // get_torrent_status
        val set = server.takeRequest().body.readUtf8()
        assertTrue(set.contains("\"method\":\"core.set_torrent_trackers\""))
        assertTrue(
            set.contains(
                """["abcdef",[{"url":"https://tracker.example.org/announce","tier":0},""" +
                    """{"url":"udp://backup.tracker.net:80/announce","tier":2}]]"""
            )
        )
    }

    @Test
    fun `speed limits are read in KiB per second, -1 meaning unlimited`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": 1024.0, "error": null, "id": 3}"""))
        server.enqueue(MockResponse().setBody("""{"result": -1, "error": null, "id": 4}"""))

        assertEquals(SpeedLimits(1_048_576, null), adapter.getSpeedLimits())
        server.takeRequest() // login
        server.takeRequest() // web.connected
        assertTrue(server.takeRequest().body.readUtf8().contains("\"core.get_config_value\",\"params\":[\"max_download_speed\"]"))
    }

    @Test
    fun `setting speed limits sends KiB per second to core-set_config, -1 for no limit`() = runTest {
        server.enqueue(loginOk())
        server.enqueue(connectedOk())
        server.enqueue(MockResponse().setBody("""{"result": null, "error": null, "id": 3}"""))

        adapter.setSpeedLimits(SpeedLimits(512 * 1024, null))

        server.takeRequest() // login
        server.takeRequest() // web.connected
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"method\":\"core.set_config\""))
        assertTrue(body.contains("\"max_download_speed\":512.0"))
        assertTrue(body.contains("\"max_upload_speed\":-1.0"))
    }
}
