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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.LabelOff
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GroupOff
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.net.URI
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import org.transdroid.R
import org.transdroid.protocol.DaemonType
import org.transdroid.protocol.FilePriority
import org.transdroid.protocol.Peer
import org.transdroid.protocol.Torrent
import org.transdroid.protocol.TorrentFile
import org.transdroid.protocol.TorrentStatus
import org.transdroid.protocol.Tracker
import org.transdroid.protocol.TrackerEditing
import org.transdroid.protocol.TrackerStatus
import org.transdroid.ui.components.IconTooltip
import org.transdroid.ui.components.LabelPill
import org.transdroid.ui.components.LabelPillSize
import org.transdroid.ui.components.TorrentProgressIndicator
import org.transdroid.ui.statusLabel
import org.transdroid.ui.theme.LocalStatusColors
import org.transdroid.ui.theme.accentColor
import org.transdroid.ui.theme.trackColor
import org.transdroid.util.formatBytes
import org.transdroid.util.formatEta
import org.transdroid.util.formatRatio
import org.transdroid.util.formatSpeed

/** Full-screen torrent details for compact widths; two-pane layouts embed the content directly. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentDetailsScreen(
    viewModel: TorrentsViewModel,
    torrentId: String,
    onBack: () -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val torrent = ui.torrents.firstOrNull { it.id == torrentId }

    Scaffold(
        topBar = {
            TopAppBar(
                // No title text here - the mockup's app bar is icon-only (back, share, more);
                // the name is already the prominent header inside DetailsHeader below, and
                // repeating it here just duplicated it.
                title = {},
                navigationIcon = {
                    IconTooltip(stringResource(R.string.details_back)) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.details_back),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.paddingExceptBottom(padding).fillMaxSize()) {
            if (torrent == null) {
                Text(
                    stringResource(R.string.details_not_found),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                TorrentDetailsContent(
                    viewModel = viewModel,
                    torrent = torrent,
                    onRemoved = onBack,
                    bottomInset = padding.calculateBottomPadding(),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentDetailsContent(
    viewModel: TorrentsViewModel,
    torrent: Torrent,
    onRemoved: (() -> Unit)? = null,
    /** The navigation bar height the content scrolls under; added after its end so it can scroll clear. */
    bottomInset: Dp = 0.dp,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var showRemoveDialog by remember { mutableStateOf(false) }
    var showLabelSheet by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    val tabs = DetailsTab.entries
    // Keyed so that picking another torrent (two-pane) starts it back on Overview, as before
    val pagerState = key(torrent.id) { rememberPagerState(pageCount = { tabs.size }) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(torrent.id) {
        viewModel.loadFiles(torrent.id)
        viewModel.loadTrackers(torrent.id)
        viewModel.loadPeers(torrent.id)
        viewModel.loadComment(torrent.id)
    }

    val files = ui.files[torrent.id].orEmpty()
    val trackers = ui.trackers[torrent.id].orEmpty()
    val unsortedPeers = ui.peers[torrent.id]
    val peers = remember(unsortedPeers, ui.peerSort) { unsortedPeers.orEmpty().sortedWith(ui.peerSort.comparator) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        val density = LocalDensity.current
        var aboveTabContentPx by remember { mutableIntStateOf(0) }
        // The width the tab row actually gets: the constraints minus the Column's 16dp padding each side
        val tabRowWidthPx = if (constraints.hasBoundedWidth) constraints.maxWidth - with(density) { 32.dp.roundToPx() } else 0

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Column(Modifier.onSizeChanged { aboveTabContentPx = it.height }) {
                DetailsSummary(
                    torrent = torrent,
                    canForceStart = ui.canForceStart(torrent),
                    viewModel = viewModel,
                    onRemove = { showRemoveDialog = true },
                    onSetLabel = { showLabelSheet = true },
                    onSetLocation = { showLocationDialog = true },
                )

                Spacer(Modifier.height(20.dp))
                DetailsTabRow(
                    rowWidthPx = tabRowWidthPx,
                    selectedIndex = pagerState.currentPage,
                    labels = tabs.map { tab ->
                        when (tab) {
                            DetailsTab.OVERVIEW -> stringResource(R.string.details_tab_overview)
                            DetailsTab.FILES -> stringResource(R.string.details_tab_files, files.size)
                            DetailsTab.PEERS -> stringResource(R.string.details_tab_peers, peers.size)
                            DetailsTab.TRACKERS -> stringResource(R.string.details_tab_trackers, trackers.size)
                        }
                    },
                    onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
                )
                Spacer(Modifier.height(16.dp))
            }

            // Every page is at least as tall as the space left under the tabs, so a swipe registers
            // anywhere below them - not just on top of a short page's one or two rows - without
            // adding any scroll range a short page did not already have.
            val pageMinHeight = (viewportHeight - with(density) { aboveTabContentPx.toDp() } - CONTENT_VERTICAL_CHROME - bottomInset)
                .coerceAtLeast(0.dp)
            HorizontalPager(
                state = pagerState,
                verticalAlignment = Alignment.Top,
                pageSpacing = 16.dp,
            ) { page ->
                Box(Modifier.fillMaxWidth().heightIn(min = pageMinHeight)) {
                    when (tabs[page]) {
                        DetailsTab.OVERVIEW -> OverviewTab(torrent, ui.comments[torrent.id])
                        DetailsTab.FILES -> FilesTab(torrent, files, viewModel)
                        DetailsTab.PEERS -> PeersTab(peers)
                        DetailsTab.TRACKERS -> TrackersTab(
                            trackers = trackers,
                            editing = ui.trackerEditing,
                            onRemove = { viewModel.removeTracker(torrent, it) },
                            onSetEnabled = { tracker, enabled -> viewModel.setTrackerEnabled(torrent, tracker, enabled) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(32.dp + bottomInset))
        }
    }

    if (showRemoveDialog) {
        var alsoDeleteData by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showRemoveDialog = false },
            title = { Text(stringResource(R.string.details_remove_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.details_remove_message, torrent.name))
                    Spacer(Modifier.height(8.dp))
                    Row(
                        // The whole row toggles, so the label is a tap target too
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = alsoDeleteData, role = Role.Checkbox) { alsoDeleteData = it },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = alsoDeleteData, onCheckedChange = null)
                        Text(stringResource(R.string.details_remove_also_data), Modifier.padding(start = 12.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showRemoveDialog = false
                    viewModel.remove(torrent, alsoDeleteData)
                    onRemoved?.invoke()
                }) {
                    Text(stringResource(R.string.details_remove_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveDialog = false }) {
                    Text(stringResource(R.string.details_cancel))
                }
            },
        )
    }

    if (showLabelSheet) {
        LaunchedEffect(Unit) { viewModel.loadConfiguredLabels() }
        SetLabelSheet(
            torrentName = torrent.name,
            currentLabel = torrent.labels.firstOrNull(),
            availableLabels = ui.pickerLabels,
            countForLabel = { ui.countForLabel(it) },
            onSetLabel = { label -> viewModel.setLabel(torrent, label) },
            onDismiss = { showLabelSheet = false },
        )
    }

    if (showLocationDialog) {
        SetLocationSheet(
            torrentName = torrent.name,
            currentLocation = torrent.downloadDir.orEmpty(),
            isRtorrent = ui.activeProfile?.type == DaemonType.RTORRENT,
            recentLocations = ui.recentDownloadLocations,
            onSetLocation = { location -> viewModel.setDownloadLocation(torrent, location) },
            onDismiss = { showLocationDialog = false },
        )
    }
}

/** The tabs of the details screen, in swipe order. */
private enum class DetailsTab { OVERVIEW, FILES, PEERS, TRACKERS }

/** The content column's own top + bottom padding plus its trailing spacer: 16 + 16 + 32. */
private val CONTENT_VERTICAL_CHROME = 64.dp

/**
 * A scrollable tab row lays itself out at the sum of its tabs' widths, so with four short labels
 * on a phone it - divider included - stops well short of the right edge. Giving every tab at
 * least an equal share of [rowWidthPx] makes the tabs fill the row whenever they fit (the
 * mockup's `.dtab{flex:1}`), while a label wider than its share still just makes the row scroll.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsTabRow(rowWidthPx: Int, selectedIndex: Int, labels: List<String>, onSelect: (Int) -> Unit) {
    val share = rowWidthPx / labels.size
    // Whatever the integer division dropped goes to the last tab, so the tabs add up to the full row
    val remainder = rowWidthPx - share * labels.size
    PrimaryScrollableTabRow(
        selectedTabIndex = selectedIndex,
        containerColor = Color.Transparent,
        edgePadding = 0.dp,
    ) {
        labels.forEachIndexed { index, label ->
            Tab(
                selected = selectedIndex == index,
                onClick = { onSelect(index) },
                text = { Text(label, maxLines = 1, softWrap = false) },
                modifier = Modifier.minWidthKeepingIntrinsics(share + if (index == labels.lastIndex) remainder else 0),
            )
        }
    }
}

/**
 * Like `widthIn(min = ...)`, but without also raising the node's intrinsic width: the tab row
 * sizes its indicator from that intrinsic (`matchContentSize`), so with `widthIn` the underline
 * would grow from label-wide to tab-wide. A layout modifier's intrinsics are measured unconstrained.
 */
private fun Modifier.minWidthKeepingIntrinsics(minWidthPx: Int): Modifier = layout { measurable, constraints ->
    val minWidth = constraints.constrainWidth(maxOf(constraints.minWidth, minWidthPx))
    val placeable = measurable.measure(constraints.copy(minWidth = minWidth))
    layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
}

/** Everything above the tabs: name and status, the action buttons, overall progress, and any error. */
@Composable
private fun DetailsSummary(
    torrent: Torrent,
    canForceStart: Boolean,
    viewModel: TorrentsViewModel,
    onRemove: () -> Unit,
    onSetLabel: () -> Unit,
    onSetLocation: () -> Unit,
) {
    Column {
        DetailsHeader(torrent)

        Spacer(Modifier.height(18.dp))
        // Icon buttons carry their own padding, so a small gap leaves the main button room for its label
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            // A queued torrent the client can force-start gets Start now; Pause then moves to an icon button
            val showStart = torrent.canStart || canForceStart
            Button(
                onClick = { if (canForceStart) viewModel.forceStart(torrent) else viewModel.toggleStartPause(torrent) },
                shape = MaterialTheme.shapes.extraLarge,
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                // Start now shares the row with the Pause button, so it drops its icon to fit its label
                if (!canForceStart) {
                    Icon(if (showStart) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    stringResource(
                        when {
                            canForceStart -> R.string.details_start_now
                            showStart -> R.string.details_start
                            else -> R.string.details_pause
                        },
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (canForceStart) {
                IconTooltip(stringResource(R.string.details_pause)) {
                    IconButton(
                        onClick = { viewModel.toggleStartPause(torrent) },
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = stringResource(R.string.details_pause))
                    }
                }
            }
            // Icon-only, like the others, so the main button keeps room for its label
            IconTooltip(stringResource(R.string.details_remove)) {
                OutlinedIconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.details_remove))
                }
            }
            IconTooltip(stringResource(R.string.details_check_data)) {
                IconButton(
                    onClick = { viewModel.checkData(torrent) },
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(Icons.Rounded.Checklist, contentDescription = stringResource(R.string.details_check_data))
                }
            }
            IconTooltip(stringResource(R.string.details_set_label)) {
                IconToggleButton(
                    checked = torrent.labels.isNotEmpty(),
                    onCheckedChange = { onSetLabel() },
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.iconToggleButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary,
                        checkedContentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(Icons.Rounded.Sell, contentDescription = stringResource(R.string.details_set_label))
                }
            }
            IconTooltip(stringResource(R.string.details_set_location)) {
                IconButton(
                    onClick = onSetLocation,
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = stringResource(R.string.details_set_location))
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        TorrentProgressIndicator(
            progress = torrent.displayProgress,
            active = torrent.status == TorrentStatus.DOWNLOADING,
            color = torrent.accentColor,
            trackColor = torrent.trackColor,
            modifier = Modifier.fillMaxWidth().height(20.dp),
        )
        Spacer(Modifier.height(9.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(
                detailsProgressLine(torrent),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            formatEta(torrent.etaSeconds)?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        torrent.error?.let { error ->
            Spacer(Modifier.height(8.dp))
            Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun detailsProgressLine(torrent: Torrent): String = when {
    torrent.metadataProgress != null -> "${(torrent.displayProgress * 100).toInt()}%"
    torrent.isFinished -> stringResource(R.string.torrent_row_complete, formatBytes(torrent.sizeBytes))
    else -> stringResource(
        R.string.torrent_row_progress,
        formatBytes(torrent.downloadedBytes),
        formatBytes(torrent.sizeBytes),
        (torrent.displayProgress * 100).toInt(),
    )
}

@Composable
private fun DetailsHeader(torrent: Torrent) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .size(48.dp)
                .background(torrent.trackColor, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                torrent.status.leadingIcon,
                contentDescription = null,
                tint = torrent.accentColor,
                modifier = Modifier.size(25.dp),
            )
        }
        Column {
            Text(torrent.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailPill(torrent.status.leadingIcon, torrent.statusLabel())
                // The same coloured pill as on the torrent list; "No label" has no hue of its own
                val label = torrent.labels.firstOrNull()
                if (label != null) {
                    LabelPill(label, size = LabelPillSize.Regular)
                } else {
                    DetailPill(Icons.AutoMirrored.Rounded.LabelOff, stringResource(R.string.drawer_no_label))
                }
            }
        }
    }
}

@Composable
private fun DetailPill(icon: ImageVector, text: String) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OverviewTab(torrent: Torrent, comment: String?) {
    val statusColors = LocalStatusColors.current
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OverviewCard(
                modifier = Modifier.weight(1f),
                container = statusColors.downloadingTrack,
                accent = statusColors.downloading,
                icon = Icons.Rounded.ArrowDownward,
                title = stringResource(R.string.details_section_download),
                hero = formatSpeed(torrent.downloadRate),
                rows = listOf(
                    stringResource(R.string.details_downloaded) to formatBytes(torrent.downloadedBytes),
                    stringResource(R.string.details_seeders) to torrent.seedersConnected.toString(),
                ),
            )
            OverviewCard(
                modifier = Modifier.weight(1f),
                container = statusColors.seedingTrack,
                accent = statusColors.seeding,
                icon = Icons.Rounded.ArrowUpward,
                title = stringResource(R.string.details_section_upload),
                hero = formatSpeed(torrent.uploadRate),
                rows = listOf(
                    stringResource(R.string.details_uploaded) to formatBytes(torrent.uploadedBytes),
                    stringResource(R.string.details_leechers) to torrent.leechersConnected.toString(),
                ),
            )
        }

        Spacer(Modifier.height(10.dp))
        // The first 4 tiles always show, with a placeholder for an unknown ETA/Added, matching
        // the mockup's fixed Ratio/Size/ETA/Added row; Location is extra, kept from the
        // pre-redesign detail list since the mockup doesn't otherwise surface it here. Labels are
        // already shown as a pill in the header above, so not repeated here.
        val unknown = "—"
        val tiles = buildList {
            add(StatTileData(stringResource(R.string.details_ratio), formatRatio(torrent.ratio)))
            add(StatTileData(stringResource(R.string.details_size), formatBytes(torrent.sizeBytes)))
            add(StatTileData(stringResource(R.string.details_eta), formatEta(torrent.etaSeconds) ?: unknown))
            add(
                StatTileData(
                    stringResource(R.string.details_added),
                    torrent.addedTimestamp?.let {
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it * 1000))
                    } ?: unknown,
                ),
            )
            // Free-text/variable-length value (unlike the 4 fixed tiles above, which are always
            // short) - wrapped instead of ellipsized so a long path is fully readable.
            torrent.downloadDir?.let { add(StatTileData(stringResource(R.string.details_location), it, wrap = true)) }
        }
        StatTileGrid(tiles)
        // Full width: usually the tracker's release page, which is too long for a half-width tile
        comment?.let {
            Spacer(Modifier.height(10.dp))
            StatTile(StatTileData(stringResource(R.string.details_comment), it, wrap = true, linkify = true), Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun OverviewCard(
    modifier: Modifier,
    container: Color,
    accent: Color,
    icon: ImageVector,
    title: String,
    hero: String,
    rows: List<Pair<String, String>>,
) {
    Surface(shape = MaterialTheme.shapes.large, color = container, modifier = modifier) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(
                    // Matches the mockup's `.ovhead{text-transform:uppercase}`
                    title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                hero,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
            )
            rows.forEachIndexed { index, (key, value) ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(key, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * [wrap] wraps [value] onto multiple lines instead of ellipsizing it to one - for free-text values (a path, a label list) that can run long, unlike the fixed short values (ratio, size, ...) this grid otherwise shows.
 * [linkify] makes the web links in [value] tappable.
 */
private data class StatTileData(val label: String, val value: String, val wrap: Boolean = false, val linkify: Boolean = false)

/** Where the http(s) links in free text are, leaving off sentence punctuation that follows one. */
internal fun findWebLinks(text: String): List<IntRange> =
    Regex("""https?://\S+""").findAll(text).map { match ->
        val trimmed = match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '\'', '"')
        match.range.first until match.range.first + trimmed.length
    }.toList()

private fun linkified(text: String, linkStyle: SpanStyle): AnnotatedString = buildAnnotatedString {
    append(text)
    findWebLinks(text).forEach { range ->
        addLink(LinkAnnotation.Url(text.substring(range), TextLinkStyles(linkStyle)), range.first, range.last + 1)
    }
}

@Composable
private fun StatTileGrid(tiles: List<StatTileData>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { tile -> StatTile(tile, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatTile(tile: StatTileData, modifier: Modifier = Modifier) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
            Text(tile.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val linkColor = MaterialTheme.colorScheme.primary
            Text(
                if (tile.linkify) linkified(tile.value, SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) else AnnotatedString(tile.value),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (tile.wrap) Int.MAX_VALUE else 1,
                overflow = if (tile.wrap) TextOverflow.Clip else TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun FilesTab(torrent: Torrent, files: List<TorrentFile>, viewModel: TorrentsViewModel) {
    if (files.isEmpty()) {
        Text(
            stringResource(R.string.details_files_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column {
        files.forEachIndexed { index, file ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            FileRow(file) { priority -> viewModel.setFilePriority(torrent.id, file, priority) }
        }
    }
}

@Composable
private fun FileRow(file: TorrentFile, onSetPriority: (FilePriority) -> Unit) {
    var priorityMenuOpen by remember(file.index) { mutableStateOf(false) }
    val statusColors = LocalStatusColors.current
    val complete = file.progress >= 1f
    val barColor = when {
        complete -> statusColors.seeding
        file.progress > 0f -> statusColors.downloading
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { priorityMenuOpen = true }
                .padding(vertical = 11.dp),
        ) {
            Icon(
                if (complete) Icons.Rounded.TaskAlt else Icons.Rounded.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).padding(top = 2.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    file.path,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "${formatBytes(file.downloadedBytes)} / ${formatBytes(file.sizeBytes)} · ${(file.progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(7.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(2.dp)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(file.progress.coerceIn(0f, 1f))
                            .height(4.dp)
                            .background(barColor, RoundedCornerShape(2.dp)),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            PriorityChip(file.priority)
        }
        DropdownMenu(expanded = priorityMenuOpen, onDismissRequest = { priorityMenuOpen = false }) {
            FilePriority.entries.forEach { priority ->
                DropdownMenuItem(
                    text = { Text(priority.label()) },
                    leadingIcon = { RadioButton(selected = priority == file.priority, onClick = null) },
                    onClick = {
                        priorityMenuOpen = false
                        if (priority != file.priority) onSetPriority(priority)
                    },
                )
            }
        }
    }
}

@Composable
private fun PriorityChip(priority: FilePriority) {
    val statusColors = LocalStatusColors.current
    val (container, content) = when (priority) {
        FilePriority.OFF -> MaterialTheme.colorScheme.surfaceContainer to MaterialTheme.colorScheme.outline
        FilePriority.HIGH -> statusColors.downloadingTrack to statusColors.downloading
        FilePriority.LOW, FilePriority.NORMAL ->
            MaterialTheme.colorScheme.surfaceContainer to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = container) {
        Text(
            priority.label(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun FilePriority.label(): String = stringResource(
    when (this) {
        FilePriority.OFF -> R.string.priority_off
        FilePriority.LOW -> R.string.priority_low
        FilePriority.NORMAL -> R.string.priority_normal
        FilePriority.HIGH -> R.string.priority_high
    }
)

@Composable
private fun TrackersTab(
    trackers: List<Tracker>,
    editing: TrackerEditing,
    onRemove: (Tracker) -> Unit,
    onSetEnabled: (Tracker, Boolean) -> Unit,
) {
    if (trackers.isEmpty()) {
        Text(
            stringResource(R.string.details_trackers_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    var confirming by remember { mutableStateOf<Tracker?>(null) }
    Column {
        trackers.forEachIndexed { index, tracker ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            TrackerRow(tracker, editing) {
                when {
                    editing == TrackerEditing.REMOVE -> confirming = tracker
                    tracker.status == TrackerStatus.DISABLED -> onSetEnabled(tracker, true)
                    // Disabling is undone with one tap, so it only asks when no tracker would be left announcing
                    trackers.count { it.status != TrackerStatus.DISABLED } == 1 -> confirming = tracker
                    else -> onSetEnabled(tracker, false)
                }
            }
        }
    }
    confirming?.let { tracker ->
        val remove = editing == TrackerEditing.REMOVE
        TrackerConfirmDialog(
            tracker = tracker,
            remove = remove,
            // Disabling only ever asks for the last announcing tracker
            last = !remove || trackers.size == 1,
            onConfirm = {
                confirming = null
                if (remove) onRemove(tracker) else onSetEnabled(tracker, false)
            },
            onDismiss = { confirming = null },
        )
    }
}

@Composable
private fun TrackerConfirmDialog(tracker: Tracker, remove: Boolean, last: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val host = trackerHost(tracker.url)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (remove) R.string.details_tracker_remove_title else R.string.details_tracker_disable_title))
        },
        text = {
            Column {
                Text(
                    stringResource(
                        if (remove) R.string.details_tracker_remove_message else R.string.details_tracker_disable_message,
                        host,
                    ),
                )
                if (last) {
                    Spacer(Modifier.height(12.dp))
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Icon(
                                Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                stringResource(R.string.details_tracker_last_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    stringResource(if (remove) R.string.details_remove_confirm else R.string.details_tracker_disable_confirm),
                    color = if (remove) MaterialTheme.colorScheme.error else Color.Unspecified,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.details_cancel)) } },
    )
}

@Composable
private fun TrackerRow(tracker: Tracker, editing: TrackerEditing, onAction: () -> Unit) {
    val disabled = tracker.status == TrackerStatus.DISABLED
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        // A disabled tracker reads as dimmed, its chip and action still at full strength
        Row(Modifier.weight(1f).alpha(if (disabled) 0.5f else 1f), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Lan,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    trackerHost(tracker.url),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                trackerDetail(tracker)?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (tracker.status == TrackerStatus.ERROR) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        TrackerStatusChip(tracker.status)
        if (editing != TrackerEditing.NONE) {
            val host = trackerHost(tracker.url)
            val (icon, description) = when {
                editing == TrackerEditing.REMOVE -> Icons.Rounded.Delete to stringResource(R.string.details_tracker_remove, host)
                disabled -> Icons.Rounded.CheckCircle to stringResource(R.string.details_tracker_enable, host)
                else -> Icons.Rounded.Block to stringResource(R.string.details_tracker_disable, host)
            }
            IconButton(onClick = onAction, modifier = Modifier.padding(start = 2.dp).size(40.dp)) {
                Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
            }
        }
    }
}

private fun trackerHost(url: String): String = try {
    URI(url).host?.takeIf { it.isNotBlank() } ?: url
} catch (e: Exception) {
    url
}

@Composable
private fun trackerDetail(tracker: Tracker): String? = when {
    tracker.status == TrackerStatus.DISABLED -> stringResource(R.string.details_tracker_not_announcing)
    tracker.seeders != null || tracker.leechers != null ->
        stringResource(R.string.details_tracker_stats, tracker.seeders ?: 0, tracker.leechers ?: 0)
    else -> tracker.message
}

@Composable
private fun TrackerStatusChip(status: TrackerStatus) {
    val statusColors = LocalStatusColors.current
    val (container, content, textRes) = when (status) {
        TrackerStatus.WORKING ->
            Triple(statusColors.seedingTrack, statusColors.seeding, R.string.details_tracker_working)
        TrackerStatus.ERROR ->
            Triple(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error, R.string.details_tracker_error)
        TrackerStatus.IDLE ->
            Triple(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurfaceVariant, R.string.details_tracker_idle)
        TrackerStatus.DISABLED ->
            Triple(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurfaceVariant, R.string.details_tracker_disabled)
    }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = container) {
        Text(
            stringResource(textRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun PeersTab(peers: List<Peer>) {
    if (peers.isEmpty()) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Rounded.GroupOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(34.dp),
            )
            Text(
                stringResource(R.string.details_peers_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    Column {
        peers.forEachIndexed { index, peer ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            PeerRow(peer)
        }
    }
}

@Composable
private fun PeerRow(peer: Peer) {
    val statusColors = LocalStatusColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
            val flag = countryFlagEmoji(peer.countryCode)
            if (flag != null) {
                Text(flag, fontSize = 19.sp)
            } else {
                Icon(
                    Icons.Rounded.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    peer.clientName ?: peer.ip,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                PeerProgressChip(peer.progress)
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        peer.endpoint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (peer.encrypted == true) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.details_peer_encrypted),
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "↓ ${formatSpeed(peer.downloadRate)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColors.downloading,
                        maxLines = 1,
                    )
                    Text(
                        "↑ ${formatSpeed(peer.uploadRate)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColors.seeding,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** The peer's share of the torrent as a pill, in the seeding green once it has all of it - the same shape as the tracker status chip. */
@Composable
private fun PeerProgressChip(progress: Float) {
    val statusColors = LocalStatusColors.current
    val (container, content) = if (progress >= 1f) {
        statusColors.seedingTrack to statusColors.seeding
    } else {
        MaterialTheme.colorScheme.surfaceContainer to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = container) {
        Text(
            stringResource(R.string.details_peer_progress, (progress * 100).toInt()),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Builds a flag emoji from a 2-letter ISO 3166-1 country code (e.g. "NL" -> "🇳🇱"), or null when absent/invalid. */
private fun countryFlagEmoji(countryCode: String?): String? {
    val code = countryCode?.uppercase()?.takeIf { it.length == 2 && it.all { c -> c in 'A'..'Z' } } ?: return null
    return code.map { 0x1F1E6 + (it - 'A') }.joinToString("") { String(Character.toChars(it)) }
}
