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

package com.hazel.android.ui.screens.gallery

import com.hazel.android.ui.components.LeavingSheet
import com.hazel.android.ui.components.CollapsingHeaderState
import com.hazel.android.ui.components.collapsingHeader
import android.app.Application
import kotlinx.coroutines.Dispatchers
import com.hazel.android.data.SearchHistoryKind
import com.hazel.android.data.SearchHistoryRepository
import com.hazel.android.HazelApp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import com.hazel.android.ui.components.gridItems
import com.hazel.android.ui.components.gridColumns
import androidx.compose.foundation.layout.BoxWithConstraints
import com.hazel.android.ui.components.rememberScrollShrink
import com.hazel.android.ui.components.SkeletonSpacing
import com.hazel.android.ui.components.ArrivingCard
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hazel.android.R
import com.hazel.android.data.FailedDownload
import com.hazel.android.data.CookieRepository
import com.hazel.android.data.SettingsRepository
import com.hazel.android.download.extractor.SearchSource
import com.hazel.android.gallery.GalleryDlEngine
import com.hazel.android.gallery.GalleryDlException
import com.hazel.android.gallery.GalleryItem
import com.hazel.android.gallery.GalleryOptions
import com.hazel.android.gallery.GalleryPost
import com.hazel.android.gallery.GalleryReading
import com.hazel.android.gallery.GalleryProfile
import com.hazel.android.gallery.GalleryProfiles
import com.hazel.android.gallery.ProfileSection
import com.hazel.android.gallery.GalleryRequest
import com.hazel.android.gallery.GalleryRequests
import com.hazel.android.gallery.queue.request
import com.hazel.android.gallery.queue.GalleryQueue
import com.hazel.android.ui.components.EmptyState
import com.hazel.android.ui.components.ResultsSkeleton
import com.hazel.android.ui.screens.download.DownloadAllButton
import com.hazel.android.ui.screens.download.FailureKind
import com.hazel.android.ui.screens.download.NoResultsDialog
import com.hazel.android.ui.screens.download.PasteButton
import com.hazel.android.ui.screens.download.SearchOptionsSheet
import com.hazel.android.ui.components.LocalBottomBarRoom
import com.hazel.android.ui.screens.download.StatusToastHost
import com.hazel.android.ui.screens.download.rememberStatusToastState
import com.hazel.android.ui.screens.download.SearchScreen
import com.hazel.android.ui.screens.download.UrlSearchBar
import com.hazel.android.ui.screens.download.rememberClipStamp
import com.hazel.android.ui.screens.cookies.CookieWebViewActivity
import com.hazel.android.gallery.KeySite
import com.hazel.android.ui.screens.activity.FailureLogSheet
import com.hazel.android.ui.screens.cookies.SiteKeySheet
import com.hazel.android.ui.screens.cookies.keyActionLabel
import com.hazel.android.util.copyToClipboard
import com.hazel.android.util.siteRootOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import androidx.compose.runtime.snapshotFlow
import com.hazel.android.download.DownloadToasts
import com.hazel.android.gallery.GalleryResultsStore
import kotlinx.coroutines.launch

/** A line under the search bar, kept as a resource so it follows the app's language. */
data class GalleryNotice(@param:StringRes val text: Int, val args: List<Any> = emptyList())

class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    var query by mutableStateOf("")
        private set
    var posts by mutableStateOf<List<GalleryPost>>(emptyList())
        private set
    var busy by mutableStateOf(false)
        internal set
    var notice by mutableStateOf<GalleryNotice?>(null)
        private set
    /** The last failed run, for the log sheet. */
    var failure by mutableStateOf<FailedDownload?>(null)
        private set
    /** What the last failure was, so its dialog offers the right way out (such as signing in). */
    var failureKind by mutableStateOf<GalleryDlException.Kind?>(null)
        private set
    /** The failure dialog, shown once per failure, as Home shows a link it could not read. */
    var failureDialog by mutableStateOf(false)
        private set

    fun dismissFailureDialog() {
        failureDialog = false
    }

    /** The post shown as cards: the only one, or the one opened from the list. */
    val post: GalleryPost? get() = posts.singleOrNull()
    val items: List<GalleryItem> get() = post?.items.orEmpty()
    /** How many links were pasted; with several, results stay a list of posts from the first one in. */
    val linkCount: Int get() = if (fromSearch) 0 else query.split(' ').count { it.startsWith("http") }
    val showsList: Boolean get() = posts.size > 1 || (linkCount > 1 && posts.isNotEmpty()) ||
        posts.any { it.section != null } || signInSections.isNotEmpty()

    /** Whether the results came from a search, where each post is a result of its own. */
    var fromSearch by mutableStateOf(false)
        internal set

    /** Download all belongs to one post with several files, never to a page of search results. */
    val offersDownloadAll: Boolean get() = !showsList && items.size > 1 && !fromSearch

    private var job: Job? = null
    private var lastRun: (() -> Unit)? = null
    /** The first of several links that failed, so the way out offered is for its own site. */
    private var failedLink: String? = null

    /** Until the saved results are looked up, so the empty state doesn't flash before them. */
    var restoring by mutableStateOf(true)
        private set
    /** The results on screen came back from the last session; they appear without arriving. */
    var restored by mutableStateOf(false)
        private set

    init {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                if (SettingsRepository.getIncognito(app).first()) null else GalleryResultsStore.load(app)
            }
            if (saved != null && posts.isEmpty() && !busy) {
                query = saved.query
                fromSearch = saved.fromSearch
                posts = saved.posts
                restored = true
            }
            restoring = false
            snapshotFlow { GalleryResultsStore.Saved(query, fromSearch, posts) }
                .distinctUntilChangedBy { it.posts }
                .drop(1)
                .collect { current ->
                    withContext(Dispatchers.IO) {
                        if (SettingsRepository.getIncognito(app).first()) GalleryResultsStore.clear(app)
                        else GalleryResultsStore.save(app, current)
                    }
                }
        }
    }

    fun handle(request: GalleryRequest) {
        job?.cancel()
        lastRun = { handle(request) }
        posts = emptyList()
        restored = false
        restoring = false
        recordInHistory(request)
        when (request) {
            is GalleryRequest.Links -> {
                fromSearch = false
                if (request.urls.isEmpty()) return
                query = request.urls.joinToString(" ")
                val profile = request.urls.singleOrNull()?.let(GalleryProfiles::detect)
                if (profile == null) {
                    launchRun(request.urls.first()) { readLinks(request.urls) }
                    return
                }
                launchRun(request.urls.first()) {
                    val app = getApplication<Application>()
                    if (SettingsRepository.getGalleryProfileAsk(app).first()) profilePrompt = profile
                    else readProfile(profile, SettingsRepository.getGalleryProfileSections(app, profile.site).first())
                }
            }
            is GalleryRequest.Search -> {
                fromSearch = true
                query = request.query
                val url = request.site.urlFor(request.query)
                launchRun(url) {
                    val limit = SettingsRepository.getGalleryPostsPerSearch(getApplication()).first()
                    val listing = GalleryDlEngine.list(getApplication(), url, postLimit = limit)
                    val byAuthor = SettingsRepository.getGalleryGroupByAuthor(getApplication()).first()
                    show(withContext(Dispatchers.Default) {
                        GalleryPost.group(url, listing.items, feed = true).let { if (byAuthor) GalleryPost.byAuthor(it) else it }
                    })
                }
            }
        }
    }

    /**
     * Every link in one read per site, each link's posts shown in paste order as they land. A
     * failed link is skipped while others remain, and [skippedLinks] says so.
     */
    /** The profile a pasted link pointed at, while the screen asks which sections to fetch. */
    var profilePrompt by mutableStateOf<GalleryProfile?>(null)
        private set
    /** Sections of the last profile read that were turned away for want of a sign-in. */
    var signInSections by mutableStateOf<List<ProfileSection>>(emptyList())
        private set
    /** The profile the results on screen were read from, for signing in to it. */
    var shownProfile by mutableStateOf<GalleryProfile?>(null)
        private set

    fun dismissProfilePrompt() {
        profilePrompt = null
    }

    /** Reads [sections] of [profile], and keeps them as the site's default for next time. */
    fun fetchProfile(profile: GalleryProfile, sections: List<ProfileSection>) {
        profilePrompt = null
        lastRun = { fetchProfile(profile, sections) }
        posts = emptyList()
        val app = getApplication<Application>()
        HazelApp.instance.applicationScope.launch { SettingsRepository.setGalleryProfileSections(app, profile.site, sections) }
        launchRun(profile.home) { readProfile(profile, sections) }
    }

    private suspend fun readProfile(profile: GalleryProfile, sections: List<ProfileSection>) {
        shownProfile = profile
        val chosen = sections.sortedBy { it.ordinal }
        readLinks(chosen.map { it.link(profile.user) }, chosen.associateBy { it.link(profile.user) })
    }

    private suspend fun readLinks(urls: List<String>, sections: Map<String, ProfileSection> = emptyMap()) {
        val app = getApplication<Application>()
        if (sections.isEmpty()) shownProfile = null
        signInSections = emptyList()
        val limit = SettingsRepository.getGalleryPostsPerSearch(app).first()
        val byAuthor = sections.isEmpty() && SettingsRepository.getGalleryGroupByAuthor(app).first()
        val links = urls.distinct()
        val read = arrayOfNulls<List<GalleryPost>>(links.size)
        val failures = mutableListOf<Throwable>()
        var handed = 0
        val counted = links.size > 1
        if (counted) GalleryReading.set(GalleryReading.Progress(0, links.size))
        try {
            GalleryDlEngine.listEach(app, links, postLimit = limit) { url, result ->
                result.onSuccess { listing ->
                    val found = withContext(Dispatchers.Default) {
                        read[links.indexOf(url)] = GalleryPost.group(url, listing.items).map { it.copy(section = sections[url]) }
                        read.filterNotNull().flatten().let { if (byAuthor) GalleryPost.byAuthor(it) else it }
                    }
                    posts = found
                }.onFailure { failure ->
                    val section = sections[url]
                    if (section != null && (failure as? GalleryDlException)?.kind in SIGN_IN_KINDS) signInSections = signInSections + section
                    else {
                        if (failures.isEmpty() && section == null) failedLink = url
                        failures += failure
                    }
                }
                if (counted) GalleryReading.set(GalleryReading.Progress(++handed, links.size))
            }
        } finally {
            if (counted) GalleryReading.set(null)
        }
        if (posts.isEmpty() && signInSections.isEmpty()) failures.firstOrNull()?.let { throw it }
        // A post link that read cleanly but listed nothing; an empty profile section is normal.
        if (posts.isEmpty() && sections.isEmpty()) throw GalleryDlException(GalleryDlException.Kind.NOTHING, "no files")
        if (failures.isNotEmpty() && posts.isNotEmpty()) skippedLinks = failures.size
        show(posts)
    }

    /** How many pasted links could not be read while others were; the screen says so once. */
    var skippedLinks by mutableStateOf(0)
        private set

    fun skippedLinksShown() {
        skippedLinks = 0
    }

    /** Queues the files of [post] at [indexes] (counted from 1), or the whole post when null. */
    fun download(
        indexes: List<Int>?,
        options: GalleryOptions? = null,
        post: GalleryPost? = this.post,
        title: String? = null,
        author: String? = null,
        save: com.hazel.android.gallery.GallerySave = com.hazel.android.gallery.GallerySave.MEDIA
    ) {
        if (post == null || post.source.isEmpty()) return
        val request = post.request(indexes, options, title, author, save)
        viewModelScope.launch { GalleryQueue.add(getApplication(), request) }
    }


    /** Saves what was asked to the shared search history up front, so a read that fails is still there. */
    private fun recordInHistory(request: GalleryRequest) {
        val app = getApplication<Application>()
        val entries = when (request) {
            is GalleryRequest.Links -> request.urls
            is GalleryRequest.Search -> listOf(request.query)
        }
        HazelApp.instance.applicationScope.launch(Dispatchers.IO) {
            if (!SettingsRepository.getIncognito(app).first()) entries.forEach { SearchHistoryRepository.record(app, it, SearchHistoryKind.GALLERY) }
        }
    }

    /** Runs the failed request again. */
    fun retry() {
        lastRun?.invoke()
    }

    fun clear() {
        job?.cancel()
        posts = emptyList()
        notice = null
        failure = null
        lastRun = null
        query = ""
        signInSections = emptyList()
        shownProfile = null
        profilePrompt = null
    }

    internal fun show(found: List<GalleryPost>) {
        posts = found
        notice = if (found.isEmpty()) GalleryNotice(R.string.gallery_empty) else null
    }

    private fun launchRun(url: String, block: suspend () -> Unit) {
        busy = true
        notice = null
        failure = null
        failedLink = null
        job = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(failedLink ?: url, e)
            } finally {
                busy = false
            }
        }
    }

    internal val videoLinks = GalleryVideoLinks(viewModelScope, application)

    /** A playable link for [item] of the results shown; see [GalleryVideoLinks.playableUrl]. */
    suspend fun playableUrl(item: GalleryItem, failed: String? = null): String? {
        val post = posts.firstOrNull { item in it.items } ?: return null
        return videoLinks.playableUrl(post, item, failed)
    }

    /** Videos asked for whose read came back empty, for a toast; reset once shown. */
    var videosMissed by mutableStateOf(0)
        private set

    fun videosMissed(count: Int) {
        videosMissed += count
    }

    fun videosMissedShown() {
        videosMissed = 0
    }

    internal fun fail(url: String, e: Exception) {
        val log = (e as? GalleryDlException)?.let { it.log.ifBlank { it.detail } } ?: e.message.orEmpty()
        notice = GalleryNotice((e as? GalleryDlException)?.let { it.kind.message } ?: R.string.gallery_failed)
        failure = FailedDownload(url = url, title = query, author = "", thumbnail = null, isVideo = false, errorLog = log)
        failureKind = (e as? GalleryDlException)?.kind ?: GalleryDlException.Kind.OTHER
        failureDialog = true
    }

}

@Composable
fun GalleryScreen(
    onVideoLinks: (List<String>) -> Unit,
    onOpenImageSettings: () -> Unit = {},
    onVideoSearch: (String, SearchSource) -> Unit,
    /** The app bar's collapsing block, which this screen's search bar joins. */
    header: CollapsingHeaderState? = null,
    viewModel: GalleryViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    // Post index and file position, so a file of any post on a list of several can be opened.
    var viewing by rememberSaveable { mutableStateOf<Pair<Int, Int>?>(null) }
    var held by rememberSaveable { mutableStateOf<Pair<Int, Int>?>(null) }
    val galleryJobs by GalleryQueue.jobs.collectAsState()
    WarmGalleryOptions()
    val galleryFinished by GalleryQueue.finished.collectAsState()
    var logOpen by rememberSaveable { mutableStateOf(false) }
    var sheetFor by rememberSaveable { mutableStateOf<Pair<Int, Int>?>(null) }
    var postSheetFor by rememberSaveable { mutableStateOf<Int?>(null) }
    // The post whose videos the yt-dlp sheet is open on, and the one file, or -1 for all of them.
    var videoSheetPost by rememberSaveable { mutableStateOf<Int?>(null) }
    var videoSheetFile by rememberSaveable { mutableStateOf(-1) }

    val currentPost = viewModel.posts.indexOf(viewModel.post)

    val searchBarShine = remember { Animatable(0f) }
    var wasBusy by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel.busy) {
        if (viewModel.busy) {
            wasBusy = true
        } else if (wasBusy) {
            wasBusy = false
            searchBarShine.snapTo(0f)
            searchBarShine.animateTo(1f, tween(durationMillis = 850, easing = FastOutSlowInEasing))
        }
    }
    // A video opens yt-dlp's video sheet here, an image gallery-dl's item sheet.
    val openItem: (Int, Int) -> Unit = { postIndex, position ->
        val item = viewModel.posts.getOrNull(postIndex)?.items?.getOrNull(position)
        if (item != null && item.isVideo) {
            videoSheetFile = position
            videoSheetPost = postIndex
        } else sheetFor = postIndex to position
    }
    // A post of videos only goes to yt-dlp's sheet for several links; anything with images to Download all.
    val openPost: (Int?) -> Unit = { postIndex ->
        val post = postIndex?.let(viewModel.posts::getOrNull)
        if (post != null && post.items.all { it.isVideo }) {
            videoSheetFile = -1
            videoSheetPost = postIndex
        } else postSheetFor = postIndex
    }

    LaunchedEffect(Unit) {
        com.hazel.android.runtime.EngineSpares.warm(context, com.hazel.android.gallery.GalleryDlEngine.SPARE)
        GalleryRequests.next.collect { if (it != null) GalleryRequests.take()?.let(viewModel::handle) }
    }

    val statusToast = rememberStatusToastState()
    val signInLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) viewModel.retry()
    }
    viewModel.profilePrompt?.let { profile ->
        // The sheet starts on the saved sections; what is picked here is saved on Fetch.
        var picked by remember(profile) { mutableStateOf<List<ProfileSection>?>(null) }
        val saved by remember(profile.site) { SettingsRepository.getGalleryProfileSections(context, profile.site) }
            .collectAsState(initial = null)
        val signedIn by remember(profile) { CookieRepository.signsIn(context, listOf(profile.home)) }
            .collectAsState(initial = false)
        val chosen = picked ?: saved ?: return@let
        ProfileSectionsSheet(
            site = profile.site,
            title = stringResource(R.string.profile_fetch_from, profile.user),
            chosen = chosen,
            onChosen = { picked = it },
            signedIn = signedIn,
            onDismiss = viewModel::dismissProfilePrompt,
            onTune = onOpenImageSettings,
            onSignIn = { signInLauncher.launch(CookieWebViewActivity.intent(context, profile.home)) },
            onFetch = { viewModel.fetchProfile(profile, chosen) }
        )
    }
    val skippedText = stringResource(R.string.gallery_links_skipped)
    LaunchedEffect(viewModel.skippedLinks) {
        if (viewModel.skippedLinks > 0) {
            statusToast.show(skippedText, ok = false)
            viewModel.skippedLinksShown()
        }
    }
    val videoMissedText = stringResource(R.string.gallery_video_unavailable)
    LaunchedEffect(viewModel.videosMissed) {
        if (viewModel.videosMissed > 0) {
            statusToast.show(videoMissedText, ok = false)
            viewModel.videosMissedShown()
        }
    }
    val links = viewModel.linkCount
    val reading by GalleryReading.progress.collectAsState()
    val barRoom = LocalBottomBarRoom.current
    Box(modifier = Modifier.fillMaxSize()) {
        val galleryList = androidx.compose.foundation.lazy.rememberLazyListState()
        if (header != null) {
            val hasPosts = viewModel.posts.isNotEmpty()
            androidx.compose.runtime.SideEffect {
                header.canCollapse = { hasPosts && (galleryList.canScrollForward || galleryList.canScrollBackward) }
            }
            LaunchedEffect(hasPosts) { if (!hasPosts) header.show() }
            LaunchedEffect(header, galleryList) {
                androidx.compose.runtime.snapshotFlow { galleryList.canScrollForward || galleryList.canScrollBackward }
                    .collect { if (!it) header.show() }
            }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            Column(modifier = if (header != null) Modifier.collapsingHeader(header, 1) else Modifier) {
            Spacer(modifier = Modifier.height(8.dp))
            UrlSearchBar(
                url = if (links > 1) pluralStringResource(R.plurals.batch_links, links, links) else viewModel.query,
                fetching = reading?.let { it.read to it.total },
                reading = viewModel.busy,
                hasResults = viewModel.posts.isNotEmpty(),
                onOpenSearch = { searchOpen = true },
                shineProgress = searchBarShine.value,
                onMenuOpen = { menuOpen = true },
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            }

            val shrink = rememberScrollShrink()
            when {
                viewModel.busy && viewModel.posts.isEmpty() ->
                    ResultsSkeleton(modifier = Modifier.fillMaxWidth().weight(1f))
                viewModel.restoring -> Spacer(modifier = Modifier.fillMaxWidth().weight(1f))
                viewModel.posts.isEmpty() -> Box(
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(start = 32.dp, end = 32.dp, bottom = barRoom),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        EmptyState(
                            icon = painterResource(R.drawable.gallery_tab),
                            title = viewModel.notice?.let { stringResource(it.text, *it.args.toTypedArray()) }
                                ?: stringResource(R.string.gallery_empty_title),
                            hint = stringResource(R.string.gallery_empty_hint).takeIf { viewModel.failure == null }
                        )
                        if (viewModel.failure != null) {
                            TextButton(onClick = { logOpen = true }) { Text(stringResource(R.string.gallery_view_log)) }
                        }
                    }
                }
                // A wide screen lays the cards side by side, as Home and History do.
                else -> BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val columns = gridColumns(maxWidth - 40.dp)
                LazyColumn(
                    state = galleryList,
                    modifier = Modifier.fillMaxSize().nestedScroll(shrink),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = barRoom + 96.dp),
                    verticalArrangement = Arrangement.spacedBy(SkeletonSpacing)
                ) {
                    if (viewModel.showsList) {
                        viewModel.signInSections.forEach { section ->
                            item(key = "signin-${section.name}") {
                                SectionLabel(stringResource(section.label))
                                SectionSignInRow(section, onSignIn = {
                                    viewModel.shownProfile?.let { signInLauncher.launch(CookieWebViewActivity.intent(context, it.home)) }
                                })
                            }
                        }
                        // Posts of one profile section run together; each card names its section in a tag.
                        val runs = viewModel.posts.indices.groupBy { viewModel.posts[it].section }.values
                        runs.forEach { indices ->
                        gridItems(indices, columns, SkeletonSpacing, key = { "post-$it" }) { i ->
                            val post = viewModel.posts[i]
                            val single = post.items.singleOrNull()
                            ArrivingCard(post.source to i, shrink, animate = !viewModel.restored) {
                                if (single != null) {
                                    GalleryCard(
                                        item = single,
                                        total = 1,
                                        section = post.section?.let { stringResource(it.label) },
                                        status = GalleryQueue.statusOf(galleryJobs, galleryFinished, post, post.items.first()),
                                        onOpen = { openItem(i, 0) },
                                        onView = { viewing = i to 0 },
                                        onHold = { held = i to 0 }
                                    )
                                } else {
                                    GalleryPostCard(
                                        post = post,
                                        onOpen = { position -> viewing = i to position },
                                        onDownloadAll = { openPost(i) },
                                        onHold = { position -> held = i to position }
                                    )
                                }
                            }
                        }
                        }
                    } else {
                        gridItems(viewModel.items.indices.toList(), columns, SkeletonSpacing, key = { viewModel.items[it].index }) { position ->
                            val item = viewModel.items[position]
                            ArrivingCard(item.url, shrink, animate = !viewModel.restored) {
                                GalleryCard(
                                    item = item,
                                    total = viewModel.items.size,
                                    status = viewModel.post?.let { GalleryQueue.statusOf(galleryJobs, galleryFinished, it, item) },
                                    onOpen = { openItem(currentPost, position) },
                                    onView = { viewing = currentPost to position },
                                    onHold = { held = currentPost to position }
                                )
                            }
                        }
                    }
                }
                }
            }
        }

        val clipStamp = rememberClipStamp()
        var usedClipStamp by rememberSaveable { mutableStateOf<Long?>(null) }
        Column(
            modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = barRoom).padding(20.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedVisibility(
                visible = clipStamp != null && clipStamp != usedClipStamp && !viewModel.busy,
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut()
            ) {
                PasteButton(
                    stamp = clipStamp,
                    onClick = {
                        usedClipStamp = clipStamp
                        scope.launch {
                            val links = clipboard.getClipEntry()?.clipData
                                ?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                .split(Regex("""\s+""")).filter { it.startsWith("http") }.distinct()
                            if (links.isEmpty()) {
                                DownloadToasts.say(context, R.string.search_nothing_to_paste, ok = false)
                            } else {
                                viewModel.handle(GalleryRequest.Links(links))
                            }
                        }
                    }
                )
            }
            if (viewModel.offersDownloadAll && !viewModel.busy) {
                DownloadAllButton(onClick = { openPost(currentPost.takeIf { it >= 0 }) })
            }
        }
        StatusToastHost(
            statusToast,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 20.dp, end = 20.dp, bottom = barRoom + 104.dp)
        )
    }

    if (searchOpen) {
        SearchScreen(
            initialQuery = viewModel.query.takeIf { viewModel.linkCount <= 1 }.orEmpty(),
            imagesFirst = true,
            onSearch = { links ->
                searchOpen = false
                onVideoLinks(links)
            },
            onSearchWords = { query, source ->
                searchOpen = false
                onVideoSearch(query, source)
            },
            onSearchImages = { request ->
                searchOpen = false
                viewModel.handle(request)
            },
            onClearResults = viewModel::clear,
            onDismiss = { searchOpen = false }
        )
    }

    held?.let { (postIndex, position) ->
        val post = viewModel.posts.getOrNull(postIndex)
        val item = post?.items?.getOrNull(position)
        if (post == null || item == null) {
            LaunchedEffect(Unit) { held = null }
        } else {
            GalleryHoldDialog(
                post = post,
                item = item,
                scope = scope,
                onDismiss = { held = null },
                onView = { viewing = postIndex to position },
                onDownload = { openItem(postIndex, position) }
            )
        }
    }

    viewing?.let { (postIndex, start) ->
        viewModel.posts.getOrNull(postIndex)?.let { post ->
            // A post with several files is browsed on its own; a single result swipes through
            // every result, so the strip and Download reach the rest of the list too.
            val places = remember(viewModel.posts, postIndex) {
                if (post.items.size == 1 && viewModel.posts.size > 1) {
                    viewModel.posts.flatMapIndexed { p, each -> each.items.indices.map { p to it } }
                } else {
                    post.items.indices.map { postIndex to it }
                }
            }
            val items = remember(places) { places.map { (p, i) -> viewModel.posts[p].items[i] } }
            GalleryViewer(
                items = items,
                startIndex = places.indexOf(postIndex to start).coerceAtLeast(0),
                onOpenSheet = { item ->
                    val (p, i) = places.getOrNull(items.indexOfFirst { it === item }) ?: return@GalleryViewer
                    // The video sheet opens on the Gallery tab under the viewer, so the viewer closes first.
                    if (item.isVideo) viewing = null
                    openItem(p, i)
                },
                onRefresh = viewModel::playableUrl,
                onDismiss = { viewing = null }
            )
        }
    }

    // A site that needs its own key asks for it at once; saving it reads the link again.
    val keySite = viewModel.failure?.let { KeySite.of(it.url) }
    var keySheet by remember { mutableStateOf(false) }
    val keyWanted = keySite != null && viewModel.failureDialog && viewModel.failureKind in KEY_KINDS
    if (keySite != null && (keySheet || keyWanted)) {
        SiteKeySheet(
            site = keySite,
            onSaved = {
                keySheet = false
                viewModel.dismissFailureDialog()
                viewModel.retry()
            },
            onDismiss = {
                keySheet = false
                viewModel.dismissFailureDialog()
            },
            rejectOnShow = keyWanted
        )
    }

    viewModel.failure?.takeIf { viewModel.failureDialog && !keyWanted }?.let { item ->
        val nothing = nothingFoundText(viewModel.failureKind, item.url)
        NoResultsDialog(
            message = item.errorLog,
            canFetchCookies = true,
            canContinue = false,
            canAddCookies = true,
            link = item.url,
            knownKind = nothing?.kind ?: viewModel.failureKind?.let(::dialogKind),
            title = nothing?.title,
            body = nothing?.body,
            signInLabel = keySite?.let { keyActionLabel(it) },
            onCopyLog = {
                copyToClipboard(context, item.errorLog)
                viewModel.dismissFailureDialog()
            },
            onGetCookies = {
                viewModel.dismissFailureDialog()
                if (keySite != null) keySheet = true
                else signInLauncher.launch(CookieWebViewActivity.intent(context, siteRootOf(item.url)))
            },
            onContinueAnyway = {},
            onDismiss = viewModel::dismissFailureDialog,
            rejectOnShow = true
        )
    }

    viewModel.failure?.takeIf { logOpen }?.let { item ->
        FailureLogSheet(
            item = item,
            onCopy = {
                copyToClipboard(context, item.errorLog)
                DownloadToasts.say(context, R.string.history_failed_log_copied)
            },
            onCopyUrl = {
                copyToClipboard(context, item.url)
                DownloadToasts.say(context, R.string.sheet_link_copied)
            },
            onRetry = {
                logOpen = false
                viewModel.retry()
            },
            onSignIn = if (keySite == null || viewModel.failureKind !in KEY_KINDS) null else { {
                logOpen = false
                keySheet = true
            } },
            keySite = keySite,
            onDismiss = { logOpen = false }
        )
    }

    // New results close what was open on the old ones.
    var postsShown by remember { mutableStateOf(viewModel.posts) }
    LaunchedEffect(viewModel.posts) {
        if (postsShown !== viewModel.posts) {
            postsShown = viewModel.posts
            sheetFor = null
            viewing = null
            postSheetFor = null
            videoSheetPost = null
        }
    }

    LeavingSheet(sheetFor?.let { (postIndex, position) ->
        viewModel.posts.getOrNull(postIndex)?.let { post -> post.items.getOrNull(position)?.let { post to it } }
    }) { (post, item) ->
        GalleryItemSheet(
            item = item,
            postUrl = post.source,
            onDownload = { options, title, author, save ->
                sheetFor = null
                viewModel.download(listOf(item.index), options, post, title, author, save)
            },
            onDismiss = { sheetFor = null },
            onSave = { options, title, author ->
                sheetFor = null
                com.hazel.android.download.SavedDownloads.save(
                    context,
                    listOf(
                        com.hazel.android.download.SavedDownloads.postItem(
                            post.source, listOf(post.request(listOf(item.index), options, title, author)), emptyList()
                        )
                    )
                )
            }
        )
    }

    LeavingSheet(videoSheetPost?.let(viewModel.posts::getOrNull)) { post ->
        val files = post.items.getOrNull(videoSheetFile)?.let(::listOf) ?: post.items.filter { it.isVideo }
        GalleryVideoSheet(
            post = post,
            items = files,
            links = viewModel.videoLinks,
            onQueued = { videoSheetPost = null },
            onMissed = viewModel::videosMissed,
            onDismiss = { videoSheetPost = null }
        )
    }

    LeavingSheet(postSheetFor?.let(viewModel.posts::getOrNull)) { post ->
        GalleryPostSheet(
            items = post.items,
            postUrl = post.source,
            postVideos = PostVideos(post, viewModel.videoLinks, viewModel::videosMissed),
            onDownload = { picks, _ ->
                postSheetFor = null
                picks.forEach { viewModel.download(it.indexes, it.options, post, it.title, it.author) }
            },
            onDismiss = { postSheetFor = null },
            onSave = { picks, videos ->
                postSheetFor = null
                com.hazel.android.download.SavedDownloads.save(
                    context,
                    listOf(
                        com.hazel.android.download.SavedDownloads.postItem(
                            post.source,
                            picks.map { post.request(it.indexes, it.options, it.title, it.author) },
                            videos
                        )
                    )
                )
            }
        )
    }

    val optionsPrefs = com.hazel.android.ui.screens.download.rememberSearchOptionsPrefs()
    if (menuOpen) {
        SearchOptionsSheet(
            onClearResults = viewModel::clear,
            onDismiss = { menuOpen = false },
            imagesFirst = true,
            onCleared = statusToast::show,
            prefs = optionsPrefs
        )
    }
}

/** gallery-dl's own reading of a failure, in the terms of the shared failure dialog. */
internal fun dialogKind(kind: GalleryDlException.Kind): FailureKind = when (kind) {
    GalleryDlException.Kind.LOGIN_REQUIRED -> FailureKind.SIGN_IN
    GalleryDlException.Kind.SIGN_IN_REFUSED -> FailureKind.SIGN_IN_AGAIN
    GalleryDlException.Kind.KEY_REQUIRED -> FailureKind.SIGN_IN
    GalleryDlException.Kind.KEY_REFUSED -> FailureKind.SIGN_IN_AGAIN
    GalleryDlException.Kind.UNSUPPORTED -> FailureKind.UNSUPPORTED
    GalleryDlException.Kind.NOT_FOUND -> FailureKind.GONE
    GalleryDlException.Kind.NOTHING -> FailureKind.SIGN_IN
    GalleryDlException.Kind.NETWORK, GalleryDlException.Kind.SETUP, GalleryDlException.Kind.OTHER -> FailureKind.OTHER
}

/** The failure dialog's kind, title and line for a read that found nothing. */
internal class NothingFound(val kind: FailureKind, val title: String, val body: String)

/**
 * For [kind] NOTHING: says a sign-in may be needed, or, with one saved for [url], that an
 * account that can see it is needed; then the other likely causes. Null for any other kind.
 */
@Composable
internal fun nothingFoundText(kind: GalleryDlException.Kind?, url: String): NothingFound? {
    if (kind != GalleryDlException.Kind.NOTHING) return null
    val context = LocalContext.current
    val signedIn by remember(url) { CookieRepository.signsIn(context.applicationContext, listOf(url)) }
        .collectAsState(initial = false)
    val line = stringResource(if (signedIn) R.string.gallery_nothing_signed_in_body else R.string.gallery_nothing_body)
    return NothingFound(
        kind = if (signedIn) FailureKind.SIGN_IN_AGAIN else FailureKind.SIGN_IN,
        title = stringResource(R.string.gallery_nothing_title),
        body = line + "\n\n" + stringResource(R.string.gallery_nothing_causes)
    )
}

/** Read failures the site's own key would fix. */
internal val KEY_KINDS = setOf(GalleryDlException.Kind.KEY_REQUIRED, GalleryDlException.Kind.KEY_REFUSED)

/** Read failures a sign-in would fix. */
private val SIGN_IN_KINDS = setOf(GalleryDlException.Kind.LOGIN_REQUIRED, GalleryDlException.Kind.SIGN_IN_REFUSED)

// Part of Hazel, free software by SibtainOcn, licensed GPL-3.0-or-later.
