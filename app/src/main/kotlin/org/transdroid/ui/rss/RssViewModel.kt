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
package org.transdroid.ui.rss

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.transdroid.AppContainer
import org.transdroid.appContainer
import org.transdroid.data.RssFeed
import org.transdroid.data.ServerProfile
import org.transdroid.protocol.rss.RssFilter
import org.transdroid.protocol.rss.RssItem
import org.transdroid.protocol.rss.filtered
import org.transdroid.ui.torrents.UiError
import org.transdroid.ui.torrents.toUiError

/** One feed item merged into the all-feeds timeline, tagged with the feed it came from. */
data class RssEntry(
    val feed: RssFeed,
    val item: RssItem,
    /** Published after [feed]'s last-viewed marker, from before this fetch updated it. */
    val isNew: Boolean,
) {
    /**
     * Stable enough to track "already added this session" without a real item id. Scoped to the
     * feed because the same torrent often shows up in several feeds (e.g. overlapping searches on
     * one site), and this doubles as the LazyColumn key, which must be unique.
     */
    val key: String
        get() = feed.id + "|" + (item.torrentUrl ?: item.link ?: item.title)
}

/**
 * Merges per-feed fetch results into one newest-first timeline. Null results are failed feeds
 * and are skipped. Repeated items within one feed are dropped, keeping the first, so every
 * [RssEntry.key] is unique - a duplicate key crashes the RSS list.
 */
internal fun mergeFeedEntries(perFeedResults: List<List<RssEntry>?>): List<RssEntry> =
    perFeedResults.filterNotNull().flatten()
        .distinctBy { it.key }
        .sortedByDescending { it.item.timestamp ?: Long.MIN_VALUE }

/**
 * The feed's new last-viewed marker after a fetch with [items]: their newest date, but only when
 * it moves [current] forward. Null means keep the marker. Feeds list oldest-first as often as
 * newest-first, so the first item's date isn't the newest.
 */
internal fun advancedMarker(items: List<RssItem>, current: Long?): Long? {
    val newest = items.mapNotNull { it.timestamp }.maxOrNull() ?: return null
    return newest.takeIf { current == null || it > current }
}

/** New means published after the marker as it was when this screen first fetched the feed. */
internal fun isNewItem(item: RssItem, sessionMarker: Long?): Boolean {
    val timestamp = item.timestamp ?: return false
    return sessionMarker != null && timestamp > sessionMarker
}

/** Whether [entry] can be picked in selection mode: it has a torrent link and isn't added yet. */
internal fun canSelect(entry: RssEntry, addedKeys: Set<String>): Boolean =
    entry.item.torrentUrl != null && entry.key !in addedKeys

/**
 * The torrents a bulk add sends to the server: one per distinct link, so the same torrent
 * selected under two feeds is only added once.
 */
internal fun bulkAddTargets(selected: List<RssEntry>, addedKeys: Set<String>): List<RssEntry> =
    selected.filter { canSelect(it, addedKeys) }.distinctBy { it.item.torrentUrl }

/**
 * Adds each target's torrent link with [add], one by one; one failing doesn't stop the others,
 * but is reported to [onError]. Returns the links that were added.
 */
internal suspend fun addEach(
    targets: List<RssEntry>,
    onError: (Exception) -> Unit = {},
    add: suspend (url: String) -> Unit,
): Set<String> {
    val added = mutableSetOf<String>()
    for (target in targets) {
        val url = target.item.torrentUrl ?: continue
        try {
            add(url)
            added += url
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Counted as failed by the caller: targets minus what was added
            onError(e)
        }
    }
    return added
}

/** The keys of every row showing one of [urls], so a torrent added from one feed shows as added under the others too. */
internal fun keysForUrls(entries: List<RssEntry>, urls: Set<String>): Set<String> =
    entries.filter { it.item.torrentUrl in urls }.mapTo(mutableSetOf()) { it.key }

/** How a bulk add went: [failed] of [total] torrents couldn't be added. */
data class RssBulkAddResult(val total: Int, val failed: Int)

data class RssUiState(
    val loading: Boolean = false,
    val entries: List<RssEntry> = emptyList(),
    val error: UiError? = null,
    /** Null means "all feeds". */
    val selectedFeedId: String? = null,
    val newOnly: Boolean = false,
    val lastUpdatedTimestamp: Long? = null,
    val addedKeys: Set<String> = emptySet(),
    val addedItemTitle: String? = null,
    val addError: UiError? = null,
    val activeProfile: ServerProfile? = null,
    /** Download locations previously used on the active server; see [org.transdroid.ui.components.AddTorrentOptionsSheet]. */
    val recentDownloadLocations: List<String> = emptyList(),
    /** Keys ([RssEntry.key]) picked in selection mode (long-press); empty when not selecting. */
    val selection: Set<String> = emptySet(),
    /** The outcome of the last bulk add, until the screen has shown it. */
    val bulkAddResult: RssBulkAddResult? = null,
    /** A bulk add is sending its torrents; rows turn "Added" one by one meanwhile. */
    val bulkAdding: Boolean = false,
) {
    val visibleEntries: List<RssEntry>
        get() = entries.filter { (selectedFeedId == null || it.feed.id == selectedFeedId) && (!newOnly || it.isNew) }

    val newCount: Int
        get() = visibleEntries.count { it.isNew }

    val selecting: Boolean
        get() = selection.isNotEmpty()

    /** The torrents "Download" will add: the selected rows, minus repeats of the same link. */
    val bulkTargets: List<RssEntry>
        get() = bulkAddTargets(visibleEntries.filter { it.key in selection }, addedKeys)

    /** Drops selected keys that are no longer visible, after a refresh or a filter change. */
    fun withPrunedSelection(): RssUiState {
        if (selection.isEmpty()) return this
        val visibleKeys = visibleEntries.mapTo(mutableSetOf()) { it.key }
        return copy(selection = selection intersect visibleKeys)
    }
}

@OptIn(ExperimentalCoroutinesApi::class) // flatMapLatest
class RssViewModel(private val container: AppContainer) : ViewModel() {

    val feeds: StateFlow<List<RssFeed>> = container.profilesRepository.feeds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _ui = MutableStateFlow(RssUiState())
    val ui: StateFlow<RssUiState> = _ui.asStateFlow()

    private var fetchJob: Job? = null

    /**
     * Each feed's last-viewed marker from before this visit's first fetch of it, keyed by feed id
     * and URL (a changed URL resets the marker). Refreshes compare against this, not the stored
     * marker that the first fetch already moved, so "new" items stay new until the screen is left.
     * This view model outlives the screen, so [startViewing] clears it on every visit.
     */
    private val sessionMarkers = mutableMapOf<String, Long?>()

    /** Call when the RSS screen is opened (not on rotation): new items are counted from here. */
    fun startViewing() {
        synchronized(sessionMarkers) { sessionMarkers.clear() }
    }

    init {
        viewModelScope.launch {
            container.activeProfile.collect { profile -> _ui.update { it.copy(activeProfile = profile) } }
        }
        viewModelScope.launch {
            container.activeProfile.flatMapLatest { profile ->
                profile?.let { container.settingsRepository.recentDownloadLocations(it.id) } ?: flowOf(emptyList())
            }.collect { locations -> _ui.update { it.copy(recentDownloadLocations = locations) } }
        }
    }

    fun setSelectedFeed(feedId: String?) {
        _ui.update { it.copy(selectedFeedId = feedId).withPrunedSelection() }
    }

    fun setNewOnly(newOnly: Boolean) {
        _ui.update { it.copy(newOnly = newOnly).withPrunedSelection() }
    }

    /** Long-press: starts selection mode with [entry] selected (or adds it). */
    fun startSelection(entry: RssEntry) {
        // Not while a bulk add runs: its rows aren't all marked as added yet, so they could be sent twice
        _ui.update { if (!it.bulkAdding && canSelect(entry, it.addedKeys)) it.copy(selection = it.selection + entry.key) else it }
    }

    /** A tap while selecting; deselecting the last item ends selection mode. */
    fun toggleSelected(entry: RssEntry) {
        _ui.update {
            when {
                entry.key in it.selection -> it.copy(selection = it.selection - entry.key)
                canSelect(entry, it.addedKeys) -> it.copy(selection = it.selection + entry.key)
                else -> it
            }
        }
    }

    /** Selects every item the current feed and "new only" filters show that can still be added. */
    fun selectAllVisible() {
        _ui.update { state ->
            state.copy(selection = state.selection + state.visibleEntries.filter { canSelect(it, state.addedKeys) }.map { it.key })
        }
    }

    fun clearSelection() {
        _ui.update { it.copy(selection = emptySet()) }
    }

    fun consumeBulkAddResult() {
        _ui.update { it.copy(bulkAddResult = null) }
    }

    /** Fetches every configured feed in parallel and merges their items into one timeline. */
    fun refresh() {
        fetchJob?.cancel()
        _ui.update { it.copy(loading = true, error = null) }
        fetchJob = viewModelScope.launch {
            // Read the repository directly rather than `feeds`: that stateIn StateFlow may not
            // have emitted yet right after navigating here, and after a while without collectors
            // (WhileSubscribed) it can still hold the feeds from before an edit in Settings, so
            // a changed URL or filter wouldn't apply until the next refresh.
            val configuredFeeds = container.profilesRepository.feeds.first()
            if (configuredFeeds.isEmpty()) {
                _ui.update { it.copy(entries = emptyList(), loading = false, error = null) }
                return@launch
            }
            val perFeedResults = coroutineScope {
                configuredFeeds.map { feed ->
                    async { fetchFeed(feed) }
                }.map { it.await() }
            }
            val entries = mergeFeedEntries(perFeedResults)
            _ui.update {
                it.copy(
                    loading = false,
                    entries = entries,
                    // Only surface an error if every feed failed - a partial fetch still has
                    // something useful to show, so a single broken feed shouldn't blank the screen.
                    error = if (entries.isEmpty() && perFeedResults.all { r -> r == null }) UiError.Unexpected() else null,
                    lastUpdatedTimestamp = System.currentTimeMillis() / 1000,
                ).withPrunedSelection()
            }
        }
    }

    /** Null on failure - the caller treats that feed as skipped rather than failing the whole refresh. */
    private suspend fun fetchFeed(feed: RssFeed): List<RssEntry>? {
        val markerKey = feed.id + "|" + feed.url
        return try {
            // Filtered before anything else, as in Transdroid 2, so hidden items don't count as new either
            val channel = container.rssFetcher.fetch(feed.url).filtered(RssFilter(feed.includeFilter, feed.excludeFilter))
            // Only remembered once the feed actually loaded, so a failed first fetch doesn't lose the marker
            val sessionMarker = synchronized(sessionMarkers) {
                if (markerKey !in sessionMarkers) sessionMarkers[markerKey] = feed.lastViewedTimestamp
                sessionMarkers[markerKey]
            }
            advancedMarker(channel.items, feed.lastViewedTimestamp)?.let { container.profilesRepository.markFeedViewed(feed.id, it) }
            channel.items.map { item -> RssEntry(feed = feed, item = item, isNew = isNewItem(item, sessionMarker)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Sends an item's torrent link to the active server. */
    fun addItem(entry: RssEntry, startPaused: Boolean = false, downloadLocation: String? = null) {
        val url = entry.item.torrentUrl ?: return
        viewModelScope.launch {
            val profile = container.activeProfile.first()
            if (profile == null) {
                _ui.update { it.copy(addError = UiError.Unexpected()) }
                return@launch
            }
            try {
                container.adapterFor(profile).addByUrl(url, startPaused, downloadLocation)
                if (!downloadLocation.isNullOrBlank()) {
                    container.settingsRepository.addRecentDownloadLocation(profile.id, downloadLocation.trim())
                }
                _ui.update {
                    it.copy(
                        addedKeys = it.addedKeys + keysForUrls(it.entries, setOf(url)),
                        addedItemTitle = entry.item.title,
                        addError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(addError = e.toUiError(profile.host), addedItemTitle = null) }
            }
        }
    }

    /**
     * Sends every selected item's torrent link to the active server, one by one, then ends
     * selection mode and reports how many were added. One failing doesn't stop the others.
     */
    fun addSelected(startPaused: Boolean = false, downloadLocation: String? = null) {
        if (_ui.value.bulkAdding) return
        val targets = _ui.value.bulkTargets
        _ui.update { it.copy(selection = emptySet(), bulkAdding = targets.isNotEmpty()) }
        if (targets.isEmpty()) return
        // viewModelScope outlives the RSS screen (the view model belongs to the activity), so
        // leaving the screen mid-way doesn't stop the remaining adds
        viewModelScope.launch {
            try {
                val profile = container.activeProfile.first()
                if (profile == null) {
                    _ui.update { it.copy(addError = UiError.Unexpected()) }
                    return@launch
                }
                try {
                    val adapter = container.adapterFor(profile)
                    // toUiError writes the failure to the error log, with the host but not the
                    // torrent link (feed links can carry a passkey)
                    val addedUrls = addEach(targets, onError = { e -> e.toUiError(profile.host) }) { url ->
                        adapter.addByUrl(url, startPaused, downloadLocation)
                        _ui.update { it.copy(addedKeys = it.addedKeys + keysForUrls(it.entries, setOf(url))) }
                    }
                    _ui.update {
                        it.copy(bulkAddResult = RssBulkAddResult(total = targets.size, failed = targets.size - addedUrls.size))
                    }
                    if (addedUrls.isNotEmpty() && !downloadLocation.isNullOrBlank()) {
                        container.settingsRepository.addRecentDownloadLocation(profile.id, downloadLocation.trim())
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // No adapter for this server (bad settings), or saving the recent location failed
                    _ui.update { it.copy(addError = e.toUiError(profile.host)) }
                }
            } finally {
                _ui.update { it.copy(bulkAdding = false) }
            }
        }
    }

    fun clearAddResult() {
        _ui.update { it.copy(addedItemTitle = null, addError = null) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { RssViewModel(checkNotNull(this[APPLICATION_KEY]).appContainer) }
        }
    }
}
