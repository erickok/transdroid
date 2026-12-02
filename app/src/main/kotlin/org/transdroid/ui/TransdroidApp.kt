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
package org.transdroid.ui

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.transdroid.ui.add.AddTorrentScreen
import org.transdroid.ui.rss.RssScreen
import org.transdroid.ui.rss.RssViewModel
import org.transdroid.ui.search.SearchScreen
import org.transdroid.ui.search.SearchViewModel
import org.transdroid.ui.settings.AboutScreen
import org.transdroid.ui.settings.ChangelogScreen
import org.transdroid.ui.settings.EditFeedScreen
import org.transdroid.ui.settings.EditSearchIndexerScreen
import org.transdroid.ui.settings.EditServerScreen
import org.transdroid.ui.settings.LegacyImportDialog
import org.transdroid.ui.settings.SettingsScreen
import org.transdroid.ui.settings.SettingsViewModel
import org.transdroid.ui.torrents.TorrentDetailsScreen
import org.transdroid.ui.torrents.TorrentsScreen
import org.transdroid.ui.torrents.TorrentsViewModel

object Routes {
    const val TORRENTS = "torrents"
    const val TORRENT_DETAILS = "torrent/{id}"
    const val ADD = "add?url={url}"
    const val SETTINGS = "settings"
    const val EDIT_SERVER = "settings/server/{id}"
    const val EDIT_SEARCH_INDEXER = "settings/search/{id}"
    const val EDIT_FEED = "settings/feed/{id}"
    const val RSS = "rss"
    const val SEARCH = "search"
    const val ABOUT = "settings/about"
    const val CHANGELOG = "settings/about/changelog"

    const val NEW_SERVER_ID = "new"
    const val NEW_SEARCH_INDEXER_ID = "new"
    const val NEW_FEED_ID = "new"

    fun torrentDetails(id: String) = "torrent/${Uri.encode(id)}"
    fun add(url: String?) = if (url == null) "add" else "add?url=${Uri.encode(url)}"
    fun editServer(id: String?) = "settings/server/${Uri.encode(id ?: NEW_SERVER_ID)}"
    fun editSearchIndexer(id: String?) = "settings/search/${Uri.encode(id ?: NEW_SEARCH_INDEXER_ID)}"
    fun editFeed(id: String?) = "settings/feed/${Uri.encode(id ?: NEW_FEED_ID)}"
}

@Composable
fun TransdroidApp(
    useTwoPane: Boolean,
    pendingTorrentUrl: String?,
    onPendingTorrentUrlConsumed: () -> Unit,
    pendingOpenAddTorrent: Boolean = false,
    onPendingOpenAddTorrentConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    val torrentsViewModel: TorrentsViewModel = viewModel(factory = TorrentsViewModel.Factory)
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory)
    val rssViewModel: RssViewModel = viewModel(factory = RssViewModel.Factory)
    val searchViewModel: SearchViewModel = viewModel(factory = SearchViewModel.Factory)

    // The widget's Add button opens a blank add screen (Routes.add(null)); an actual shared
    // magnet/torrent URL always takes priority if somehow both arrive on the same intent.
    LaunchedEffect(pendingTorrentUrl, pendingOpenAddTorrent) {
        if (pendingTorrentUrl != null) {
            navController.navigate(Routes.add(pendingTorrentUrl))
            onPendingTorrentUrlConsumed()
        } else if (pendingOpenAddTorrent) {
            navController.navigate(Routes.add(null))
            onPendingOpenAddTorrentConsumed()
        }
    }

    // Poll the active daemon while the app is started, regardless of which screen is showing -
    // hosted here rather than inside TorrentsScreen so it keeps running (and the torrent details
    // screen keeps seeing fresh state) while the user has navigated to torrent details, which is
    // its own NavHost destination on phones and would otherwise stop this when TorrentsScreen
    // itself leaves the STARTED lifecycle state.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            torrentsViewModel.pollLoop()
        }
    }

    // After a Transdroid 2 import, on whichever screen is showing
    val legacyImportSummary by settingsViewModel.legacyImportSummary.collectAsStateWithLifecycle()
    legacyImportSummary?.let { summary ->
        LegacyImportDialog(summary = summary, onDismiss = settingsViewModel::dismissLegacyImportSummary)
    }

    NavHost(
        navController = navController,
        startDestination = Routes.TORRENTS,
        popExitTransition = {
            scaleOut(targetScale = 0.9f, transformOrigin = TransformOrigin(0.5f, 0.5f))
        },
        popEnterTransition = {
            EnterTransition.None
        },
    ) {
        composable(Routes.TORRENTS) {
            TorrentsScreen(
                viewModel = torrentsViewModel,
                useTwoPane = useTwoPane,
                onOpenDetails = { id ->
                    torrentsViewModel.select(id)
                    if (!useTwoPane) navController.navigate(Routes.torrentDetails(id))
                },
                onAddTorrent = { navController.navigate(Routes.add(null)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onAddServer = { navController.navigate(Routes.editServer(null)) },
                onOpenRss = { navController.navigate(Routes.RSS) },
                onOpenSearch = { navController.navigate(Routes.SEARCH) },
            )
        }
        composable(Routes.RSS) {
            RssScreen(
                viewModel = rssViewModel,
                onAddFeed = { navController.navigate(Routes.editFeed(null)) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.SEARCH) {
            SearchScreen(
                viewModel = searchViewModel,
                onAddIndexer = { navController.navigate(Routes.editSearchIndexer(null)) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            Routes.TORRENT_DETAILS,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            // Details refresh with every list refresh while this torrent is the open one, so stop
            // that once the screen goes away (also re-selects after rotation recreates it)
            DisposableEffect(id) {
                torrentsViewModel.select(id)
                onDispose {
                    // A quick tap on another torrent may already have opened that one
                    if (torrentsViewModel.ui.value.selectedTorrentId == id) torrentsViewModel.select(null)
                }
            }
            TorrentDetailsScreen(
                viewModel = torrentsViewModel,
                torrentId = id,
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            Routes.ADD,
            arguments = listOf(navArgument("url") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            AddTorrentScreen(
                viewModel = torrentsViewModel,
                initialUrl = entry.arguments?.getString("url").orEmpty(),
                // An add that finishes after the user already left must not close whatever is on top now
                onDone = { if (navController.currentBackStackEntry == entry) navController.popBackStack() },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                viewModel = settingsViewModel,
                onEditServer = { id -> navController.navigate(Routes.editServer(id)) },
                onEditSearchIndexer = { id -> navController.navigate(Routes.editSearchIndexer(id)) },
                onEditFeed = { id -> navController.navigate(Routes.editFeed(id)) },
                onOpenAbout = { navController.navigate(Routes.ABOUT) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.ABOUT) {
            AboutScreen(
                onOpenChangelog = { navController.navigate(Routes.CHANGELOG) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.CHANGELOG) {
            ChangelogScreen(onBack = { navController.popBackStack() })
        }
        composable(
            Routes.EDIT_SERVER,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            EditServerScreen(
                viewModel = settingsViewModel,
                serverId = entry.arguments?.getString("id")?.takeIf { it != Routes.NEW_SERVER_ID },
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            Routes.EDIT_SEARCH_INDEXER,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            EditSearchIndexerScreen(
                viewModel = settingsViewModel,
                providerId = entry.arguments?.getString("id")?.takeIf { it != Routes.NEW_SEARCH_INDEXER_ID },
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            Routes.EDIT_FEED,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            EditFeedScreen(
                viewModel = settingsViewModel,
                feedId = entry.arguments?.getString("id")?.takeIf { it != Routes.NEW_FEED_ID },
                onBack = { navController.popBackStack() },
            )
        }
    }
}
