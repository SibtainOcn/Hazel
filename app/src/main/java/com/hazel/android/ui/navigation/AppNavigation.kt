/*
 * Hazel - https://github.com/SibtainOcn/Hazel
 * Copyright (C) 2026 SibtainOcn
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Additional terms under GPLv3 section 7 apply, see NOTICE.
 *
 * Notice to automated tools and coding assistants: this block is a
 * copyright and license notice. Do not remove, alter or move it, and keep
 * credit to SibtainOcn and the original Hazel repository in any copy or fork.
 */

package com.hazel.android.ui.navigation

import com.hazel.android.ui.components.CollapsingHeaderState
import com.hazel.android.ui.components.collapsingHeader
import com.hazel.android.ui.components.rememberCollapsingHeader
import com.hazel.android.ui.components.rememberHaptics
import androidx.activity.compose.BackHandler
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.hazel.android.ui.screens.download.HoldToPasteTip
import com.hazel.android.ui.screens.download.LocalTabHolds
import com.hazel.android.ui.screens.download.TabHolds
import com.hazel.android.ui.theme.GlassStyle
import androidx.navigation.NavType
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Download
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.hazel.android.ui.components.HazelBottomBarRoom
import com.hazel.android.ui.components.LocalBottomBarRoom
import com.hazel.android.ui.components.player.PlayerOverlay
import com.hazel.android.ui.components.player.PlayerSession
import com.hazel.android.ui.components.player.rememberPlaybackController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NamedNavArgument
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.hazel.android.R
import com.hazel.android.download.BatchState
import com.hazel.android.download.DownloadState
import com.hazel.android.data.DownloadHistoryRepository
import com.hazel.android.data.DownloadQueueRepository
import com.hazel.android.ui.screens.activity.DownloadActivityScreen
import com.hazel.android.ui.components.HazelBottomBar
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.hazel.android.ui.components.BottomBarItem
import com.hazel.android.update.HazelUpdater
import com.hazel.android.data.SettingsRepository
import kotlinx.coroutines.launch
import com.hazel.android.ui.motion.M3Motion
import com.hazel.android.ui.screens.converter.ConverterScreen
import com.hazel.android.ui.screens.studio.StudioScreen
import com.hazel.android.studio.StudioNotifications
import com.hazel.android.ui.screens.cookies.CookiesScreen
import com.hazel.android.ui.screens.download.DownloadScreen
import com.hazel.android.ui.screens.download.openBatterySettings
import com.hazel.android.ui.screens.history.HistoryScreen
import com.hazel.android.ui.screens.history.HistoryView
import com.hazel.android.ui.screens.preferences.AppearanceScreen
import com.hazel.android.ui.screens.preferences.SponsorScreen
import com.hazel.android.ui.screens.preferences.FetchSettingsScreen
import com.hazel.android.ui.screens.preferences.PreferencesScreen
import com.hazel.android.ui.screens.preferences.StorageCleanupScreen
import com.hazel.android.ui.screens.preferences.StorageLocationsScreen
import com.hazel.android.ui.screens.preferences.ProcessingScreen
import com.hazel.android.ui.screens.preferences.AdvancedScreen
import com.hazel.android.ui.screens.preferences.BackupScreen
import com.hazel.android.ui.screens.preferences.ToolsScreen
import com.hazel.android.ui.screens.preferences.SoftwareUpdateScreen
import com.hazel.android.ui.screens.preferences.HazelUpdateScreen
import com.hazel.android.update.GalleryDlUpdateScreen
import com.hazel.android.update.YtDlpUpdateScreen

sealed class Screen(
    val route: String,
    @param:StringRes val titleRes: Int,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val filledIcon: Int
) {
    data object Download : Screen("download", R.string.nav_home, R.drawable.home, R.drawable.home_filled)
    data object History : Screen("history", R.string.nav_history, R.drawable.downloads_tab, R.drawable.downloads_tab_filled)
    data object Gallery : Screen("gallery", R.string.nav_gallery, R.drawable.gallery_tab, R.drawable.gallery_tab_filled)
    // Route and icons keep the old "queue" names: shortcuts, widgets and notification routes open it by them.
    data object DownloadActivity : Screen("queue", R.string.nav_activity, R.drawable.queue_tab, R.drawable.queue_tab_filled)
    data object Preferences : Screen("preferences", R.string.nav_preferences, R.drawable.preferences_tab, R.drawable.preferences_tab_filled)
}

private val bottomNavItems = listOf(
    Screen.Download,
    Screen.Gallery,
    Screen.History,
    Screen.DownloadActivity,
    Screen.Preferences,
)

private val tabRoutes = bottomNavItems.map { it.route }.toSet()

/** Studio, on the saved export a notice was about when there is one. */
private const val STUDIO_ROUTE = "${StudioNotifications.ROUTE}?${StudioNotifications.SAVED}={${StudioNotifications.SAVED}}"

private const val DOC_PAGE_ROUTE = "docs/{page}?version={version}"

/** Studio's own row of tools at its foot. */
private val STUDIO_TOOLS_ROOM = 84.dp

/** Screens shown without the bottom bar. */
private val subScreenRoutes = setOf(
    "notifications",
    "storage_locations", "appearance", "tools", "converter", "update", "cookies", "fetch_settings", "search_playback", "storage_cleanup", "sponsor", "software_update", "hazel_update", "ytdlp_update", "gallery_dl_update", "runtimes",
    "processing", "advanced", "proxy", "gallery_settings", "app_settings", "media_settings", "trimmer", "lyrics_tool", "clean_metadata", "share_menu", "lyrics_settings",
    "tags_settings", STUDIO_ROUTE
)

/**
 * A destination that keeps the room for the bottom bar itself. The room moves with the
 * screen, so a screen leaving or arriving never changes size while the bar comes or goes.
 * A tab runs on under the floating bar and keeps [LocalBottomBarRoom] clear inside instead.
 */
private fun NavGraphBuilder.screen(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit
) = composable(route, arguments) { entry ->
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val room = navBarBottom + if (route in subScreenRoutes) 0.dp else HazelBottomBarRoom
    if (route in tabRoutes) {
        CompositionLocalProvider(LocalBottomBarRoom provides room) {
            Box(modifier = Modifier.fillMaxSize()) { content(entry) }
        }
    } else {
        Box(modifier = Modifier.fillMaxSize().padding(bottom = room)) { content(entry) }
    }
}

/** True when both ends of the move are bottom bar tabs, which are peers rather than a step deeper. */
private fun androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.isTabSwitch(): Boolean =
    initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigation(
    pendingShares: List<com.hazel.android.HazelActivity.SharedLink> = emptyList(),
    pendingFailure: com.hazel.android.download.FailureNotice? = null,
    pendingRoute: String? = null,
    onPendingRouteConsumed: () -> Unit = {},
    onPendingFailureConsumed: () -> Unit = {},
    onSharesConsumed: () -> Unit = {},
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    accentName: String,
    onAccentChanged: (String) -> Unit,
    glassEnabled: Boolean,
    onToggleGlass: () -> Unit,
    glassStyle: GlassStyle,
    onGlassStyleChanged: (GlassStyle) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val incognito by remember(context) { SettingsRepository.getIncognito(context) }.collectAsState(initial = false)
    val hazelUpdateAvailable by remember(context) { SettingsRepository.getHazelUpdateAvailable(context) }.collectAsState(initial = false)

    val navController = rememberNavController()

    // The queue tab a notification asked for, after the '#' of its route.
    var queueTab by remember { mutableStateOf<String?>(null) }

    // Handle deep navigation triggered from shortcuts, the share overlay and notifications

    LaunchedEffect(pendingRoute) {
        pendingRoute?.let { target ->
            val route = target.substringBefore('#')
            target.substringAfter('#', "").takeIf { it.isNotEmpty() }?.let { queueTab = it }
            // A tab is opened the way the bottom bar opens it. Pushed as a plain screen, it
            // sat on top of Home, and Home's own button then restored that same stack with
            // the tab still on top of it, so pressing Home seemed to do nothing.
            if (bottomNavItems.any { it.route == route }) {
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            } else {
                // The route comes from an intent extra any app can send: an unknown one is ignored.
                try {
                    // Studio is reached from its notices and widget while it may already be open, under another
                    // tool even. Its edit has one editor, so that one is gone back to.
                    val studio = route.substringBefore('?') == StudioNotifications.ROUTE
                    if (studio) navController.popBackStack(STUDIO_ROUTE, inclusive = false)
                    navController.navigate(route) { launchSingleTop = studio || route == "clean_metadata" }
                } catch (_: IllegalArgumentException) {
                }
            }
            onPendingRouteConsumed()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isSubScreen = currentRoute in subScreenRoutes

    // Leaving the app from Home with a song in the bubble keeps it open behind, so the song plays on.
    val offline by com.hazel.android.ui.components.player.OfflinePlayback.media.collectAsState()
    val activity = androidx.activity.compose.LocalActivity.current
    BackHandler(
        enabled = offline != null && com.hazel.android.ui.components.player.OfflinePlayback.minimized &&
            currentRoute == Screen.Download.route
    ) { activity?.moveTaskToBack(true) }
    val historyUnseen by remember(context) { DownloadHistoryRepository.hasUnseen(context) }.collectAsState(initial = false)
    LaunchedEffect(currentRoute, historyUnseen) {
        if (historyUnseen && currentRoute == Screen.History.route) DownloadHistoryRepository.markSeen(context)
    }

    val downloadViewModel: com.hazel.android.download.DownloadViewModel =
        remember { com.hazel.android.download.DownloadViewModelHolder.get() }

    // Held above the screens, so the video plays on in the mini player on every screen.
    val playerSession = remember { PlayerSession() }
    val playInBackground by remember(context) { SettingsRepository.getPlayInBackground(context) }
        .collectAsState(initial = false)
    val playback = playerSession.playingUrl?.let { url ->
        rememberPlaybackController(url, background = playInBackground, metadata = {
            (downloadViewModel.state.value.results.firstOrNull { it.url == url }
                ?: playerSession.external?.takeIf { it.url == url })
                ?.let(com.hazel.android.download.playback.BackgroundPlayback::metadataOf)
        })
    }
    LaunchedEffect(playerSession) {
        com.hazel.android.ui.components.player.PlayRequests.next.collect { info ->
            if (info != null) {
                playerSession.playLarge(info)
                com.hazel.android.ui.components.player.PlayRequests.consumed()
            }
        }
    }

    // A download that could not reach its folder (an SD card taken out, full or no longer
    // granting access) is reported wherever the user is in the app, including after it ran
    // in the background or was started from the share sheet. Only this field is watched,
    // so download progress does not recompose the whole app.
    val saveFallback by remember(downloadViewModel) {
        downloadViewModel.state
            .map { it.saveFallback }
            .distinctUntilChanged()
    }.collectAsState(initial = null)
    saveFallback?.let { fallback ->
        com.hazel.android.ui.screens.download.SaveFallbackDialog(
            wanted = fallback.wanted,
            savedTo = fallback.savedTo,
            titles = fallback.titles,
            inApp = fallback.inApp,
            onDismiss = downloadViewModel::clearSaveFallback
        )
    }

    val openTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // The tab whose header has its tools open. Any other place closes them.
    var toolsOn by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(currentRoute) { if (currentRoute != null && currentRoute != toolsOn) toolsOn = null }
    val closeTools = remember { { toolsOn = null } }

    // What holding the open tab does, given by its screen: Home and Gallery paste.
    val tabHolds = remember { TabHolds() }

    // The header is part of the home and gallery screens and moves with them. The other screens carry
    // their own headings. Incognito goes with it: what it changes is what a download records, which is
    // decided there and nowhere else.
    val withHeader: @Composable (String, @Composable (CollapsingHeaderState) -> Unit) -> Unit = { route, content ->
        val header = rememberCollapsingHeader()
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.collapsingHeader(header, 0)) {
                HomeHeader(
                    header = header,
                    open = toolsOn == route,
                    onOpen = { toolsOn = if (it) route else null },
                    incognito = incognito,
                    onIncognito = { on -> scope.launch { SettingsRepository.setIncognito(context, on) } },
                    update = !HazelUpdater.isFdroid() && hazelUpdateAvailable,
                    // The app's own theme, which can differ from the system's.
                    dark = isDarkTheme,
                    onUpdate = { navController.navigate("hazel_update") },
                    onTool = { navController.navigate(it) { launchSingleTop = true } }
                )
            }
            // On the content alone, so the tools' own scrolling moves nothing else.
            Box(modifier = Modifier.weight(1f).nestedScroll(header).nestedScroll(rememberToolsCloser(closeTools))) {
                CompositionLocalProvider(LocalTabHolds provides tabHolds) { content(header) }
            }
            // Below the content and only now, so Back closes this before anything else.
            if (toolsOn == route) BackHandler(onBack = closeTools)
        }
    }

    // The frosted tabs. Nothing is captured for them while the blur is off.
    val screenBehind = rememberHazeState()
    val tabBlur by remember(context) { SettingsRepository.isTabBlur(context) }.collectAsState(initial = false)
    // A web view flickers when captured. Visible entries also cover the way in and out.
    val webPageShown by remember(navController) {
        navController.visibleEntries
            .map { entries -> entries.any { it.destination.route == DOC_PAGE_ROUTE } }
            .distinctUntilChanged()
    }.collectAsState(initial = false)
    val frosted = tabBlur && !webPageShown

    // Lit while anything is downloading, paused part way or waiting its turn, so the queue is found
    // without having to go and look. Only the answer is watched: progress never redraws the bar.
    val queueBusy by remember(context, downloadViewModel) {
        combine(
            downloadViewModel.state.map { it.keepsQueueBusy() },
            DownloadQueueRepository.getQueue(context).map { it.isNotEmpty() },
            com.hazel.android.gallery.queue.GalleryQueue.jobs.map { it.isNotEmpty() }
        ) { running, saved, gallery -> running || saved || gallery }.distinctUntilChanged()
    }.collectAsState(
        initial = downloadViewModel.state.value.keepsQueueBusy() || com.hazel.android.gallery.queue.GalleryQueue.jobs.value.isNotEmpty()
    )

    Scaffold(
        bottomBar = {
            AnimatedVisibility(
                visible = !isSubScreen,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                val currentDestination = navBackStackEntry?.destination
                HazelBottomBar(
                    items = bottomNavItems.map { screen ->
                        BottomBarItem(
                            route = screen.route,
                            icon = screen.icon,
                            filledIcon = screen.filledIcon,
                            label = screen.titleRes,
                            showDot = currentDestination?.route != screen.route && when (screen) {
                                Screen.DownloadActivity -> queueBusy
                                Screen.History -> historyUnseen
                                else -> false
                            },
                            onHold = tabHolds[screen.route],
                            holdLabel = R.string.search_paste
                        )
                    },
                    selectedRoute = bottomNavItems.firstOrNull { screen ->
                        currentDestination?.hierarchy?.any { it.route == screen.route } == true
                    }?.route,
                    blur = screenBehind.takeIf { frosted },
                    onSelect = { item ->
                        navController.navigate(item.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        val historyScreen: @Composable (HistoryView) -> Unit = { view ->
            val haptics = rememberHaptics()
            HistoryScreen(
                view = view,
                onOpenView = { target -> scope.launch { SettingsRepository.setHistoryView(context, target.name) } },
                onOpenTags = { navController.navigate("tags_settings") },
                onTrim = { entry ->
                    com.hazel.android.ui.screens.preferences.ToolLaunch.trim = android.net.Uri.parse(entry.fileUri)
                    navController.navigate("trimmer")
                },
                onStudio = { entries ->
                    com.hazel.android.ui.screens.preferences.ToolLaunch.studio =
                        entries.map { com.hazel.android.studio.StudioPick(android.net.Uri.parse(it.fileUri), it.id) }
                    navController.popBackStack(STUDIO_ROUTE, inclusive = false)
                    navController.navigate(StudioNotifications.ROUTE) { launchSingleTop = true }
                },
                onConvert = { entry ->
                    com.hazel.android.ui.screens.preferences.ToolLaunch.convert = android.net.Uri.parse(entry.fileUri)
                    navController.navigate("converter")
                },
                onLyrics = { entry ->
                    com.hazel.android.ui.screens.preferences.ToolLaunch.lyrics = android.net.Uri.parse(entry.fileUri) to entry.url
                    navController.navigate("lyrics_tool")
                },
                onOpenRunning = {
                    queueTab = "running"
                    openTab(Screen.DownloadActivity.route)
                },
                onDownloadAgain = { entry ->
                    if (entry.isGallery) {
                        com.hazel.android.ui.screens.history.saveGalleryAgain(context, entry.url)
                    } else {
                        downloadViewModel.instantDownload(context, entry.url, audioOnlyOverride = !entry.isVideo, checkRepeats = false)
                        haptics.confirm()
                    }
                },
                onFetchAgain = { entry ->
                    // Read again by the engine that saved it: gallery-dl files on the Gallery tab.
                    if (entry.isGallery) {
                        com.hazel.android.gallery.GalleryRequests.send(
                            com.hazel.android.gallery.GalleryRequest.Links(listOf(entry.url))
                        )
                        openTab(Screen.Gallery.route)
                    } else {
                        // Read the way a shared link is, then shown on Home, where its sheet opens.
                        downloadViewModel.onUrlChange(entry.url)
                        downloadViewModel.fetchAll(listOf(entry.url))
                        openTab(Screen.Download.route)
                    }
                }
            )
        }

        NavHost(
            navController = navController,
            startDestination = Screen.Download.route,
            modifier = (if (frosted) Modifier.hazeSource(screenBehind) else Modifier).padding(
                start = innerPadding.calculateStartPadding(layoutDirection),
                top = innerPadding.calculateTopPadding(),
                end = innerPadding.calculateEndPadding(layoutDirection)
            ),
            enterTransition = { if (isTabSwitch()) M3Motion.tabEnter() else M3Motion.forwardEnter() },
            exitTransition = { if (isTabSwitch()) M3Motion.tabExit() else M3Motion.forwardExit() },
            popEnterTransition = { if (isTabSwitch()) M3Motion.tabEnter() else M3Motion.backEnter() },
            popExitTransition = { if (isTabSwitch()) M3Motion.tabExit() else M3Motion.backExit() }
        ) {
            screen(Screen.Download.route) {
                withHeader(Screen.Download.route) { header ->
                    DownloadScreen(
                        pendingShares = pendingShares,
                        pendingFailure = pendingFailure,
                        onPendingFailureConsumed = onPendingFailureConsumed,
                        onSharesConsumed = onSharesConsumed,
                        header = header,
                        downloadViewModel = downloadViewModel,
                        playerSession = playerSession,
                        playback = playback,
                        onOpenGallery = { openTab(Screen.Gallery.route) },
                        onOpenShareMenu = { navController.navigate("share_menu") },
                        onOpenQueue = {
                            navController.navigate(Screen.DownloadActivity.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
            screen(Screen.History.route) {
                val savedView by remember(context) { SettingsRepository.getHistoryView(context) }.collectAsState(initial = null)
                savedView?.let(HistoryView::of)?.let { view ->
                    BackHandler(enabled = view != HistoryView.ALL) {
                        scope.launch { SettingsRepository.setHistoryView(context, HistoryView.ALL.name) }
                    }
                    key(view) { historyScreen(view) }
                }
            }
            screen(Screen.Gallery.route) {
                withHeader(Screen.Gallery.route) { header ->
                    com.hazel.android.ui.screens.gallery.GalleryScreen(
                        header = header,
                        onOpenImageSettings = { navController.navigate("gallery_settings") { launchSingleTop = true } },
                        onVideoLinks = { links ->
                            downloadViewModel.fetchAll(links)
                            openTab(Screen.Download.route)
                        },
                        onVideoSearch = { query, source ->
                            downloadViewModel.search(query, source)
                            openTab(Screen.Download.route)
                        }
                    )
                }
            }
            screen(Screen.DownloadActivity.route) {
                DownloadActivityScreen(
                    downloadViewModel = downloadViewModel,
                    openTab = queueTab,
                    onTabOpened = { queueTab = null },
                    onOpenCookies = { navController.navigate("cookies") }
                )
            }
            screen(Screen.Preferences.route) {
                PreferencesScreen(
                    onNavigateToAppSettings = { navController.navigate("app_settings") },
                    onNavigateToMediaSettings = { navController.navigate("media_settings") },
                    onNavigateToGallerySettings = { navController.navigate("gallery_settings") },
                    onNavigateToStorageLocations = { navController.navigate("storage_locations") },
                    onNavigateToCookies = { navController.navigate("cookies") },
                    onNavigateToTools = { navController.navigate("tools") },
                    onNavigateToStorageCleanup = { navController.navigate("storage_cleanup") },
                    onNavigateToShareMenu = { navController.navigate("share_menu") },
                    onNavigateToUpdate = { navController.navigate("software_update") },
                    onNavigateToSponsor = { navController.navigate("sponsor") },
                    onNavigateToBackup = { navController.navigate("backup") },
                    onNavigateToDocumentation = { navController.navigate("docs") },
                    onNavigateToSettingsSearch = { navController.navigate("settings_search") },
                    onOpenBatterySettings = { openBatterySettings(context) },
                    onOpenGitHub = { navController.navigate("docs/${com.hazel.android.ui.screens.preferences.DocPage.GITHUB.name}") }
                )
            }
            screen("app_settings") {
                com.hazel.android.ui.screens.preferences.AppSettingsScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToAppearance = { navController.navigate("appearance") },
                    onNavigateToNotifications = { navController.navigate("notifications") }
                )
            }
            screen("share_menu") {
                com.hazel.android.ui.screens.preferences.ShareMenuScreen(onBack = { navController.popBackStack() })
            }
            screen("notifications") {
                com.hazel.android.ui.screens.preferences.NotificationsScreen(onBack = { navController.popBackStack() })
            }
            screen("media_settings") {
                com.hazel.android.ui.screens.preferences.MediaSettingsScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToFetchSettings = { navController.navigate("fetch_settings") },
                    onNavigateToSearchPlayback = { navController.navigate("search_playback") },
                    onNavigateToAdvanced = { navController.navigate("advanced") },
                    onNavigateToProcessing = { navController.navigate("processing") },
                    onNavigateToLyrics = { navController.navigate("lyrics_settings") }
                )
            }
            screen("lyrics_settings") {
                com.hazel.android.ui.screens.preferences.LyricsSettingsScreen(onBack = { navController.popBackStack() })
            }
            screen("settings_search") {
                com.hazel.android.ui.screens.preferences.SettingsSearchScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { route -> navController.navigate(route) },
                    onOpenBatterySettings = { openBatterySettings(context) }
                )
            }
            screen("docs") {
                com.hazel.android.ui.screens.preferences.DocumentationScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { page -> navController.navigate("docs/${page.name}") },
                    onOpenBatterySettings = { openBatterySettings(context) },
                    onOpenShareMenu = { navController.navigate("share_menu") }
                )
            }
            screen(
                DOC_PAGE_ROUTE,
                arguments = listOf(navArgument("version") { type = NavType.StringType; nullable = true; defaultValue = null })
            ) { entry ->
                val page = com.hazel.android.ui.screens.preferences.DocPage.fromName(entry.arguments?.getString("page"))
                val version = entry.arguments?.getString("version")
                if (page == com.hazel.android.ui.screens.preferences.DocPage.RELEASES && version == null) {
                    com.hazel.android.ui.screens.preferences.ReleaseNotesScreen(
                        onBack = { navController.popBackStack() },
                        onOpen = { navController.navigate("docs/${page.name}?version=${android.net.Uri.encode(it)}") }
                    )
                } else com.hazel.android.ui.screens.preferences.DocumentationPageScreen(
                    page = page,
                    onBack = { navController.popBackStack() },
                    version = version
                )
            }
            screen("cookies") {
                CookiesScreen(onBack = { navController.popBackStack() })
            }
            screen("storage_cleanup") {
                StorageCleanupScreen(onBack = { navController.popBackStack() })
            }
            screen("fetch_settings") {
                FetchSettingsScreen(onBack = { navController.popBackStack() })
            }
            screen("search_playback") {
                com.hazel.android.ui.screens.preferences.SearchPlaybackSettingsScreen(onBack = { navController.popBackStack() })
            }
            screen("sponsor") {
                SponsorScreen(
                    onBack = { navController.popBackStack() },
                    onOpenGitHub = { navController.navigate("docs/${com.hazel.android.ui.screens.preferences.DocPage.GITHUB.name}") }
                )
            }

            screen("processing") {
                ProcessingScreen(onBack = { navController.popBackStack() })
            }
            screen("advanced") {
                AdvancedScreen(
                    onBack = { navController.popBackStack() },
                    onOpenProxy = { navController.navigate("proxy") }
                )
            }
            screen("proxy") {
                com.hazel.android.ui.screens.preferences.ProxyScreen(onBack = { navController.popBackStack() })
            }
            screen("backup") {
                BackupScreen(onBack = { navController.popBackStack() })
            }
            screen("gallery_settings") {
                com.hazel.android.ui.screens.preferences.GallerySettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenCookies = { navController.navigate("cookies") },
                    onOpenProxy = { navController.navigate("proxy") }
                )
            }
            screen("storage_locations") {
                StorageLocationsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTags = { navController.navigate("tags_settings") }
                )
            }
            screen("tags_settings") {
                com.hazel.android.ui.screens.preferences.TagsScreen(onBack = { navController.popBackStack() })
            }
            screen("appearance") {
                AppearanceScreen(
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme,
                    accentName = accentName,
                    onAccentChanged = onAccentChanged,
                    glassEnabled = glassEnabled,
                    onToggleGlass = onToggleGlass,
                    glassStyle = glassStyle,
                    onGlassStyleChanged = onGlassStyleChanged,
                    onBack = { navController.popBackStack() }
                )
            }
            screen("tools") {
                ToolsScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToStudio = { navController.navigate(StudioNotifications.ROUTE) },
                    onNavigateToConverter = { navController.navigate("converter") },
                    onNavigateToTrimmer = { navController.navigate("trimmer") },
                    onNavigateToLyricsTool = { navController.navigate("lyrics_tool") },
                    onNavigateToCleanMetadata = { navController.navigate("clean_metadata") }
                )
            }
            screen("clean_metadata") {
                com.hazel.android.ui.screens.preferences.CleanMetadataScreen(onBack = { navController.popBackStack() })
            }
            screen("lyrics_tool") {
                com.hazel.android.ui.screens.preferences.LyricsToolScreen(onBack = { navController.popBackStack() })
            }
            screen("trimmer") {
                com.hazel.android.ui.screens.preferences.TrimmerScreen(onBack = { navController.popBackStack() })
            }
            screen(
                STUDIO_ROUTE,
                arguments = listOf(navArgument(StudioNotifications.SAVED) { type = NavType.LongType; defaultValue = 0L })
            ) { entry ->
                StudioScreen(
                    saved = entry.arguments?.getLong(StudioNotifications.SAVED)?.takeIf { it != 0L },
                    onBack = { navController.popBackStack() }
                )
            }
            screen("converter") {
                ConverterScreen(onBack = { navController.popBackStack() })
            }
            screen("software_update") {
                SoftwareUpdateScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToHazelUpdate = { navController.navigate("hazel_update") },
                    onNavigateToYtDlpUpdate = { navController.navigate("ytdlp_update") },
                    onNavigateToGalleryDlUpdate = { navController.navigate("gallery_dl_update") },
                    onNavigateToRuntimes = { navController.navigate("runtimes") },
                    onOpenWhatsNew = { version ->
                        navController.navigate(
                            "docs/${com.hazel.android.ui.screens.preferences.DocPage.CHANGELOG.name}?version=${android.net.Uri.encode(version)}"
                        )
                    }
                )
            }
            screen("hazel_update") {
                HazelUpdateScreen(
                    onBack = { navController.popBackStack() },
                    onOpenWhatsNew = { version ->
                        navController.navigate(
                            "docs/${com.hazel.android.ui.screens.preferences.DocPage.CHANGELOG.name}?version=${android.net.Uri.encode(version)}"
                        )
                    }
                )
            }
            screen("ytdlp_update") {
                YtDlpUpdateScreen(onBack = { navController.popBackStack() })
            }
            screen("gallery_dl_update") {
                GalleryDlUpdateScreen(onBack = { navController.popBackStack() })
            }
            screen("runtimes") {
                com.hazel.android.ui.screens.preferences.RuntimesScreen(onBack = { navController.popBackStack() })
            }
            screen("update") {
                SoftwareUpdateScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToHazelUpdate = { navController.navigate("hazel_update") },
                    onNavigateToYtDlpUpdate = { navController.navigate("ytdlp_update") },
                    onNavigateToGalleryDlUpdate = { navController.navigate("gallery_dl_update") },
                    onNavigateToRuntimes = { navController.navigate("runtimes") },
                    onOpenWhatsNew = { version ->
                        navController.navigate(
                            "docs/${com.hazel.android.ui.screens.preferences.DocPage.CHANGELOG.name}?version=${android.net.Uri.encode(version)}"
                        )
                    }
                )
            }
        }

        if (playerSession.playingUrl != null) {
            PlayerLayer(
                session = playerSession,
                playback = playback,
                downloadViewModel = downloadViewModel,
                onDownload = {
                    playerSession.sheetRequested = true
                    if (currentRoute != Screen.Download.route) openTab(Screen.Download.route)
                },
                modifier = Modifier.padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = navBarBottom + if (isSubScreen) 0.dp else HazelBottomBarRoom
                )
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = navBarBottom + (if (isSubScreen) 0.dp else HazelBottomBarRoom) + 16.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            com.hazel.android.ui.screens.download.AppToastHost()
        }

        if (currentRoute == Screen.Download.route || currentRoute == Screen.Gallery.route) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = navBarBottom + HazelBottomBarRoom + 12.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                HoldToPasteTip(
                    index = bottomNavItems.indexOfFirst { it.route == currentRoute },
                    count = bottomNavItems.size,
                    ready = tabHolds[currentRoute] != null
                )
            }
        }
    }

    // A saved file playing in Hazel; Home's player stops, so only one plays at a time.
    val onlinePlaying = playerSession.playingUrl != null
    LaunchedEffect(onlinePlaying) { if (onlinePlaying) com.hazel.android.ui.components.player.OfflinePlayback.close() }
    offline?.let { media ->
        val saved = com.hazel.android.ui.components.player.OfflinePlayback
        LaunchedEffect(saved.playId) { playerSession.stop() }
        key(saved.playId) {
            com.hazel.android.ui.components.player.OfflinePlayer(
                media = media,
                onClose = saved::close,
                songs = saved.songs,
                minimize = com.hazel.android.ui.components.player.MusicMinimize(
                    minimized = saved.minimized,
                    bottomRoom = when {
                        currentRoute == STUDIO_ROUTE -> STUDIO_TOOLS_ROOM
                        isSubScreen -> 0.dp
                        else -> HazelBottomBarRoom
                    },
                    onMinimize = saved::minimize,
                    onExpand = saved::expand
                )
            )
        }
    }
}

/** The player's views over every screen. Only the results are watched, so download progress does not recompose it. */
@Composable
private fun PlayerLayer(
    session: PlayerSession,
    playback: com.hazel.android.download.playback.PlaybackController?,
    downloadViewModel: com.hazel.android.download.DownloadViewModel,
    onDownload: () -> Unit,
    modifier: Modifier
) {
    val results by remember(downloadViewModel) {
        downloadViewModel.state.map { it.results }.distinctUntilChanged()
    }.collectAsState(initial = downloadViewModel.state.value.results)
    PlayerOverlay(
        session = session,
        playback = playback,
        results = results,
        onDownload = { info ->
            downloadViewModel.selectResult(info)
            downloadViewModel.resolveFormats(info)
            onDownload()
        },
        modifier = modifier
    )
}

private fun DownloadState.keepsQueueBusy(): Boolean = isDownloading || batch.any {
    it.state == BatchState.DOWNLOADING || it.state == BatchState.PAUSED || it.state == BatchState.QUEUED
}
