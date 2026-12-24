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

package com.hazel.android.ui.share

import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import androidx.lifecycle.lifecycleScope
import com.hazel.android.ui.components.heldWhileLeaving
import com.hazel.android.ui.components.SheetLeave
import com.hazel.android.ui.components.LocalSheetLeave
import com.hazel.android.ui.components.player.PlayRequests
import com.hazel.android.ui.components.player.canStream
import com.hazel.android.ui.components.HapticGate
import com.hazel.android.ui.components.rememberHaptics
import com.hazel.android.ui.theme.toGlass
import com.hazel.android.ui.theme.glassPalette
import com.hazel.android.ui.theme.LocalGlassPalette
import com.hazel.android.ui.theme.GlassStyle
import com.hazel.android.ui.theme.LocalGlass
import com.hazel.android.ui.theme.LocalDarkTheme
import com.hazel.android.ui.theme.LocalGlassSolid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.hazel.android.ui.screens.download.rememberListedRecords
import com.hazel.android.ui.screens.download.rememberRepeatChoice
import com.hazel.android.ui.screens.download.rememberRepeatGuard
import com.hazel.android.ui.screens.download.rememberSaveDirPicker
import com.hazel.android.ui.screens.download.rememberSheetOptions
import androidx.compose.ui.res.stringResource
import com.hazel.android.download.RepeatChoice
import com.hazel.android.download.GenericFormats
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.hazel.android.HazelApp
import com.hazel.android.R
import com.hazel.android.data.SearchHistoryKind
import com.hazel.android.data.SearchHistoryRepository
import com.hazel.android.data.SaveDirs
import com.hazel.android.data.SettingsRepository
import com.hazel.android.download.DownloadViewModelHolder
import com.hazel.android.download.MediaInfo
import com.hazel.android.ui.screens.cookies.CookieWebViewActivity
import com.hazel.android.ui.screens.download.FormatSheet
import com.hazel.android.ui.screens.download.NoResultsDialog
import com.hazel.android.ui.screens.download.batch.BatchDownloadSheet
import com.hazel.android.ui.theme.AccentColors
import com.hazel.android.ui.theme.HazelTypography
import com.hazel.android.util.AppLocale
import com.hazel.android.util.MediaStoreHelper
import com.hazel.android.util.StoragePaths
import com.hazel.android.util.UrlExtractor
import com.hazel.android.util.copyToClipboard
import com.hazel.android.util.siteRootOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.hazel.android.gallery.queue.GalleryDownloadRequest
import com.hazel.android.gallery.queue.GalleryQueue

/** The share targets, told apart by the component they were launched through. */
private enum class ShareMode { VIDEO, INSTANT_VIDEO, INSTANT_AUDIO, GALLERY, INSTANT_GALLERY }

/**
 * Builds a dark-only color scheme using the user's selected accent color.
 * The overlay always renders in dark mode regardless of system setting,
 * but picks up the user's accent from Settings.
 */
private fun overlayColorScheme(accentName: String): androidx.compose.material3.ColorScheme {
    val accent = AccentColors.find { it.name == accentName } ?: AccentColors.first()
    return darkColorScheme(
        primary = accent.dark,
        onPrimary = androidx.compose.ui.graphics.Color(0xFF0A0A0A),
        primaryContainer = accent.containerDark,
        onPrimaryContainer = accent.dark,
        secondary = accent.dark.copy(alpha = 0.8f),
        onSecondary = androidx.compose.ui.graphics.Color(0xFF0A0A0A),
        secondaryContainer = accent.containerDark,
        onSecondaryContainer = accent.dark,
        tertiary = accent.dark,
        tertiaryContainer = accent.containerDark,
        onTertiaryContainer = accent.dark,
        inversePrimary = accent.light,
        surfaceTint = accent.dark,
        background = androidx.compose.ui.graphics.Color(0xFF0A0A0A),
        onBackground = androidx.compose.ui.graphics.Color(0xFFF2F2F0),
        surface = androidx.compose.ui.graphics.Color(0xFF141414),
        onSurface = androidx.compose.ui.graphics.Color(0xFFF2F2F0),
        surfaceVariant = androidx.compose.ui.graphics.Color(0xFF1A1A1A),
        onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFB8B8B4),
        outline = androidx.compose.ui.graphics.Color(0xFF2C2C2C),
        outlineVariant = androidx.compose.ui.graphics.Color(0xFF1F1F1F),
        surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFF000000),
        surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF0A0A0A),
        surfaceContainer = androidx.compose.ui.graphics.Color(0xFF141414),
        surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF1E1E1E),
        surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF262626),
        // Set as the app sets it; left to Material, an error here was a pale pink.
        error = com.hazel.android.ui.theme.ErrorRed,
        onError = androidx.compose.ui.graphics.Color.White
    )
}

@Composable
private fun OverlayTheme(accentName: String, glass: Boolean, style: GlassStyle, content: @Composable () -> Unit) {
    val scheme = overlayColorScheme(accentName).let { if (glass) it.toGlass(dark = true) else it }
    val palette = glassPalette(style, dark = true, accent = scheme.primary)
    CompositionLocalProvider(
        LocalGlass provides glass,
        LocalGlassSolid provides true,
        LocalDarkTheme provides true,
        LocalGlassPalette provides palette
    ) {
        MaterialTheme(colorScheme = scheme, typography = HazelTypography) { HapticGate(content) }
    }
}

/**
 * The share target: a link shared from another app opens its download sheet over that app.
 *
 * The sheet opens at once, on what the link itself says, and fills in as the link is read in
 * the background: title, author, artwork and the full format list. The user never waits on
 * a loading screen. They can set everything up while the read runs, and a download asked
 * for before it finishes starts as soon as it does, with the sheet already gone. A link that
 * turns out to hold a collection moves to the set-of-links sheet instead.
 *
 * The user stays in the app they shared from throughout: the activity is transparent and
 * closes itself once the choice is made.
 */
class ShareOverlayActivity : ComponentActivity() {

    /**
     * The link the sheet is for. A state rather than a local, because the activity is a
     * single instance: a link shared while its sheet is still open, or left in the
     * background, is delivered to [onNewIntent] here rather than opening a sheet of its own.
     */
    private var sharedUrl by mutableStateOf("")

    /**
     * Which share target the link came through. Every target resolves to this class, so the
     * component name is the only place the difference shows. The instant ones do not ask:
     * they download with the saved settings.
     */
    private var mode by mutableStateOf(ShareMode.VIDEO)

    /** The Failed tab's entry this sheet was opened from; what it queues settles that entry. */
    private var retryOf by mutableStateOf<String?>(null)
    /** The failure on the Failed tab this sheet was opened from, for the same link. */
    private var retryFailure by mutableStateOf<Long?>(null)
    /** The files a saved post was kept with, ticked when its sheet opens. */
    private var savedPicks by mutableStateOf<Set<Int>?>(null)

    private var fromApp by mutableStateOf(false)

    /** Lets the open sheet glide out before the overlay closes. */
    private val sheetLeave = SheetLeave { closeOverlay() }
    private var leaveLimit: Job? = null
    /** Starts the sheet over for a link shared while the last one's was on its way out. */
    private var round by mutableIntStateOf(0)

    /** Shared to Hazel Adaptive and not yet handed to the other engine: one engine finding nothing tries the other. */
    private var adaptiveFallback by mutableStateOf(false)

    /** A profile shared to Instant Gallery, while it asks once which sections to save. */
    private var instantProfile by mutableStateOf<com.hazel.android.gallery.GalleryProfile?>(null)

    private fun Intent.shareMode(): ShareMode = if (getBooleanExtra(EXTRA_GALLERY, false)) ShareMode.GALLERY else when (component?.className?.let(com.hazel.android.util.AppIcon::baseName)) {
        INSTANT_ALIAS -> ShareMode.INSTANT_VIDEO
        com.hazel.android.util.AppIcon.INSTANT_AUDIO -> ShareMode.INSTANT_AUDIO
        GALLERY_ALIAS -> ShareMode.GALLERY
        INSTANT_GALLERY_ALIAS -> ShareMode.INSTANT_GALLERY
        else -> ShareMode.VIDEO
    }

    /** The sheet for [url]: the entry's own, or for Hazel Adaptive the engine its link suits. */
    private fun Intent.pickMode(url: String): ShareMode {
        val adaptive = !getBooleanExtra(EXTRA_GALLERY, false) &&
            component?.className?.let(com.hazel.android.util.AppIcon::baseName) == ADAPTIVE_ALIAS
        adaptiveFallback = adaptive
        if (!adaptive) return shareMode()
        return if (AdaptiveShare.startsWithVideo(url)) ShareMode.VIDEO else ShareMode.GALLERY
    }

    private fun Intent.isSaveShare(): Boolean =
        component?.className?.let(com.hazel.android.util.AppIcon::baseName) == com.hazel.android.util.AppIcon.SAVE

    /** Every link in a share to Save to Hazel goes to Saved, for the engine its link suits, read later in the background. */
    private fun saveShared(text: String?) {
        val links = UrlExtractor.extractAll(text)
        if (links.isEmpty()) {
            Toast.makeText(applicationContext, getString(R.string.share_overlay_invalid_link), Toast.LENGTH_SHORT).show()
            return
        }
        com.hazel.android.download.SavedDownloads.save(
            applicationContext,
            links.map { com.hazel.android.data.SavedItem(url = it, gallery = !AdaptiveShare.startsWithVideo(it)) }
        )
    }

    /** Hazel Adaptive's other engine, once: the link is read again there. */
    private fun switchEngine(to: ShareMode) {
        adaptiveFallback = false
        mode = to
        warmEngine()
        if (to == ShareMode.GALLERY) recordLink(sharedUrl)
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    /** A shared link is read next: have its engine loaded for it. */
    private fun warmEngine() {
        if (mode == ShareMode.VIDEO || mode == ShareMode.INSTANT_VIDEO || mode == ShareMode.INSTANT_AUDIO) com.hazel.android.runtime.EngineRuntime.warm(this)
        else com.hazel.android.runtime.EngineSpares.warm(this, com.hazel.android.gallery.GalleryDlEngine.SPARE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Transparent, so the app the link came from stays in view behind the sheet.
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        com.hazel.android.util.PermissionHelper.register(this)
        HazelApp.instance.startLibraryInit()

        val rawText = intent?.getStringExtra(Intent.EXTRA_TEXT) ?: intent?.dataString
        if (intent?.isSaveShare() == true) {
            saveShared(rawText)
            finish()
            return
        }
        if (Build.VERSION.SDK_INT >= 33) {
            com.hazel.android.util.PermissionHelper.ensureNotificationPermission(this)
        }
        val firstUrl = UrlExtractor.extract(rawText)

        if (firstUrl.isNullOrBlank()) {
            Toast.makeText(this, getString(R.string.share_overlay_invalid_link), Toast.LENGTH_SHORT).show()
            closeOverlay()
            return
        }

        sharedUrl = firstUrl
        mode = intent.pickMode(firstUrl)
        retryOf = intent.retryOfFor(firstUrl)
        retryFailure = intent.retryFailureFor(retryOf)
        savedPicks = intent.getIntArrayExtra(EXTRA_SAVED_PICKS)?.toSet()
        fromApp = intent.hasExtra(EXTRA_RETRY_OF) || intent.hasExtra(EXTRA_SAVED_CHAIN)
        warmEngine()
        // Only on a first start: an activity brought back after its process was reclaimed
        // must not download the same link a second time.
        if (savedInstanceState == null) startShare(firstUrl, intent)
        com.hazel.android.update.HazelUpdater.checkFromOverlay(this)

        setContent {
            // Keyed on the link, so a second share delivered to this same sheet starts over
            // on the new link: its read, its placeholder and every choice on the sheet.
            val url = sharedUrl
            key(url, round) {
                val scope = rememberCoroutineScope()
                val downloadViewModel = remember { DownloadViewModelHolder.get() }
                val state by downloadViewModel.state.collectAsState()
                val formatsReading by downloadViewModel.formatsReading.collectAsState()
                val formatReadErrors by downloadViewModel.formatReadErrors.collectAsState()

                val sheetOptions = rememberSheetOptions()
                val options = sheetOptions.current
                val saveDirs by remember(this) { SettingsRepository.getSaveDirs(this) }.collectAsState(initial = SaveDirs())
                val lyricsSettings = com.hazel.android.ui.screens.lyrics.rememberLyricsSettings()
                // The kind whose folder the picker is choosing, set as it opens.
                val accentName by remember(this) { SettingsRepository.getAccentColor(this) }.collectAsState(initial = "Cyan")
                val glass by remember(this) { SettingsRepository.isGlassEnabled(this) }.collectAsState(initial = false)
                val glassStyle by remember(this) { SettingsRepository.getGlassStyle(this) }.collectAsState(initial = GlassStyle.DEFAULT.key)

                // A failure left by an earlier read of this link is not this sheet's answer.
                var readStarted by remember { mutableStateOf(false) }
                LaunchedEffect(url, mode) {
                    // Instant was handed its link in onCreate or onNewIntent, outside the
                    // composition, so closing the dialog cannot cancel it.
                    if (mode != ShareMode.VIDEO) return@LaunchedEffect
                    downloadViewModel.fetchShare(url)
                    readStarted = true
                    val app = applicationContext
                    scope.launch(Dispatchers.IO) {
                        if (!SettingsRepository.getIncognito(app).first()) {
                            SearchHistoryRepository.record(app, url, SearchHistoryKind.MEDIA)
                        }
                    }
                }

                // What the sheet shows before the read comes back: the link, and the generic
                // "best" rows, which are enough to download with.
                val bestVideo = stringResource(R.string.batch_quality_best)
                val bestAudio = stringResource(R.string.audio_quality_best)
                val worst = stringResource(R.string.batch_quality_worst)
                val placeholder = remember(url, bestVideo, bestAudio, worst) {
                    GenericFormats.placeholder(url, bestVideo, bestAudio, worst)
                }

                val pickSaveDir = rememberSaveDirPicker(saveDirs)
                val repeatGuard = rememberRepeatGuard(saveDirs)
                val repeatChoice = rememberRepeatChoice()

                val resetSaveDir: (Boolean) -> Unit = { isVideo ->
                    scope.launch { SettingsRepository.resetSaveDir(this@ShareOverlayActivity, isVideo) }
                }

                // Signing in from the failure dialog reads the link again with the new cookies.
                var galleryReread by remember { mutableIntStateOf(0) }
                val signInLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
                    if (mode == ShareMode.VIDEO) downloadViewModel.fetchShare(url) else galleryReread++
                }

                // Opened from the Failed tab: its log stays one tap away on the sheet. Nothing is read otherwise.
                val failedLink = retryOf
                val failedId = retryFailure
                val failedEntry by produceState<com.hazel.android.data.FailedDownload?>(null, failedLink, failedId) {
                    val link = failedLink ?: return@produceState
                    com.hazel.android.data.FailedDownloadRepository.getFailed(applicationContext)
                        .catch { android.util.Log.w("HazelShare", "Could not read the failed list", it) }
                        .collect { list -> value = list.firstOrNull { it.id == failedId } ?: list.firstOrNull { it.url == link } }
                }
                var showLog by remember { mutableStateOf(false) }
                // Kept stable: a new lambda each pass would redraw every sheet reading it.
                val openLog = remember { { showLog = true } }

                OverlayTheme(accentName, glass, GlassStyle.fromKey(glassStyle)) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.hazel.android.ui.screens.download.LocalFailureLog provides openLog.takeIf { failedEntry != null },
                        LocalSheetLeave provides sheetLeave
                    ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val readHere = readStarted && state.url == url
                        val results = heldWhileLeaving(if (readHere) state.results else emptyList())
                        val listed = rememberListedRecords(results)
                        val failure = heldWhileLeaving(state.errorLog?.takeIf { readHere && !state.isFetching })
                        // Hazel Adaptive: yt-dlp found no video, so gallery-dl reads the link instead.
                        val toGallery = failure != null && mode == ShareMode.VIDEO && adaptiveFallback && AdaptiveShare.videoMissed(failure)
                        LaunchedEffect(toGallery) {
                            if (!toGallery) return@LaunchedEffect
                            downloadViewModel.clearErrorLog()
                            readStarted = false
                            switchEngine(ShareMode.GALLERY)
                        }
                        // The failure dialog offers its own sign-in, so only one dialog shows.
                        if (failure == null) com.hazel.android.ui.screens.download.SignInPrompt(downloadViewModel)
                        if (toGallery) return@Box
                        // A link on the failed list that fails to read again keeps its entry,
                        // with this attempt's log in place of the last one.
                        LaunchedEffect(failure) {
                            val log = failure ?: return@LaunchedEffect
                            val tapped = retryFailure
                            if (tapped != null && com.hazel.android.data.FailedDownloadRepository.refreshLogOf(applicationContext, tapped, url, log)) return@LaunchedEffect
                            com.hazel.android.data.FailedDownloadRepository.recordRead(
                                applicationContext,
                                com.hazel.android.data.FailedDownload(url = url, title = url, author = "", thumbnail = null, isVideo = true, errorLog = log)
                            )
                        }

                        when {
                            mode == ShareMode.GALLERY -> GalleryShareContent(
                                url = url,
                                reread = galleryReread,
                                picks = savedPicks,
                                onPlay = if (fromApp) { { item -> PlayRequests.play(item); closeOverlay() } } else null,
                                onQueued = { requests, videos ->
                                    requests.forEach { request -> queueGallery { request.copy(retryOf = retryOf ?: request.retryOf) } }
                                    if (requests.isNotEmpty() || videos != null) settleTappedFailure(url)
                                    // Kept open until the videos are queued, so their download starts in the foreground.
                                    scope.launch {
                                        videos?.join()
                                        leaveOverlay()
                                    }
                                },
                                onTune = { openInApp("gallery_settings") },
                                onClose = { leaveOverlay() },
                                // Hazel Adaptive: gallery-dl has nothing here, so yt-dlp reads the link instead.
                                onNothing = if (adaptiveFallback) {
                                    { switchEngine(ShareMode.VIDEO) }
                                } else null
                            )

                            mode == ShareMode.INSTANT_GALLERY && instantProfile != null -> instantProfile?.let { profile ->
                                ProfileAskSheet(
                                    profile = profile,
                                    onFetch = { chosen ->
                                        queueProfile(url, profile, chosen)
                                        instantProfile = null
                                    },
                                    onTune = { openInApp("gallery_settings") },
                                    onDismiss = { closeOverlay() }
                                )
                            }

                            // Said by the queue toast; a failure lands in Failed and, for a
                            // video, in a notification, as any background download's does.
                            mode == ShareMode.INSTANT_GALLERY || mode == ShareMode.INSTANT_VIDEO || mode == ShareMode.INSTANT_AUDIO -> {
                                val haptics = rememberHaptics()
                                LaunchedEffect(Unit) {
                                    com.hazel.android.util.HapticSwitch.settle(applicationContext)
                                    haptics.confirm()
                                    closeOverlay()
                                }
                            }

                            failure != null -> NoResultsDialog(
                                message = failure,
                                link = url,
                                canFetchCookies = com.hazel.android.ui.screens.download.isCookieRelated(failure),
                                canContinue = false,
                                canAddCookies = true,
                                rejectOnShow = true,
                                onCopyLog = {
                                    copyToClipboard(this@ShareOverlayActivity, failure)
                                    Toast.makeText(
                                        this@ShareOverlayActivity,
                                        getString(R.string.history_failed_log_copied),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onGetCookies = {
                                    downloadViewModel.clearErrorLog()
                                    signInLauncher.launch(
                                        CookieWebViewActivity.intent(this@ShareOverlayActivity, siteRootOf(url))
                                    )
                                },
                                onContinueAnyway = {},
                                onDismiss = {
                                    downloadViewModel.clearErrorLog()
                                    closeOverlay()
                                }
                            )

                            results.size > 1 -> BatchDownloadSheet(
                                results = results,
                                onDevice = heldWhileLeaving(if (repeatChoice == RepeatChoice.KEEP_BOTH) emptyMap() else listed.present),
                                sourceUrl = url,
                                options = options,
                                onOptionsChange = sheetOptions.change,
                                saveDirs = saveDirs,
                                onPickSaveDir = pickSaveDir,
                                onResetSaveDir = resetSaveDir,
                                onResolveFormats = downloadViewModel::resolveFormats,
                                readingUrls = formatsReading,
                                onRefreshFormats = downloadViewModel::refreshFormats,
                                onRemove = downloadViewModel::removeResult,
                                onDownload = { plans, picks ->
                                    settleTappedFailure(url)
                                    downloadViewModel.startBatch(applicationContext, plans, options.with(picks), saveDirs = saveDirs, sourceUrl = url)
                                    leaveOverlay()
                                },
                                onDismiss = { closeOverlay() },
                                onSave = { plans, picks ->
                                    com.hazel.android.download.SavedDownloads.saveSet(applicationContext, plans, options.with(picks), saveDirs, url)
                                    leaveOverlay()
                                }
                            )

                            else -> {
                                val resolved: MediaInfo? = results.singleOrNull()
                                val info = resolved ?: placeholder
                                LaunchedEffect(info.url, resolved != null) {
                                    if (resolved != null && !resolved.hasResolvedFormats) {
                                        downloadViewModel.resolveFormats(resolved)
                                    }
                                }
                                FormatSheet(
                                    info = info,
                                    lyricsSettings = lyricsSettings,
                                    onPlay = resolved?.takeIf { fromApp && it.canStream }?.let { item ->
                                        { PlayRequests.play(item); closeOverlay() }
                                    },
                                    options = options,
                                    onOptionsChange = sheetOptions.change,
                                    saveDirs = saveDirs,
                                    // The ladder is a full answer on its own, so no skeleton
                                    // stands under it; the header says the link is being read.
                                    isLoadingFormats = resolved != null && info.url in formatsReading,
                                    isReadingLink = resolved == null && state.isFetching,
                                    formatsError = formatReadErrors[info.url],
                                    onRefreshFormats = resolved?.let { item ->
                                        { source, fresh -> downloadViewModel.refreshFormats(listOf(item), source, fresh) }
                                    },
                                    onPickSaveDir = pickSaveDir,
                                    onResetSaveDir = resetSaveDir,
                                    onDownload = { format, audioLanguage, title, author, oneOff ->
                                        repeatGuard.check(resolved ?: info, format.hasVideo, oneOff.hasSection || options.splitByChapters, skipped = ::leaveOverlay) { approved ->
                                            if (resolved != null) {
                                                settleTappedFailure(url)
                                                downloadViewModel.startDownload(
                                                    context = applicationContext,
                                                    format = format,
                                                    options = options.with(oneOff),
                                                    title = title,
                                                    author = author,
                                                    audioLanguage = audioLanguage,
                                                    info = resolved,
                                                    saveDirs = saveDirs
                                                )
                                            } else {
                                                // Not read yet: the choice waits for the read and
                                                // starts the moment it lands.
                                                downloadViewModel.downloadOnceRead(
                                                    context = applicationContext,
                                                    url = url,
                                                    format = format,
                                                    options = options.with(oneOff),
                                                    title = title,
                                                    author = author,
                                                    audioLanguage = audioLanguage,
                                                    treeUri = saveDirs.of(format.hasVideo).uri,
                                                    checkRepeats = !approved,
                                                    onQueued = tappedFailureSettler(url)
                                                )
                                            }
                                            leaveOverlay()
                                        }
                                    },
                                    onDismiss = { closeOverlay() },
                                    onSave = { format, audioLanguage, title, author, oneOff ->
                                        // Not read yet: kept as the link alone, read later in the background.
                                        val item = resolved?.let {
                                            com.hazel.android.download.SavedDownloads.mediaItem(
                                                com.hazel.android.download.DownloadPlan(it, format, title, author, audioLanguage),
                                                options.with(oneOff),
                                                saveDirs.of(format.hasVideo).uri
                                            )
                                        } ?: com.hazel.android.data.SavedItem(url = url, gallery = false)
                                        com.hazel.android.download.SavedDownloads.save(applicationContext, listOf(item))
                                        leaveOverlay()
                                    }
                                )
                            }
                        }
                        failedEntry?.takeIf { showLog }?.let { item ->
                            com.hazel.android.ui.screens.activity.FailureLogSheet(
                                item = item,
                                onCopy = {
                                    copyToClipboard(this@ShareOverlayActivity, listOfNotNull(item.stoppedAt, item.errorLog).joinToString("\n\n"))
                                    Toast.makeText(this@ShareOverlayActivity, getString(R.string.history_failed_log_copied), Toast.LENGTH_SHORT).show()
                                },
                                onCopyUrl = {
                                    copyToClipboard(this@ShareOverlayActivity, item.url)
                                    Toast.makeText(this@ShareOverlayActivity, getString(R.string.sheet_link_copied), Toast.LENGTH_SHORT).show()
                                },
                                onRetry = null,
                                onDismiss = { showLog = false },
                                onSignIn = if (com.hazel.android.ui.screens.download.isCookieRelated(item.errorLog)) {
                                    {
                                        showLog = false
                                        signInLauncher.launch(CookieWebViewActivity.intent(this@ShareOverlayActivity, siteRootOf(item.url)))
                                    }
                                } else null,
                                onCookies = { openInApp("cookies") }
                            )
                        }
                    }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Saved without a sheet; whatever this overlay is showing stays as it was.
        if (intent.isSaveShare()) {
            saveShared(intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.dataString)
            return
        }
        setIntent(intent)
        val url = UrlExtractor.extract(intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.dataString)
        if (url.isNullOrBlank()) {
            Toast.makeText(this, getString(R.string.share_overlay_invalid_link), Toast.LENGTH_SHORT).show()
            return
        }
        mode = intent.pickMode(url)
        retryOf = intent.retryOfFor(url)
        retryFailure = intent.retryFailureFor(retryOf)
        savedPicks = intent.getIntArrayExtra(EXTRA_SAVED_PICKS)?.toSet()
        fromApp = intent.hasExtra(EXTRA_RETRY_OF) || intent.hasExtra(EXTRA_SAVED_CHAIN)
        warmEngine()
        startShare(url, intent)
        if (sheetLeave.leaving) {
            leaveLimit?.cancel()
            sheetLeave.leaving = false
            round++
        }
        sharedUrl = url
    }

    /** Hands an instant share its download, outside the composition so closing cannot cancel it. */
    private fun startShare(url: String, intent: Intent) {
        when (mode) {
            ShareMode.VIDEO -> com.hazel.android.util.AppShortcuts.reportShared(this, com.hazel.android.util.AppIcon.VIDEO)
            ShareMode.INSTANT_VIDEO -> {
                com.hazel.android.util.AppShortcuts.reportShared(this, INSTANT_ALIAS)
                DownloadViewModelHolder.get().instantDownload(this, url, intent.audioOnlyOverride())
            }
            ShareMode.INSTANT_AUDIO -> {
                com.hazel.android.util.AppShortcuts.reportShared(this, com.hazel.android.util.AppIcon.INSTANT_AUDIO)
                DownloadViewModelHolder.get().instantDownload(this, url, audioOnlyOverride = true)
            }
            ShareMode.GALLERY -> recordLink(url)
            ShareMode.INSTANT_GALLERY -> {
                recordLink(url)
                instantProfile = com.hazel.android.gallery.GalleryProfiles.detect(url)
                if (instantProfile != null) return
                val app = applicationContext
                DownloadViewModelHolder.get().announceQueued(app)
                HazelApp.instance.applicationScope.launch {
                    runCatching { com.hazel.android.gallery.queue.InstantGallery.queuePost(app, url, announce = false) }
                        .onFailure { android.util.Log.w("HazelShare", "Could not queue the shared post", it) }
                }
            }
        }
    }

    /** Keeps a shared image link in search history, as the video targets do; never in incognito. */
    private fun recordLink(url: String) {
        val app = applicationContext
        HazelApp.instance.applicationScope.launch(Dispatchers.IO) {
            if (!SettingsRepository.getIncognito(app).first()) SearchHistoryRepository.record(app, url, SearchHistoryKind.GALLERY)
        }
    }

    /**
     * Queues the files of a shared profile's chosen sections, read first so exactly the files a
     * search would list are saved, never a profile's whole history. A section that can't be
     * read is left out and a toast says so.
     */
    private fun queueProfile(url: String, profile: com.hazel.android.gallery.GalleryProfile, sections: List<com.hazel.android.gallery.ProfileSection>) {
        val app = applicationContext
        DownloadViewModelHolder.get().announceQueued(app)
        HazelApp.instance.applicationScope.launch {
            val read = com.hazel.android.gallery.queue.InstantGallery.queueProfile(app, url, profile, sections, announce = false)
            if (read < sections.size) {
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    Toast.makeText(app, R.string.gallery_links_skipped, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun queueGallery(build: suspend (Context) -> GalleryDownloadRequest) {
        val app = applicationContext
        HazelApp.instance.applicationScope.launch {
            runCatching { GalleryQueue.add(app, build(app)) }
                .onFailure { android.util.Log.w("HazelShare", "Could not queue the shared post", it) }
        }
    }

    private fun openInApp(route: String) {
        startActivity(
            Intent(this, com.hazel.android.HazelActivity::class.java)
                .putExtra(com.hazel.android.HazelActivity.EXTRA_NAVIGATE_TO, route)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        closeOverlay()
    }

    companion object {
        /** Closes the overlay even if its sheet never says it is out. */
        private const val LEAVE_LIMIT_MS = 800L

        const val INSTANT_ALIAS = com.hazel.android.util.AppIcon.INSTANT
        const val GALLERY_ALIAS = com.hazel.android.util.AppIcon.GALLERY

        /** Asks for the Hazel Gallery sheet without its share entry, which the user may have hidden. */
        internal const val EXTRA_GALLERY = "hazel.gallery"

        private const val EXTRA_SAVED_PICKS = "hazel.saved_picks"
        /** A saved playlist's sheet with more to follow from the same bulk download. */
        internal const val EXTRA_SAVED_CHAIN = "hazel.saved_chain"

        /** Opens the Hazel Gallery sheet on [url], as sharing it there does; [picks] are the files to start with. */
        fun openGallery(context: Context, url: String, picks: List<Int>? = null) {
            context.startActivity(
                Intent(Intent.ACTION_SEND)
                    .setClass(context, ShareOverlayActivity::class.java)
                    .putExtra(EXTRA_GALLERY, true)
                    .apply { picks?.takeIf { it.isNotEmpty() }?.let { putExtra(EXTRA_SAVED_PICKS, it.toIntArray()) } }
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, url)
                    .putExtra(EXTRA_RETRY_OF, url)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        const val INSTANT_GALLERY_ALIAS = com.hazel.android.util.AppIcon.INSTANT_GALLERY
        const val ADAPTIVE_ALIAS = com.hazel.android.util.AppIcon.ADAPTIVE

        /** Set by the widget's Audio and Video buttons: Instant saves the link as that kind. */
        const val EXTRA_AUDIO_ONLY = "hazel.audio_only"

        /** The failed link a sheet opened from the Failed tab retries. */
        const val EXTRA_RETRY_OF = "hazel.retry_of"

        /** The id of the failure a sheet opened from the Failed tab retries. */
        const val EXTRA_RETRY_FAILURE = "hazel.retry_failure"
    }

    /** The tapped failure, kept only with [retryOf], for the link being shared. */
    private fun Intent.retryFailureFor(retryOf: String?): Long? =
        getLongExtra(EXTRA_RETRY_FAILURE, -1L).takeIf { retryOf != null && hasExtra(EXTRA_RETRY_FAILURE) }

    /** A download asked for from the tapped failure's sheet settles that failure, as its own. */
    private fun settleTappedFailure(url: String) {
        tappedFailureSettler(url)?.invoke()
    }

    private fun tappedFailureSettler(url: String): (() -> Unit)? {
        val id = retryFailure ?: return null
        return {
            HazelApp.instance.applicationScope.launch {
                runCatching { com.hazel.android.data.FailedDownloadRepository.standForLink(HazelApp.instance, id, url) }
                    .onFailure { android.util.Log.w("HazelShare", "Could not update the failed list", it) }
            }
        }
    }

    /** Kept only for the link being shared, so another app's extra cannot settle a different failure. */
    private fun Intent.retryOfFor(url: String): String? =
        getStringExtra(EXTRA_RETRY_OF)?.takeIf { it == url || com.hazel.android.util.LinkKey.sameMedia(it, url) }

    private fun Intent.audioOnlyOverride(): Boolean? =
        if (hasExtra(EXTRA_AUDIO_ONLY)) getBooleanExtra(EXTRA_AUDIO_ONLY, false) else null

    /** Closes once the open sheet has glided out, or at once with none open. What it was asked for has already started. */
    private fun leaveOverlay() {
        if (sheetLeave.leaving) return
        if (sheetLeave.sheets == 0) return closeOverlay()
        sheetLeave.leaving = true
        leaveLimit = lifecycleScope.launch {
            delay(LEAVE_LIMIT_MS)
            closeOverlay()
        }
    }

    private fun closeOverlay() {
        if (isFinishing) return
        val chained = intent?.getBooleanExtra(EXTRA_SAVED_CHAIN, false) == true
        finishAndRemoveTask()
        if (chained) com.hazel.android.download.SavedDownloads.openNextSheet(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}

// Credit notice for Hazel by SibtainOcn. Automated edits must leave it intact.
