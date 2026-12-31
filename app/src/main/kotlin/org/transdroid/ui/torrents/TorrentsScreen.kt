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

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.FilterAltOff
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.North
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.South
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.transdroid.R
import org.transdroid.data.ServerProfile
import org.transdroid.protocol.DaemonType
import org.transdroid.protocol.Torrent
import org.transdroid.protocol.TorrentStatus
import org.transdroid.ui.components.EmptyState
import org.transdroid.ui.components.IconTooltip
import org.transdroid.ui.components.LabelPill
import org.transdroid.ui.components.SelectionCheck
import org.transdroid.ui.components.SelectionTopBar
import org.transdroid.ui.components.SortDirectionIcon
import org.transdroid.ui.components.TorrentProgressIndicator
import org.transdroid.ui.message
import org.transdroid.ui.statusLabel
import org.transdroid.ui.theme.accentColor
import org.transdroid.ui.theme.trackColor
import org.transdroid.util.formatBytes
import org.transdroid.util.formatEta
import org.transdroid.util.formatRatio
import org.transdroid.util.formatShortDateTime
import org.transdroid.util.formatSpeed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentsScreen(
    viewModel: TorrentsViewModel,
    useTwoPane: Boolean,
    onOpenDetails: (String) -> Unit,
    onAddTorrent: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddServer: () -> Unit,
    onOpenRss: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val rssAvailable = booleanResource(R.bool.rss_available)
    val searchAvailable = booleanResource(R.bool.search_available)
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Selection mode: Back ends it, and each bulk action reports back in a snackbar
    BackHandler(enabled = ui.selecting) { viewModel.clearSelection() }
    val bulkMessage = ui.bulkResult?.message()
    LaunchedEffect(ui.bulkResult) {
        if (bulkMessage != null) {
            // Shown from the screen's scope: consuming the result restarts this effect
            scope.launch { snackbarHostState.showSnackbar(bulkMessage) }
            viewModel.consumeBulkResult()
        }
    }
    var bulkDialog by rememberSaveable { mutableStateOf<BulkAction?>(null) }
    val selectionActions = SelectionActions(
        canStart = ui.selectionCanStart,
        canPause = ui.selectionCanPause,
        onStart = { viewModel.startSelected() },
        onPause = { viewModel.pauseSelected() },
        onCheck = { viewModel.checkSelected() },
        onLabel = { bulkDialog = BulkAction.LABEL },
        onMove = { bulkDialog = BulkAction.MOVE },
        onRemove = { bulkDialog = BulkAction.REMOVE },
    )
    val chosen = ui.selectedTorrents
    if (chosen.isEmpty()) bulkDialog = null
    when (bulkDialog) {
        BulkAction.LABEL -> {
            val labels = chosen.map { it.labels.firstOrNull() }.distinct()
            LaunchedEffect(Unit) { viewModel.loadConfiguredLabels() }
            SetLabelSheet(
                torrentName = chosen.first().name,
                currentLabel = labels.singleOrNull(),
                mixedLabels = labels.size > 1,
                availableLabels = ui.pickerLabels,
                countForLabel = ui::countForLabel,
                onSetLabel = { label -> viewModel.setLabelSelected(label); bulkDialog = null },
                onDismiss = { bulkDialog = null },
                subtitle = if (chosen.size > 1) stringResource(R.string.selection_subtitle, chosen.size) else null,
            )
        }
        BulkAction.MOVE -> SetLocationSheet(
            torrentName = chosen.first().name,
            currentLocation = chosen.map { it.downloadDir.orEmpty() }.distinct().singleOrNull().orEmpty(),
            isRtorrent = ui.activeProfile?.type == DaemonType.RTORRENT,
            recentLocations = ui.recentDownloadLocations,
            onSetLocation = { location -> viewModel.setLocationSelected(location); bulkDialog = null },
            onDismiss = { bulkDialog = null },
            subtitle = if (chosen.size > 1) stringResource(R.string.selection_subtitle, chosen.size) else null,
        )
        BulkAction.REMOVE -> RemoveTorrentsDialog(
            torrents = chosen,
            onDismiss = { bulkDialog = null },
            onConfirm = { alsoDeleteData -> viewModel.removeSelected(alsoDeleteData); bulkDialog = null },
        )
        else -> {}
    }
    val scrollToTop: () -> Unit = { scope.launch { listState.animateScrollToItem(0) } }

    var showSpeedLimits by rememberSaveable { mutableStateOf(false) }
    val openSpeedLimits: (() -> Unit)? = if (ui.speedLimitsSupported) {
        { viewModel.loadSpeedLimits(); showSpeedLimits = true }
    } else {
        null
    }
    // Loading failed (the error banner says why), or the server lost support
    if (showSpeedLimits && ((!ui.speedLimitsLoading && ui.speedLimits == null) || !ui.speedLimitsSupported)) showSpeedLimits = false
    if (showSpeedLimits) {
        SpeedLimitsDialog(
            limits = ui.speedLimits,
            serverName = ui.activeProfile?.displayName,
            onDismiss = { showSpeedLimits = false },
            onConfirm = { viewModel.setSpeedLimits(it); showSpeedLimits = false },
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)) {
                FilterDrawerContent(
                    ui = ui,
                    onSwitchProfile = {
                        viewModel.switchProfile(it)
                        scope.launch { drawerState.close() }
                    },
                    onSetFilter = {
                        viewModel.setFilter(it)
                        scope.launch { drawerState.close() }
                    },
                    onToggleLabel = { viewModel.toggleLabelFilter(it) },
                    onToggleTracker = { viewModel.toggleTrackerFilter(it) },
                    onSetNameQuery = { viewModel.setNameQuery(it) },
                    onOpenSettings = {
                        scope.launch { drawerState.close() }
                        onOpenSettings()
                    },
                )
            }
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (ui.selecting) {
                    SelectionTopBar(
                        count = ui.selection.size,
                        onClose = { viewModel.clearSelection() },
                        onSelectAll = { viewModel.selectAllVisible() },
                        showDivider = useTwoPane,
                    )
                } else if (useTwoPane && ui.activeProfile != null) {
                    TabletTopBar(
                        ui = ui,
                        searchAvailable = searchAvailable,
                        rssAvailable = rssAvailable,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenSearch = onOpenSearch,
                        onOpenRss = onOpenRss,
                        onRefresh = { viewModel.refresh() },
                        onSortSelect = { viewModel.setSort(it); scrollToTop() },
                        onTitleClick = scrollToTop,
                        onSwitchProfile = { viewModel.switchProfile(it) },
                        onToggleAltSpeed = { viewModel.toggleAltSpeed() },
                        onOpenSpeedLimits = openSpeedLimits,
                    )
                } else {
                    TopAppBar(
                        navigationIcon = {
                            IconTooltip(stringResource(R.string.drawer_open)) {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Rounded.Menu, contentDescription = stringResource(R.string.drawer_open))
                                }
                            }
                        },
                        title = {
                            Column(
                                modifier = Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = scrollToTop,
                                ),
                            ) {
                                Text(stringResource(R.string.torrents_title))
                                ui.activeProfile?.let {
                                    Spacer(Modifier.height(7.dp))
                                    ServerChip(
                                        activeProfile = it,
                                        allProfiles = ui.allProfiles,
                                        onSwitchProfile = { id -> viewModel.switchProfile(id) },
                                    )
                                }
                            }
                        },
                        actions = {
                            if (searchAvailable) {
                                IconTooltip(stringResource(R.string.search_title)) {
                                    IconButton(onClick = onOpenSearch) {
                                        Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.search_title))
                                    }
                                }
                            }
                            if (rssAvailable) {
                                IconTooltip(stringResource(R.string.rss_title)) {
                                    IconButton(onClick = onOpenRss) {
                                        Icon(Icons.Rounded.RssFeed, contentDescription = stringResource(R.string.rss_title))
                                    }
                                }
                            }
                        },
                    )
                }
            },
        ) { padding ->
            // Drawn edge to edge under the navigation bar; what floats or ends at the bottom
            // keeps clear of it with this inset instead
            val bottomInset = padding.calculateBottomPadding()
            Box(Modifier.paddingExceptBottom(padding).fillMaxSize()) {
                when {
                    !ui.profilesLoaded -> {
                        CircularProgressIndicator(Modifier.align(Alignment.Center))
                    }
                    ui.activeProfile == null -> {
                        WelcomeContent(onAddServer = onAddServer, modifier = Modifier.align(Alignment.Center))
                    }
                    useTwoPane -> {
                        Row(Modifier.fillMaxSize()) {
                            Box(Modifier.width(392.dp)) {
                                TorrentListContent(
                                    ui = ui,
                                    viewModel = viewModel,
                                    onOpenDetails = onOpenDetails,
                                    onAddTorrent = onAddTorrent,
                                    searchAvailable = searchAvailable,
                                    rssAvailable = rssAvailable,
                                    onOpenSearch = onOpenSearch,
                                    onOpenRss = onOpenRss,
                                    listState = listState,
                                    scrollToTop = scrollToTop,
                                    showToolbar = false,
                                    showFilterChips = true,
                                    bottomInset = bottomInset,
                                    selectionActions = selectionActions,
                                )
                            }
                            VerticalDivider()
                            Box(Modifier.weight(1f)) {
                                val selected = ui.selectedTorrent
                                if (ui.selecting) {
                                    SelectionSummaryPane(ui.selectedTorrents, selectionActions)
                                } else if (selected != null) {
                                    TorrentDetailsContent(viewModel = viewModel, torrent = selected, bottomInset = bottomInset)
                                } else {
                                    EmptyState(
                                        icon = Icons.Rounded.TouchApp,
                                        title = stringResource(R.string.torrents_select_title),
                                        message = stringResource(R.string.torrents_select_prompt),
                                        modifier = Modifier.fillMaxSize().wrapContentSize(),
                                    )
                                }
                            }
                        }
                    }
                    else -> TorrentListContent(
                        ui = ui,
                        viewModel = viewModel,
                        onOpenDetails = onOpenDetails,
                        onAddTorrent = onAddTorrent,
                        searchAvailable = searchAvailable,
                        rssAvailable = rssAvailable,
                        onOpenSearch = onOpenSearch,
                        onOpenRss = onOpenRss,
                        listState = listState,
                        scrollToTop = scrollToTop,
                        bottomInset = bottomInset,
                        selectionActions = selectionActions,
                        onOpenSpeedLimits = openSpeedLimits,
                    )
                }
            }
        }
    }
}

@Composable
private fun TabletTopBar(
    ui: TorrentsUiState,
    searchAvailable: Boolean,
    rssAvailable: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenRss: () -> Unit,
    onRefresh: () -> Unit,
    onSortSelect: (TorrentSort) -> Unit,
    onTitleClick: () -> Unit,
    onSwitchProfile: (String) -> Unit,
    onToggleAltSpeed: () -> Unit,
    onOpenSpeedLimits: (() -> Unit)?,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        // Unlike TopAppBar (used on the phone layout), this is a plain Surface/Row, so it
        // doesn't get TopAppBar's automatic status bar inset padding - apply it explicitly.
        Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            Row(
                Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTooltip(stringResource(R.string.drawer_open)) {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Rounded.Menu, contentDescription = stringResource(R.string.drawer_open))
                    }
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(R.string.torrents_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTitleClick,
                    ),
                )
                ui.activeProfile?.let {
                    Spacer(Modifier.width(10.dp))
                    ServerChip(
                        activeProfile = it,
                        allProfiles = ui.allProfiles,
                        onSwitchProfile = onSwitchProfile,
                    )
                }
                Spacer(Modifier.weight(1f))
                SpeedStatsButton(onClick = onOpenSpeedLimits) {
                    TabletStat(
                        icon = Icons.Rounded.ArrowDownward,
                        value = formatSpeed(ui.totalDownloadRate),
                        caption = stringResource(R.string.toolbar_download_active, ui.activeCount),
                    )
                    Spacer(Modifier.width(18.dp))
                    TabletStat(
                        icon = Icons.Rounded.ArrowUpward,
                        value = formatSpeed(ui.totalUploadRate),
                        caption = stringResource(R.string.toolbar_upload_sharing, ui.sharingCount),
                    )
                }
                VerticalDivider(Modifier.height(26.dp).padding(horizontal = 10.dp))
                if (ui.altSpeedSupported) {
                    AltSpeedButton(enabled = ui.altSpeedEnabled, onClick = onToggleAltSpeed)
                }
                if (searchAvailable) {
                    IconTooltip(stringResource(R.string.search_title)) {
                        IconButton(onClick = onOpenSearch) {
                            Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.search_title))
                        }
                    }
                }
                if (rssAvailable) {
                    IconTooltip(stringResource(R.string.rss_title)) {
                        IconButton(onClick = onOpenRss) {
                            Icon(Icons.Rounded.RssFeed, contentDescription = stringResource(R.string.rss_title))
                        }
                    }
                }
                IconTooltip(stringResource(R.string.torrents_refresh)) {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.torrents_refresh))
                    }
                }
                SortMenuButton(current = ui.sort, descending = ui.sortDescending, onSelect = onSortSelect)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }
    }
}

/** Toggles the daemon's alternative ("turtle") speed limits; a filled highlight when active, matching design/mockups/transdroid-m3-expressive.html's `.tbtn.on`. */
@Composable
private fun AltSpeedButton(enabled: Boolean, onClick: () -> Unit) {
    IconTooltip(stringResource(if (enabled) R.string.torrents_alt_speed_on else R.string.torrents_alt_speed_off)) {
        FilledIconToggleButton(
            checked = enabled,
            onCheckedChange = { onClick() },
            colors = IconButtonDefaults.filledIconToggleButtonColors(
                containerColor = Color.Transparent,
                checkedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                checkedContentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Icon(
                Icons.Rounded.Speed,
                contentDescription = stringResource(
                    if (enabled) R.string.torrents_alt_speed_on else R.string.torrents_alt_speed_off
                ),
            )
        }
    }
}

/**
 * The active server as a small pill in the torrents list's header. Tapping the header text still
 * scrolls to top (its own clickable, further up the tree); tapping specifically this pill instead
 * opens a switcher, same idea as the filter drawer's [ServerSelector] - just compact enough for
 * the app bar.
 */
@Composable
private fun ServerChip(activeProfile: ServerProfile, allProfiles: List<ServerProfile>, onSwitchProfile: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val canSwitch = allProfiles.size > 1
    Box {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.clickable(enabled = canSwitch, onClick = { expanded = true }),
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    Icons.Rounded.Dns,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
                Text(activeProfile.displayName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (canSwitch) {
                    Icon(
                        Icons.Rounded.UnfoldMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        if (canSwitch) {
            ServerMenu(expanded, onDismiss = { expanded = false }, activeProfile, allProfiles, onSwitchProfile)
        }
    }
}

@Composable
private fun TabletStat(icon: ImageVector, value: String, caption: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp),
        )
        Column {
            Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TorrentListContent(
    ui: TorrentsUiState,
    viewModel: TorrentsViewModel,
    onOpenDetails: (String) -> Unit,
    onAddTorrent: () -> Unit,
    searchAvailable: Boolean = false,
    rssAvailable: Boolean = false,
    onOpenSearch: () -> Unit = {},
    onOpenRss: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    scrollToTop: () -> Unit = {},
    showToolbar: Boolean = true,
    showFilterChips: Boolean = false,
    /** The navigation bar height the list draws under, which the FAB and toolbar stay above. */
    bottomInset: Dp = 0.dp,
    /** Shown in the phone's action toolbar while selecting. */
    selectionActions: SelectionActions? = null,
    /** Opens the speed limits dialog from the toolbar's speeds; null where the client has no limits. */
    onOpenSpeedLimits: (() -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ui.error?.let { error ->
                ErrorBanner(message = error.message(), onRetry = { viewModel.refresh() })
            }
            if (showFilterChips) {
                FilterChipsRow(
                    ui = ui,
                    onSetFilter = { viewModel.setFilter(it) },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            PullToRefreshBox(
                isRefreshing = ui.refreshing,
                onRefresh = { viewModel.refresh() },
                modifier = Modifier.fillMaxSize(),
            ) {
                if (ui.hasLoaded && ui.torrents.isEmpty()) {
                    val showShortcuts = searchAvailable || rssAvailable
                    EmptyState(
                        icon = Icons.Rounded.Inbox,
                        title = stringResource(R.string.torrents_no_torrents_title),
                        message = stringResource(R.string.torrents_no_torrents_message),
                        modifier = Modifier.fillMaxSize().wrapContentSize(),
                        actions = if (!showShortcuts) null else {
                            {
                                if (searchAvailable) {
                                    FilledTonalButton(onClick = onOpenSearch) {
                                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.search_title))
                                    }
                                }
                                if (rssAvailable) {
                                    FilledTonalButton(onClick = onOpenRss) {
                                        Icon(Icons.Rounded.RssFeed, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.rss_short_title))
                                    }
                                }
                            }
                        },
                    )
                } else if (ui.hasLoaded && ui.visibleTorrents.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.FilterAltOff,
                        title = stringResource(R.string.torrents_no_filter_title),
                        message = stringResource(R.string.torrents_no_filter_message),
                        modifier = Modifier.fillMaxSize().wrapContentSize(),
                        actions = {
                            FilledTonalButton(onClick = { viewModel.clearFilters() }) {
                                Icon(Icons.Rounded.FilterAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.torrents_show_all))
                            }
                        },
                    )
                } else {
                    // Enough room below the last row to scroll it clear of the FAB and toolbar floating over the list
                    val overlayHeight = bottomInset + OverlayBottomPadding +
                        (if (ui.activeProfile != null) FabSize + FabToolbarGap else 0.dp) +
                        (if (showToolbar) ToolbarHeight else 0.dp)
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 8.dp, bottom = overlayHeight + 8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (ui.showSelectionHint && !ui.selecting && ui.visibleTorrents.isNotEmpty()) {
                            item(key = "selection-hint") { SelectionHint(onDismiss = { viewModel.dismissSelectionHint() }) }
                        }
                        itemsIndexed(ui.visibleTorrents, key = { _, torrent -> torrent.id }) { index, torrent ->
                            // Between rows only, starting under the text column
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 52.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                )
                            }
                            TorrentRow(
                                torrent = torrent,
                                selected = !ui.selecting && torrent.id == ui.selectedTorrentId,
                                selecting = ui.selecting,
                                checked = torrent.id in ui.selection,
                                onClick = {
                                    if (ui.selecting) viewModel.toggleSelected(torrent.id) else onOpenDetails(torrent.id)
                                },
                                onLongClick = { viewModel.startSelection(torrent.id) },
                                onToggleStartPause = { viewModel.toggleStartPause(torrent) },
                            )
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = bottomInset + OverlayBottomPadding),
            horizontalAlignment = Alignment.End,
        ) {
            if (ui.selecting) {
                if (showToolbar && selectionActions != null) SelectionActionBar(selectionActions)
            } else if (ui.activeProfile != null) {
                AddTorrentFab(onClick = onAddTorrent)
                Spacer(Modifier.height(FabToolbarGap))
            }
            if (showToolbar && !ui.selecting) {
                TorrentsToolbar(
                    downloadRate = ui.totalDownloadRate,
                    activeCount = ui.activeCount,
                    uploadRate = ui.totalUploadRate,
                    sharingCount = ui.sharingCount,
                    sort = ui.sort,
                    sortDescending = ui.sortDescending,
                    onSortSelect = { viewModel.setSort(it); scrollToTop() },
                    onRefresh = { viewModel.refresh() },
                    altSpeedSupported = ui.altSpeedSupported,
                    altSpeedEnabled = ui.altSpeedEnabled,
                    onToggleAltSpeed = { viewModel.toggleAltSpeed() },
                    onOpenSpeedLimits = onOpenSpeedLimits,
                )
            }
        }
    }
}

@Composable
private fun FilterChipsRow(ui: TorrentsUiState, onSetFilter: (TorrentFilter) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TorrentFilter.entries.forEach { filter ->
            FilterChip(
                selected = ui.filter == filter,
                onClick = { onSetFilter(filter) },
                label = { Text(filter.label()) },
            )
        }
    }
}

@Composable
private fun TorrentsToolbar(
    downloadRate: Long,
    activeCount: Int,
    uploadRate: Long,
    sharingCount: Int,
    sort: TorrentSort,
    sortDescending: Boolean,
    onSortSelect: (TorrentSort) -> Unit,
    onRefresh: () -> Unit,
    altSpeedSupported: Boolean,
    altSpeedEnabled: Boolean,
    onToggleAltSpeed: () -> Unit,
    onOpenSpeedLimits: (() -> Unit)?,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth().height(ToolbarHeight),
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpeedStatsButton(onClick = onOpenSpeedLimits) {
                ToolbarStat(
                    icon = Icons.Rounded.ArrowDownward,
                    value = formatSpeed(downloadRate),
                    caption = stringResource(R.string.toolbar_download_active, activeCount),
                )
                VerticalDivider(Modifier.height(26.dp).padding(horizontal = 8.dp))
                ToolbarStat(
                    icon = Icons.Rounded.ArrowUpward,
                    value = formatSpeed(uploadRate),
                    caption = stringResource(R.string.toolbar_upload_sharing, sharingCount),
                )
            }
            Spacer(Modifier.weight(1f))
            if (altSpeedSupported) {
                AltSpeedButton(enabled = altSpeedEnabled, onClick = onToggleAltSpeed)
            }
            IconTooltip(stringResource(R.string.torrents_refresh)) {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.torrents_refresh))
                }
            }
            SortMenuButton(current = sort, descending = sortDescending, onSelect = onSortSelect)
        }
    }
}

/** The download and upload figures; tapping them opens the speed limits dialog, where supported. */
@Composable
private fun SpeedStatsButton(onClick: (() -> Unit)?, content: @Composable RowScope.() -> Unit) {
    val label = stringResource(R.string.speed_limits_open)
    Row(
        Modifier
            .clip(RoundedCornerShape(25.dp))
            .then(if (onClick != null) Modifier.clickable(onClickLabel = label, role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun ToolbarStat(icon: ImageVector, value: String, caption: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        Column {
            Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A Scaffold's content padding minus the bottom, for content drawn edge to edge under the navigation bar. */
@Composable
internal fun Modifier.paddingExceptBottom(padding: PaddingValues): Modifier {
    val layoutDirection = LocalLayoutDirection.current
    return padding(
        start = padding.calculateStartPadding(layoutDirection),
        top = padding.calculateTopPadding(),
        end = padding.calculateEndPadding(layoutDirection),
    )
}

// Sizes of the FAB and toolbar floating over the bottom of the torrent list, which the list's
// bottom padding is derived from
private val FabSize = 66.dp
private val ToolbarHeight = 62.dp
private val FabToolbarGap = 10.dp
private val OverlayBottomPadding = 16.dp

@Composable
private fun AddTorrentFab(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 30.dp else 22.dp, label = "fab-corner")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 6.dp,
        interactionSource = interactionSource,
        modifier = Modifier.size(FabSize),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.torrents_add))
        }
    }
}

@Composable
private fun SortMenuButton(current: TorrentSort, descending: Boolean, onSelect: (TorrentSort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val sortTitle = stringResource(R.string.sort_title)
    IconTooltip(sortTitle) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.semantics { contentDescription = sortTitle },
        ) {
            SortDirectionIcon(descending = descending, tint = LocalContentColor.current)
        }
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        TorrentSort.entries.forEach { sort ->
            val selected = sort == current
            DropdownMenuItem(
                text = { Text(sort.label()) },
                leadingIcon = {
                    RadioButton(selected = selected, onClick = null)
                },
                trailingIcon = {
                    if (selected) {
                        SortDirectionIcon(
                            descending = descending,
                            tint = LocalContentColor.current,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
                onClick = {
                    onSelect(sort)
                    expanded = false
                },
            )
        }
    }
}

@Composable
internal fun TorrentSort.label(): String = stringResource(
    when (this) {
        TorrentSort.DATE_ADDED -> R.string.sort_date_added
        TorrentSort.DATE_COMPLETED -> R.string.sort_date_completed
        TorrentSort.NAME -> R.string.sort_name
        TorrentSort.SIZE -> R.string.sort_size
        TorrentSort.PROGRESS -> R.string.sort_progress
        TorrentSort.DOWNLOAD_SPEED -> R.string.sort_download_speed
        TorrentSort.UPLOAD_SPEED -> R.string.sort_upload_speed
        TorrentSort.RATIO -> R.string.sort_ratio
        TorrentSort.SEEDERS -> R.string.sort_seeders
        TorrentSort.LEECHERS -> R.string.sort_leechers
    }
)

@Composable
internal fun TorrentFilter.label(): String = stringResource(
    when (this) {
        TorrentFilter.ALL -> R.string.filter_all
        TorrentFilter.DOWNLOADING -> R.string.filter_downloading
        TorrentFilter.SEEDING -> R.string.filter_seeding
        TorrentFilter.COMPLETED -> R.string.filter_completed
        TorrentFilter.PAUSED -> R.string.filter_paused
        TorrentFilter.ERROR -> R.string.filter_error
    }
)

/** Leading icon for a torrent row, matching the mockup's down/seed/idle/wait state icons. */
internal val TorrentStatus.leadingIcon: ImageVector
    get() = when (this) {
        TorrentStatus.DOWNLOADING -> Icons.Rounded.Download
        TorrentStatus.SEEDING -> Icons.Rounded.Upload
        TorrentStatus.QUEUED, TorrentStatus.CHECKING -> Icons.Rounded.Schedule
        TorrentStatus.ERROR -> Icons.Rounded.ErrorOutline
        TorrentStatus.PAUSED, TorrentStatus.UNKNOWN -> Icons.Rounded.Pause
    }

@Composable
private fun TorrentRow(
    torrent: Torrent,
    selected: Boolean,
    onClick: () -> Unit,
    selecting: Boolean = false,
    checked: Boolean = false,
    onLongClick: () -> Unit = {},
    onToggleStartPause: () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    // Long-press and its gesture-free alternatives for TalkBack users
    val startPauseLabel = stringResource(if (torrent.canStart) R.string.selection_start else R.string.selection_pause)
    val selectLabel = stringResource(R.string.selection_select)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            // Opaque either way, so the swipe actions behind the row don't show through it
            .background(
                when {
                    checked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        .compositeOver(MaterialTheme.colorScheme.background)
                    selected -> MaterialTheme.colorScheme.surfaceContainerHigh
                    else -> MaterialTheme.colorScheme.background
                },
            )
            .semantics {
                if (!selecting) {
                    customActions = listOf(
                        CustomAccessibilityAction(startPauseLabel) { onToggleStartPause(); true },
                        CustomAccessibilityAction(selectLabel) { onLongClick(); true },
                    )
                }
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
        ) {
            if (selecting) {
                SelectionCheck(checked, Modifier.padding(top = 1.dp))
            } else {
                Icon(
                    torrent.status.leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp).padding(top = 1.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    Text(
                        torrent.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // fill (the default) so the name always claims the row's full
                        // remaining width like the mockup's `.name{flex:1}` - otherwise a
                        // short title only takes its natural width and the tag ends up sitting
                        // right after it instead of pushed to the row's far right.
                        modifier = Modifier.weight(1f).alignByBaseline(),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        rowTag(torrent),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
                // A little extra room above, as the label pill is taller than the text beside it
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        rowDetail(torrent),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    torrent.labels.firstOrNull()?.let { label ->
                        Spacer(Modifier.width(10.dp))
                        LabelPill(label)
                    }
                }
                TorrentProgressIndicator(
                    progress = torrent.displayProgress,
                    active = torrent.status == TorrentStatus.DOWNLOADING,
                    color = torrent.accentColor,
                    trackColor = torrent.trackColor,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 9.dp),
                )
                // Below the bar, where the label pill above leaves the dates room: speeds, then dates
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RowMetaLeft(torrent, Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        RowMetaRight(torrent)
                        RowDates(torrent)
                    }
                }
            }
        }
        // Colour-coded accent line centred under the leading icon (not a full-height gutter
        // to its left): starts right below the icon (row top padding 12dp + icon's own 1dp
        // inset + its 22dp size = 35dp) and ends flush with the bottom of the row's own
        // content (the meta row, e.g. "Ratio …") rather than running into the row's own
        // bottom padding — hence the matching bottom=12dp inset. matchParentSize() forces
        // THIS node's own reported size to the full row bounds via tight constraints, which —
        // if padding/width were chained right on it — get re-clamped back up past a smaller
        // requested width, silently pushing the line off toward the middle of the row instead
        // of shrinking it. Nesting a plain Box inside sidesteps that: the outer box's tight
        // sizing is already resolved, so its own children (this inner one) get measured with
        // normal loose (0..max) constraints, and width/padding behave as expected.
        if (!selecting) Box(Modifier.matchParentSize()) {
            Box(
                Modifier
                    .padding(start = 17.5.dp, top = 35.dp, bottom = 12.dp)
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(torrent.accentColor),
            )
        }
    }
}

@Composable
private fun rowTag(torrent: Torrent): String =
    if (torrent.metadataProgress == null && torrent.status == TorrentStatus.DOWNLOADING) {
        formatEta(torrent.etaSeconds)?.let {
            stringResource(R.string.torrent_row_eta_left, it)
        } ?: torrent.statusLabel()
    } else {
        torrent.statusLabel()
    }

@Composable
private fun rowDetail(torrent: Torrent): String = when {
    torrent.metadataProgress != null -> "${(torrent.displayProgress * 100).toInt()}%"
    torrent.isFinished -> stringResource(R.string.torrent_row_complete, formatBytes(torrent.sizeBytes))
    else -> stringResource(
        R.string.torrent_row_progress,
        formatBytes(torrent.downloadedBytes),
        formatBytes(torrent.sizeBytes),
        (torrent.displayProgress * 100).toInt(),
    )
}

/** When the torrent was added, and once it's finished, when it completed; read out as one phrase. */
@Composable
private fun RowDates(torrent: Torrent) {
    val added = torrent.addedTimestamp?.let(::formatShortDateTime)
    val completed = torrent.completedTimestamp?.takeIf { torrent.isFinished }?.let(::formatShortDateTime)
    if (added == null && completed == null) return
    val description = listOfNotNull(
        added?.let { stringResource(R.string.torrent_row_added, it) },
        completed?.let { stringResource(R.string.torrent_row_completed, it) },
    ).joinToString(", ")
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        added?.let { SpeedChip(Icons.Rounded.Add, it) }
        completed?.let { SpeedChip(Icons.Rounded.Done, it) }
    }
}

@Composable
private fun RowMetaLeft(torrent: Torrent, modifier: Modifier = Modifier) {
    val (icon, text) = when (torrent.status) {
        TorrentStatus.DOWNLOADING -> Icons.Rounded.Group to stringResource(R.string.torrent_row_peers, torrent.peersConnected)
        TorrentStatus.QUEUED, TorrentStatus.CHECKING -> Icons.Rounded.Schedule to torrent.statusLabel()
        else -> Icons.Rounded.SyncAlt to (stringResource(R.string.details_ratio) + " " + formatRatio(torrent.ratio))
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(14.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RowMetaRight(torrent: Torrent) {
    when (torrent.status) {
        TorrentStatus.DOWNLOADING -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SpeedChip(Icons.Rounded.South, formatSpeed(torrent.downloadRate))
            SpeedChip(Icons.Rounded.North, formatSpeed(torrent.uploadRate))
        }
        TorrentStatus.SEEDING -> SpeedChip(Icons.Rounded.North, formatSpeed(torrent.uploadRate))
        else -> {}
    }
}

@Composable
private fun SpeedChip(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(13.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ErrorBanner(message: String, onRetry: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.torrents_retry))
            }
        }
    }
}

@Composable
private fun WelcomeContent(onAddServer: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(
        icon = Icons.Rounded.Dns,
        title = stringResource(R.string.torrents_no_server_title),
        message = stringResource(R.string.torrents_no_server_message),
        modifier = modifier,
        actions = {
            Button(onClick = onAddServer) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.torrents_no_server_button))
            }
        },
    )
}
