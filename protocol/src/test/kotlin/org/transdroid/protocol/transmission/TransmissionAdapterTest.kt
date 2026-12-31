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
package org.transdroid.protocol.transmission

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

class TransmissionAdapterTest {

    private lateinit var server: MockWebServer
    private lateinit var adapter: TransmissionAdapter

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        adapter = TransmissionAdapter(
            DaemonConfig(
                type = DaemonType.TRANSMISSION,
                host = server.hostName,
                port = server.port,
                username = "user",
                password = "secret",
            ),
            OkHttpClient(),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/transmission/$name")) { "Missing fixture $name" }
            .bufferedReader().readText()

    @Test
    fun `web ui addresses resolve to the rpc endpoint`() {
        assertEquals("/transmission/rpc", TransmissionAdapter.rpcPath(null))
        assertEquals("/transmission/rpc", TransmissionAdapter.rpcPath(""))
        assertEquals("/transmission/rpc", TransmissionAdapter.rpcPath("/"))
        assertEquals("/transmission/rpc", TransmissionAdapter.rpcPath("/transmission/web/"))
        assertEquals("/transmission/rpc", TransmissionAdapter.rpcPath("/transmission/web/index.html"))
        assertEquals("/transmission/rpc", TransmissionAdapter.rpcPath("/transmission/web"))
        assertEquals("/transmission/rpc", TransmissionAdapter.rpcPath("/transmission/"))
        assertEquals("/transmission/rpc", TransmissionAdapter.rpcPath("transmission/rpc"))
        assertEquals("reverse proxy prefix is kept", "/seedbox/transmission/rpc", TransmissionAdapter.rpcPath("/seedbox/transmission/web/"))
        assertEquals("rpc-url of / serves the web ui at /web", "/rpc", TransmissionAdapter.rpcPath("/web/"))
        assertEquals("a custom rpc endpoint is used as-is", "/custom/endpoint/", TransmissionAdapter.rpcPath("/custom/endpoint/"))
    }

    @Test
    fun `a web ui url as the configured path still talks to the rpc endpoint`() = runTest {
        val webUiAdapter = TransmissionAdapter(
            DaemonConfig(type = DaemonType.TRANSMISSION, host = server.hostName, port = server.port, path = "/transmission/web/"),
            OkHttpClient(),
        )
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{"version":"4.0.6"}}"""))

        webUiAdapter.testConnection()

        assertEquals("/transmission/rpc", server.takeRequest().path)
    }

    @Test
    fun `session id handshake retries once after 409`() = runTest {
        server.enqueue(MockResponse().setResponseCode(409).setHeader("X-Transmission-Session-Id", "abc123"))
        server.enqueue(
            MockResponse().setBody("""{"result":"success","arguments":{"version":"4.0.5","rpc-version":"17"}}""")
        )

        val version = adapter.testConnection()

        assertEquals("Transmission 4.0.5 (RPC v17)", version)
        val first = server.takeRequest()
        assertNull(first.getHeader("X-Transmission-Session-Id"))
        val second = server.takeRequest()
        assertEquals("abc123", second.getHeader("X-Transmission-Session-Id"))
        assertTrue(second.getHeader("Authorization")!!.startsWith("Basic "))
    }

    @Test
    fun `list torrents parses and normalizes fixture`() = runTest {
        server.enqueue(MockResponse().setBody(fixture("torrent-get.json")))

        val torrents = adapter.listTorrents()

        assertEquals(5, torrents.size)
        val downloading = torrents[0]
        assertEquals("1", downloading.id)
        assertEquals("ubuntu-24.04.2-desktop-amd64.iso", downloading.name)
        assertEquals(TorrentStatus.DOWNLOADING, downloading.status)
        assertEquals(0.4266f, downloading.progress, 0.0001f)
        assertEquals(1250000L, downloading.downloadRate)
        assertEquals(1220L, downloading.etaSeconds)
        assertEquals(34, downloading.peersConnected)
        assertEquals("peersSendingToUs maps to seeders", 12, downloading.seedersConnected)
        assertEquals("peersGettingFromUs maps to leechers", 22, downloading.leechersConnected)
        assertEquals(listOf("isos"), downloading.labels)
        assertEquals(
            "duplicate announce hosts must be deduplicated",
            listOf("tracker.example.org", "backup.tracker.net"),
            downloading.trackers,
        )

        assertEquals("sizeWhenDone is the wanted size", 6114656256L, downloading.sizeBytes)
        assertEquals("haveValid + haveUnchecked", 2608512724L, downloading.downloadedBytes)

        val seeding = torrents[1]
        assertEquals("a tracker warning (error 2) leaves a working torrent seeding", TorrentStatus.SEEDING, seeding.status)
        assertEquals("the warning text is still shown", "Tracker announce timed out", seeding.error)
        assertNull("eta -1 must normalize to null", seeding.etaSeconds)
        assertEquals(2.0f, seeding.ratio, 0.0001f)
        assertTrue(seeding.isFinished)
        assertEquals(1753450000L, seeding.completedTimestamp)
        assertNull("doneDate 0 means not finished", downloading.completedTimestamp)
        assertEquals("no trackers field in the fixture must normalize to empty", emptyList<String>(), seeding.trackers)

        val paused = torrents[2]
        assertEquals(TorrentStatus.PAUSED, paused.status)
        assertEquals("negative ratio must clamp to 0", 0f, paused.ratio, 0.0001f)

        val errored = torrents[3]
        assertEquals(TorrentStatus.ERROR, errored.status)
        assertEquals("Unregistered torrent", errored.error)

        // A magnet still fetching its metadata reports the fetch progress, not 0%
        val magnet = torrents[4]
        assertEquals(0.822f, magnet.metadataProgress!!, 0.001f)
        assertEquals(0.822f, magnet.displayProgress, 0.001f)
        assertNull("resolved torrents must not report metadata progress", downloading.metadataProgress)
    }

    @Test
    fun `list files maps priorities and unwanted flag`() = runTest {
        server.enqueue(MockResponse().setBody(fixture("torrent-get-files.json")))

        val files = adapter.listFiles("1")

        assertEquals(3, files.size)
        assertEquals(FilePriority.HIGH, files[0].priority)
        assertEquals(1f, files[0].progress, 0.0001f)
        assertEquals(FilePriority.NORMAL, files[1].priority)
        assertEquals(0.25f, files[1].progress, 0.0001f)
        assertEquals(FilePriority.OFF, files[2].priority)
    }

    @Test
    fun `list trackers maps announce state and scrape counts`() = runTest {
        server.enqueue(MockResponse().setBody(fixture("torrent-get-trackers.json")))

        val trackers = adapter.listTrackers("1")

        assertEquals(3, trackers.size)
        val working = trackers[0]
        assertEquals("https://tracker.example.org/announce", working.url)
        assertEquals(TrackerStatus.WORKING, working.status)
        assertEquals(6, working.seeders)
        assertEquals(40, working.leechers)

        val errored = trackers[1]
        assertEquals(TrackerStatus.ERROR, errored.status)
        assertEquals("Unregistered torrent", errored.message)
        assertNull("scrape count -1 must normalize to null", errored.seeders)

        val notYetAnnounced = trackers[2]
        assertEquals("never announced reads as idle, not error", TrackerStatus.IDLE, notYetAnnounced.status)
    }

    @Test
    fun `list peers maps rates and progress, no country available`() = runTest {
        server.enqueue(MockResponse().setBody(fixture("torrent-get-peers.json")))

        val peers = adapter.listPeers("1")

        assertEquals(2, peers.size)
        val first = peers[0]
        assertEquals("203.0.113.5", first.ip)
        assertEquals("qBittorrent 4.6.0", first.clientName)
        assertEquals(0.75f, first.progress, 0.0001f)
        assertEquals(125000L, first.downloadRate)
        assertEquals(4000L, first.uploadRate)
        assertEquals(51413, first.port)
        assertNull("Transmission's RPC has no peer geolocation field", first.countryCode)
        assertNull(first.countryName)
        assertEquals(true, first.encrypted)

        val second = peers[1]
        assertNull("blank clientName must normalize to null", second.clientName)
        assertEquals(1f, second.progress, 0.0001f)
        assertEquals(false, second.encrypted)
    }

    @Test
    fun `force start sends torrent-start-now`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.forceStart("42")

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"method\":\"torrent-start-now\""))
        assertTrue(body.contains("\"ids\":[42]"))
    }

    @Test
    fun `add by url sends torrent-add with filename`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.addByUrl("magnet:?xt=urn:btih:abcdef")

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"method\":\"torrent-add\""))
        assertTrue(body.contains("magnet:?xt=urn:btih:abcdef"))
        assertTrue("not paused unless requested", !body.contains("\"paused\""))
    }

    @Test
    fun `add paused sends the paused flag`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.addByUrl("magnet:?xt=urn:btih:abcdef", startPaused = true)

        assertTrue(server.takeRequest().body.readUtf8().contains("\"paused\":true"))
    }

    @Test
    fun `add with a download location sends download-dir`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.addByUrl("magnet:?xt=urn:btih:abcdef", downloadLocation = "/downloads/movies")

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"download-dir\":\"/downloads/movies\""))
    }

    @Test
    fun `add with a label sets it on the returned id`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"result":"success","arguments":{"torrent-added":{"id":42,"name":"x","hashString":"abc"}}}"""
            )
        )
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.addByUrl("magnet:?xt=urn:btih:abcdef", label = "film")

        assertTrue(!server.takeRequest().body.readUtf8().contains("labels"))
        val set = server.takeRequest().body.readUtf8()
        assertTrue(set.contains("\"method\":\"torrent-set\""))
        assertTrue(set.contains("\"ids\":[42]"))
        assertTrue(set.contains("\"labels\":[\"film\"]"))
    }

    @Test
    fun `add whose label call fails still reports that the torrent was added`() = runTest {
        server.enqueue(
            MockResponse().setBody("""{"result":"success","arguments":{"torrent-added":{"id":42}}}""")
        )
        server.enqueue(MockResponse().setBody("""{"result":"invalid argument","arguments":{}}"""))

        try {
            adapter.addByUrl("magnet:?xt=urn:btih:abcdef", label = "film")
            fail("Expected LabelNotSet")
        } catch (e: DaemonException.LabelNotSet) {
            assertTrue(e.message!!.startsWith("Torrent added"))
        }
    }

    @Test
    fun `add without a download location omits download-dir`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.addByUrl("magnet:?xt=urn:btih:abcdef")

        assertTrue(!server.takeRequest().body.readUtf8().contains("download-dir"))
    }

    @Test
    fun `html login portal answer produces a diagnosable error`() = runTest {
        server.enqueue(MockResponse().setBody("<html><body>Cloudflare Access login</body></html>"))

        try {
            adapter.listTorrents()
            fail("Expected DaemonException.UnexpectedResponse")
        } catch (expected: DaemonException.UnexpectedResponse) {
            assertTrue(expected.message!!.contains("web page"))
        }
    }

    @Test
    fun `remove with data sends delete-local-data`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.remove("7", deleteData = true)

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"method\":\"torrent-remove\""))
        assertTrue(body.contains("\"ids\":[7]"))
        assertTrue(body.contains("\"delete-local-data\":true"))
    }

    @Test
    fun `check data sends torrent-verify with ids`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.checkData("7")

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"method\":\"torrent-verify\""))
        assertTrue(body.contains("\"ids\":[7]"))
    }

    @Test
    fun `set download location sends torrent-set-location with move true`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.setDownloadLocation("7", "/downloads/new")

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"method\":\"torrent-set-location\""))
        assertTrue(body.contains("\"ids\":[7]"))
        assertTrue(body.contains("\"location\":\"/downloads/new\""))
        assertTrue(body.contains("\"move\":true"))
    }

    @Test
    fun `403 is explained as an rpc-whitelist rejection, not a bad password`() = runTest {
        server.enqueue(MockResponse().setResponseCode(403).setBody("<p>Unauthorized IP Address.</p>"))

        try {
            adapter.listTorrents()
            fail("Expected DaemonException.Authentication")
        } catch (expected: DaemonException.Authentication) {
            assertTrue(expected.message!!.contains("rpc-whitelist"))
        }
    }

    @Test
    fun `403 from the anti brute force lockout is not blamed on the whitelist`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(403)
                .setBody("<p>Too many unsuccessful login attempts. Please restart transmission-daemon.</p>")
        )

        try {
            adapter.listTorrents()
            fail("Expected DaemonException.Authentication")
        } catch (expected: DaemonException.Authentication) {
            assertTrue(expected.message!!.contains("too many failed attempts"))
        }
    }

    @Test
    fun `basic auth encodes a non-ASCII password as UTF-8`() = runTest {
        val utf8Adapter = TransmissionAdapter(
            DaemonConfig(
                type = DaemonType.TRANSMISSION,
                host = server.hostName,
                port = server.port,
                username = "user",
                password = "pässwörd",
            ),
            OkHttpClient(),
        )
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{"version":"4.0.5"}}"""))

        utf8Adapter.testConnection()

        val expected = "Basic " + java.util.Base64.getEncoder()
            .encodeToString("user:pässwörd".toByteArray(Charsets.UTF_8))
        assertEquals(expected, server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `401 maps to authentication error`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))

        try {
            adapter.listTorrents()
            fail("Expected DaemonException.Authentication")
        } catch (expected: DaemonException.Authentication) {
        }
    }

    @Test
    fun `rpc-level failure maps to unexpected response`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"invalid or corrupt torrent file","arguments":{}}"""))

        try {
            adapter.addByUrl("http://example.com/not-a-torrent")
            fail("Expected DaemonException.UnexpectedResponse")
        } catch (expected: DaemonException.UnexpectedResponse) {
            assertTrue(expected.message!!.contains("invalid or corrupt torrent file"))
        }
    }

    @Test
    fun `set label sends a single-element labels array`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.setLabel("7", "Movies")

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"method\":\"torrent-set\""))
        assertTrue(body.contains("\"ids\":[7]"))
        assertTrue(body.contains("\"labels\":[\"Movies\"]"))
    }

    @Test
    fun `set label with a blank string sends an empty labels array`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.setLabel("7", "")

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"labels\":[]"))
    }

    @Test
    fun `reads alt speed enabled from session-get`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{"alt-speed-enabled":true}}"""))

        val enabled = adapter.isAltSpeedLimitsEnabled()

        assertTrue(enabled)
        assertTrue(server.takeRequest().body.readUtf8().contains("\"method\":\"session-get\""))
    }

    @Test
    fun `setting alt speed limits sends session-set directly`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.setAltSpeedLimitsEnabled(true)

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"method\":\"session-set\""))
        assertTrue(body.contains("\"alt-speed-enabled\":true"))
    }

    @Test
    fun `remove tracker sends its id in trackerRemove`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.removeTracker("7", Tracker(url = "https://dead.example/announce", status = TrackerStatus.ERROR, id = 2))

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"method\":\"torrent-set\""))
        assertTrue(body.contains("\"ids\":[7]"))
        assertTrue(body.contains("\"trackerRemove\":[2]"))
    }

    @Test
    fun `speed limits are read in the server's kB unit, disabled meaning unlimited`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"result":"success","arguments":{"speed-limit-down":500,"speed-limit-down-enabled":true,""" +
                    """"speed-limit-up":100,"speed-limit-up-enabled":false,"units":{"speed-bytes":1000}}}""",
            ),
        )

        assertEquals(SpeedLimits(500_000, null), adapter.getSpeedLimits())
    }

    @Test
    fun `setting speed limits converts bytes to kB and disables a null limit`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{"units":{"speed-bytes":1000}}}"""))
        server.enqueue(MockResponse().setBody("""{"result":"success","arguments":{}}"""))

        adapter.setSpeedLimits(SpeedLimits(1_000_000, null))

        server.takeRequest() // session-get, for the unit
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"method\":\"session-set\""))
        assertTrue(body.contains("\"speed-limit-down-enabled\":true"))
        assertTrue(body.contains("\"speed-limit-down\":1000"))
        assertTrue(body.contains("\"speed-limit-up-enabled\":false"))
    }
}
