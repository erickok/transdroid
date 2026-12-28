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
package org.transdroid.data

import kotlinx.serialization.Serializable
import org.transdroid.protocol.DaemonConfig
import org.transdroid.protocol.DaemonType
import org.transdroid.protocol.rss.RssFilter

/**
 * One configured server connection. Persisted encrypted (see [ServerProfilesRepository]);
 * [extras] leaves room for adapter-specific settings without schema migrations.
 */
@Serializable
data class ServerProfile(
    val id: String,
    val name: String,
    val type: DaemonType,
    val host: String,
    val port: Int,
    val useSsl: Boolean = false,
    val path: String = "",
    val username: String = "",
    val password: String = "",
    /** Stateless Bearer-token alternative to [username]/[password]; see [DaemonConfig.apiKey]. */
    val apiKey: String = "",
    /** SHA-256 (lowercase hex) of an explicitly trusted self-signed certificate, or empty. */
    val pinnedCertSha256: String = "",
    /**
     * Android KeyChain alias of the client certificate to present (mTLS), or empty. The key itself
     * stays in the system's credential store.
     */
    val clientCertAlias: String = "",
    /** Extra HTTP headers, one "Name: Value" per line (e.g. Cloudflare Access tokens). */
    val customHeaders: String = "",
    /**
     * Local-network connection override: while the device is on Wi-Fi network
     * one of [localNetworkSsids], connect using [localHost]/[localPort]/etc. instead - e.g. a seedbox
     * that's also reachable directly over the LAN, bypassing its public reverse proxy. See
     * [toDaemonConfig].
     */
    val localNetworkEnabled: Boolean = false,
    /** Wi-Fi SSIDs that should use the local override. */
    val localNetworkSsids: List<String> = emptyList(),
    /**
     * Kept to read profiles saved by alpha builds that supported a single SSID. New profiles
     * store their networks in [localNetworkSsids].
     */
    val localNetworkSsid: String = "",
    val localHost: String = "",
    val localPort: Int = 0,
    val localUseSsl: Boolean = false,
    val localPath: String = "",
    /** Blank falls back to [username]. */
    val localUsername: String = "",
    /** Blank falls back to [password]. */
    val localPassword: String = "",
    val extras: Map<String, String> = emptyMap(),
) {
    val displayName: String
        get() = name.ifBlank { host }

    /**
     * [connectedSsid] is the device's current Wi-Fi SSID, or null when not on Wi-Fi or unknown
     * (e.g. location permission not granted). The local override only applies when it matches
     * one of [localNetworkSsids]. [localNetworkSsid] is also accepted for profiles persisted by
     * earlier alpha builds.
     */
    fun toDaemonConfig(connectedSsid: String? = null): DaemonConfig {
        val matchingSsids = (localNetworkSsids + localNetworkSsid)
            .map(String::trim)
            .filter(String::isNotBlank)
        val useLocal = localNetworkEnabled && localHost.isNotBlank() && connectedSsid in matchingSsids
        return DaemonConfig(
            type = type,
            host = if (useLocal) localHost else host,
            port = if (useLocal) localPort else port,
            useSsl = if (useLocal) localUseSsl else useSsl,
            path = (if (useLocal) localPath else path).takeIf { it.isNotBlank() },
            username = (if (useLocal) localUsername.ifBlank { username } else username).takeIf { it.isNotBlank() },
            password = (if (useLocal) localPassword.ifBlank { password } else password).takeIf { it.isNotBlank() },
            apiKey = apiKey.takeIf { it.isNotBlank() },
            pinnedCertSha256 = pinnedCertSha256.takeIf { it.isNotBlank() },
            customHeaders = parseHeaders(customHeaders),
        )
    }

    private fun parseHeaders(raw: String): Map<String, String> = raw.lines()
        .mapNotNull { line ->
            val separator = line.indexOf(':')
            if (separator <= 0) return@mapNotNull null
            val name = line.substring(0, separator).trim()
            val value = line.substring(separator + 1).trim()
            if (name.isEmpty() || value.isEmpty()) null else name to value
        }
        .toMap()
}

/**
 * One RSS feed subscription. Stored encrypted because private feed URLs commonly embed
 * per-user passkeys.
 */
@Serializable
data class RssFeed(
    val id: String,
    val name: String,
    val url: String,
    /** Publication time (unix seconds) of the newest item the user has seen. */
    val lastViewedTimestamp: Long? = null,
    /** Only items whose title contains one of these |-separated words are shown; blank shows all. See [RssFilter]. */
    val includeFilter: String = "",
    /** Items whose title contains one of these |-separated words are hidden. */
    val excludeFilter: String = "",
) {
    val displayName: String
        get() = name.ifBlank { host }

    /** Private tracker feed URLs carry the user's passkey, so only the host is shown; see [displayHost]. */
    val host: String
        get() = displayHost(url)

    /** Whether the filters hide anything; matches how [RssFilter] applies them. */
    val hasFilters: Boolean
        get() = !RssFilter(includeFilter, excludeFilter).isEmpty

    /**
     * This feed with edited settings. A new [url] is a different feed, so its last-viewed marker
     * is dropped rather than carried over and comparing against another feed's items.
     */
    fun edited(name: String, url: String, includeFilter: String, excludeFilter: String): RssFeed = copy(
        name = name,
        url = url,
        includeFilter = includeFilter,
        excludeFilter = excludeFilter,
        lastViewedTimestamp = if (url == this.url) lastViewedTimestamp else null,
    )
}

/**
 * One configured Torznab search endpoint (Jackett/Prowlarr). Stored encrypted (API key).
 * [username]/[password] are optional HTTP Basic Auth credentials for endpoints that sit behind
 * their own reverse-proxy login (e.g. a seedbox's member area) in front of the indexer itself.
 */
@Serializable
data class SearchProviderConfig(
    val id: String,
    val name: String,
    val url: String,
    val apiKey: String = "",
    val username: String = "",
    val password: String = "",
) {
    val displayName: String
        get() = name.ifBlank { host }

    /** A pasted URL may hold an API key or passkey, so only the host is shown; see [displayHost]. */
    val host: String
        get() = displayHost(url)
}

/**
 * Just the host (and port) of [url], for showing on screen: no path, query or login before the
 * host, which is where passkeys and API keys sit in feed and indexer URLs.
 */
internal fun displayHost(url: String): String =
    url.trim().substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')

/** Root object stored in the encrypted profiles DataStore. */
@Serializable
data class ProfilesData(
    val profiles: List<ServerProfile> = emptyList(),
    val feeds: List<RssFeed> = emptyList(),
    val searchProviders: List<SearchProviderConfig> = emptyList(),
)
