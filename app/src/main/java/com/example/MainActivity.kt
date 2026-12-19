package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.PlaybackRequest
import com.example.data.model.inferMediaFormat
import com.example.ui.MainViewModel
import com.example.ui.components.DirectUrlDialog
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LiveIptvScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.screens.MoviesScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.KinoVaultTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val topTabs = listOf(
    NavTab("movies", "Cine", Icons.Rounded.Movie, Icons.Outlined.Movie),
    NavTab("live", "En Vivo", Icons.Rounded.LiveTv, Icons.Outlined.LiveTv),
    NavTab("downloads", "Descargas", Icons.Rounded.Download, Icons.Outlined.Download),
    NavTab("library", "Biblioteca", Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder),
    NavTab("settings", "Ajustes", Icons.Rounded.Settings, Icons.Outlined.Settings),
)

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory((application as KinoVaultApp).repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            KinoVaultTheme(themeMode = themeMode) {
                KinoVaultRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun KinoVaultRoot(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val liveState by viewModel.liveState.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val usedStorageBytes by viewModel.usedStorageBytes.collectAsStateWithLifecycle()
    val noticeDismissed by viewModel.personalNoticeDismissed.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val activePlayback by viewModel.activePlayback.collectAsStateWithLifecycle()

    var showGlobalUrlDialog by remember { mutableStateOf(false) }

    val savedIds = remember(watchlist) { watchlist.map { it.id }.toSet() }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (showGlobalUrlDialog) {
        DirectUrlDialog(
            onDismiss = { showGlobalUrlDialog = false },
            onPlay = { title, url, isLive ->
                viewModel.playCustomUrl(title, url, isLive)
                navController.navigate("player")
            },
        )
    }

    val isFullScreenRoute = currentRoute == "player" || currentRoute == "detail"

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp && !isFullScreenRoute

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isFullScreenRoute && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp,
                    ) {
                        topTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (currentRoute == "player") androidx.compose.foundation.layout.PaddingValues(0.dp) else innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.width(8.dp))
                        topTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = "movies",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    composable("movies") {
                        MoviesScreen(
                            state = moviesState,
                            showPersonalBanner = !noticeDismissed,
                            onDismissBanner = viewModel::dismissPersonalNotice,
                            onOpenNotice = {
                                navController.navigate("settings") {
                                    launchSingleTop = true
                                }
                            },
                            onModeChange = viewModel::setMovieMode,
                            onCategorySelect = viewModel::setMovieCategory,
                            onQueryChange = viewModel::updateMovieQuery,
                            onSearchSubmit = viewModel::loadMovies,
                            onMovieClick = { movie ->
                                viewModel.openMovieDetail(movie)
                                navController.navigate("detail")
                            },
                            onOpenDirectUrl = { showGlobalUrlDialog = true },
                        )
                    }

                    composable("detail") {
                        val currentItemId = detailState.detail?.item?.id
                        MovieDetailScreen(
                            state = detailState,
                            isSaved = currentItemId != null && savedIds.contains(currentItemId),
                            onBack = { navController.popBackStack() },
                            onToggleSave = { item, streamUrl ->
                                viewModel.toggleSaveMovie(item, savedIds.contains(item.id), streamUrl)
                            },
                            onPlayStream = { req ->
                                viewModel.playRequest(req)
                                navController.navigate("player")
                            },
                            onDownloadStream = { title, stream, poster ->
                                viewModel.startDownload(title, stream.url, stream.format, poster)
                            },
                            onSearchInArchive = { title ->
                                viewModel.searchArchiveForTitle(title)
                            },
                            onPlayCustomUrl = { title, url, isLive ->
                                viewModel.playCustomUrl(title, url, isLive)
                                navController.navigate("player")
                            },
                        )
                    }

                    composable("live") {
                        LiveIptvScreen(
                            state = liveState,
                            playlists = playlists,
                            allChannels = channels,
                            savedIds = savedIds,
                            onSelectPlaylist = viewModel::selectPlaylist,
                            onFilterChange = viewModel::setLiveFilter,
                            onQueryChange = viewModel::updateLiveQuery,
                            onSyncPlaylist = { viewModel.syncPlaylist(it) },
                            onAddPlaylist = viewModel::addCustomPlaylist,
                            onValidateChannel = viewModel::validateSingleChannel,
                            onValidateVisible = viewModel::validateVisibleChannels,
                            onToggleSaveChannel = viewModel::toggleSaveChannel,
                            onPlayChannel = { ch ->
                                viewModel.playRequest(
                                    PlaybackRequest(
                                        mediaId = ch.id,
                                        title = ch.name,
                                        subtitle = listOfNotNull(ch.groupTitle, ch.resolution).joinToString(" • "),
                                        streamUrl = ch.streamUrl,
                                        format = inferMediaFormat(ch.streamUrl),
                                        isLive = true,
                                        posterUrl = ch.logoUrl,
                                        canDownload = false,
                                        originLabel = "IPTV M3U8",
                                    )
                                )
                                navController.navigate("player")
                            },
                            onPlayDirectUrl = { title, url, isLive ->
                                viewModel.playCustomUrl(title, url, isLive)
                                navController.navigate("player")
                            },
                        )
                    }

                    composable("downloads") {
                        DownloadsScreen(
                            downloads = downloads,
                            usedStorageBytes = usedStorageBytes,
                            onPlayOffline = { req ->
                                viewModel.playRequest(req)
                                navController.navigate("player")
                            },
                            onCancelDownload = viewModel::cancelDownload,
                            onDeleteDownload = viewModel::deleteDownload,
                            onBrowseMovies = {
                                navController.navigate("movies") {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                }
                            },
                        )
                    }

                    composable("library") {
                        LibraryScreen(
                            watchlist = watchlist,
                            history = history,
                            onOpenMovie = { entry ->
                                viewModel.openMovieDetailFromWatchlist(entry)
                                navController.navigate("detail")
                            },
                            onPlayStream = { req ->
                                viewModel.playRequest(req)
                                navController.navigate("player")
                            },
                            onRemoveSaved = viewModel::removeWatchlist,
                            onClearHistory = viewModel::clearHistory,
                            onPlayCustomUrl = { title, url, isLive ->
                                viewModel.playCustomUrl(title, url, isLive)
                                navController.navigate("player")
                            },
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            themeMode = themeMode,
                            playlists = playlists,
                            onThemeChange = viewModel::setThemeMode,
                            onSyncPlaylist = { viewModel.syncPlaylist(it) },
                            onAddPlaylist = viewModel::addCustomPlaylist,
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onResetHealthChecks = viewModel::resetHealthChecks,
                            onClearHistory = viewModel::clearHistory,
                        )
                    }

                    composable("player") {
                        val req = activePlayback
                        if (req != null) {
                            PlayerScreen(
                                request = req,
                                onBack = {
                                    viewModel.clearPlayback()
                                    navController.popBackStack()
                                },
                                onDownload = {
                                    viewModel.startDownload(req.title, req.streamUrl, req.format, req.posterUrl)
                                },
                            )
                        } else {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        }
                    }
                }
            }
        }
    }
}
