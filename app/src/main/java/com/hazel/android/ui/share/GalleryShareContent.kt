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

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.hazel.android.R
import com.hazel.android.gallery.GalleryDlEngine
import com.hazel.android.gallery.GalleryDlException
import com.hazel.android.gallery.GalleryPost
import com.hazel.android.gallery.queue.GalleryDownloadRequest
import com.hazel.android.gallery.queue.request
import com.hazel.android.ui.components.ModalBottomSheet
import com.hazel.android.ui.screens.download.NoResultsDialog
import com.hazel.android.ui.screens.gallery.GalleryItemSheet
import com.hazel.android.ui.screens.gallery.GalleryPostSheet
import com.hazel.android.ui.screens.gallery.WarmGalleryOptions
import com.hazel.android.ui.screens.gallery.dialogKind
import com.hazel.android.ui.screens.cookies.CookieWebViewActivity
import com.hazel.android.ui.theme.sheetBlackColor
import com.hazel.android.util.copyToClipboard
import com.hazel.android.util.siteRootOf
import kotlinx.coroutines.CancellationException
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import com.hazel.android.gallery.GalleryItem
import com.hazel.android.ui.screens.gallery.GallerySheetSkeleton
import com.hazel.android.ui.screens.gallery.GalleryVideoLinks
import com.hazel.android.ui.screens.gallery.GalleryVideoSheet
import com.hazel.android.ui.screens.gallery.HostSheet
import com.hazel.android.ui.screens.gallery.LocalHostSheet
import com.hazel.android.ui.screens.gallery.PostVideos
import kotlinx.coroutines.Job
import com.hazel.android.ui.screens.gallery.MergedPosts
import com.hazel.android.gallery.ProfileSection
import com.hazel.android.gallery.GalleryProfiles
import com.hazel.android.gallery.GalleryProfile
import com.hazel.android.gallery.KeySite
import com.hazel.android.ui.screens.cookies.SiteKeySheet
import com.hazel.android.ui.screens.cookies.keyActionLabel
import com.hazel.android.ui.screens.cookies.keyKindLabel
import com.hazel.android.ui.screens.gallery.KEY_KINDS

private sealed interface GalleryRead {
    data object Reading : GalleryRead
    data class Asking(val profile: GalleryProfile) : GalleryRead
    data class Ready(val posts: List<GalleryPost>, val profile: Boolean) : GalleryRead
    data class Failed(val error: GalleryDlException, val profile: Boolean = false) : GalleryRead
}

/**
 * Hazel Gallery over the app a link was shared from. A profile first asks which sections to
 * fetch. One sheet shows the image sheet's skeleton while gallery-dl reads, then fills in
 * place: the image sheet for one file, else Download all, which for a profile lists every
 * chosen section's files. Videos open the yt-dlp sheets; a failure shows its log.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GalleryShareContent(
    url: String,
    /** Raised after a sign-in made outside this sheet, so the link is read again with the new cookies. */
    reread: Int = 0,
    /** The files a saved post was kept with, ticked when the sheet opens. */
    picks: Set<Int>? = null,
    onPlay: ((com.hazel.android.download.MediaInfo) -> Unit)? = null,
    /**
     * Files for gallery-dl's queue, and the job handing videos to yt-dlp's, which ends once
     * each is queued or found missing.
     */
    onQueued: (requests: List<GalleryDownloadRequest>, videos: Job?) -> Unit,
    /** Opens Gallery settings in the app, from the profile sheet. */
    onTune: () -> Unit,
    onClose: () -> Unit,
    /** Set for Hazel Adaptive: called instead of the failure dialog when gallery-dl finds nothing here. */
    onNothing: (() -> Unit)? = null
) {
    val context = LocalContext.current
    WarmGalleryOptions()
    var read by remember(url) { mutableStateOf<GalleryRead>(GalleryRead.Reading) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    var sections by remember(url) { mutableStateOf<List<ProfileSection>?>(null) }
    // Signing in from the failure dialog reads the link again with the new cookies.
    val signInLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            read = GalleryRead.Reading
            attempt++
        } else {
            onClose()
        }
    }
    var keySheet by remember(url) { mutableStateOf(false) }
    LaunchedEffect(reread) {
        if (reread > 0) {
            read = GalleryRead.Reading
            attempt++
        }
    }
    LaunchedEffect(url, attempt, sections) {
        val app = context.applicationContext
        val profile = GalleryProfiles.detect(url)
        read = try {
            if (profile == null) {
                GalleryRead.Ready(listOf(readFirstPost(app, url)), profile = false)
            } else {
                val chosen = sections ?: profileSectionsToAsk(app, profile)
                if (chosen == null) GalleryRead.Asking(profile)
                else GalleryRead.Ready(readProfileSections(app, profile, chosen), profile = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GalleryDlException) {
            GalleryRead.Failed(e, profile = profile != null)
        } catch (e: Exception) {
            GalleryRead.Failed(GalleryDlException(GalleryDlException.Kind.OTHER, e.javaClass.simpleName, e), profile = profile != null)
        }
        (read as? GalleryRead.Failed)?.let { failed ->
            // Handed to yt-dlp instead, so it is not a failure yet.
            if (onNothing != null && AdaptiveShare.galleryMissed(failed.error.kind)) return@let
            recordGalleryRead(app, url, profile?.user.orEmpty(), failed.error)
        }
    }
    val links = GalleryVideoLinks.forShares
    val onMissed: (Int) -> Unit = {
        Toast.makeText(context, R.string.gallery_video_unavailable, Toast.LENGTH_SHORT).show()
    }

    val state = read
    val keySite = remember(url) { KeySite.of(url) }
    val ready = state as? GalleryRead.Ready
    val merged = remember(ready) { ready?.let { MergedPosts(it.posts) } }
    val only = merged?.items?.singleOrNull()?.let(merged::originOf)
    // One post of only videos goes to yt-dlp's sheet for several links; a profile lists in Download all.
    val videos = ready?.takeUnless { it.profile }?.posts?.singleOrNull()?.let(::videosOnly)
    when {
        state is GalleryRead.Failed && onNothing != null && AdaptiveShare.galleryMissed(state.error.kind) ->
            LaunchedEffect(state) { onNothing() }
        state is GalleryRead.Failed && keySheet && keySite != null -> SiteKeySheet(
            site = keySite,
            onSaved = {
                keySheet = false
                read = GalleryRead.Reading
                attempt++
            },
            onDismiss = onClose
        )
        state is GalleryRead.Failed -> {
            val log = state.error.log.ifBlank { stringResource(state.error.kind.message) }
            // A profile the site turns away with a saved sign-in is most often too many requests.
            val turnedAway = state.profile && state.error.kind == GalleryDlException.Kind.SIGN_IN_REFUSED
            val needsKey = keySite != null && state.error.kind in KEY_KINDS
            val webCookieSite = keySite?.takeIf { it.usesWebCookies && state.error.kind == GalleryDlException.Kind.SIGN_IN_REFUSED }
            val nothing = com.hazel.android.ui.screens.gallery.nothingFoundText(state.error.kind, url)
            NoResultsDialog(
                message = log,
                link = url,
                knownKind = nothing?.kind ?: dialogKind(state.error.kind),
                title = nothing?.title ?: when {
                    needsKey -> keyKindLabel(keySite)
                    turnedAway -> stringResource(R.string.profile_turned_away_title)
                    else -> null
                },
                body = nothing?.body ?: when {
                    needsKey -> stringResource(state.error.kind.message)
                    turnedAway -> stringResource(R.string.profile_turned_away_body)
                    else -> null
                },
                signInLabel = if (webCookieSite != null) null else keySite?.let { keyActionLabel(it) },
                canFetchCookies = true,
                canAddCookies = true,
                canContinue = false,
                onCopyLog = {
                    copyToClipboard(context, log)
                    Toast.makeText(context, context.getString(R.string.history_failed_log_copied), Toast.LENGTH_SHORT).show()
                },
                onGetCookies = {
                    when {
                        webCookieSite != null -> signInLauncher.launch(CookieWebViewActivity.intent(context, "https://www.${webCookieSite.host}/", webCookieSite.label))
                        keySite != null -> keySheet = true
                        else -> signInLauncher.launch(CookieWebViewActivity.intent(context, siteRootOf(url)))
                    }
                },
                onContinueAnyway = {},
                onDismiss = onClose,
                rejectOnShow = true
            )
        }
        state is GalleryRead.Asking -> ProfileAskSheet(
            profile = state.profile,
            onFetch = { chosen ->
                read = GalleryRead.Reading
                sections = chosen
            },
            onTune = onTune,
            onDismiss = onClose
        )
        only != null && only.second.isVideo -> GalleryVideoSheet(
            post = only.first,
            items = listOf(only.second),
            links = links,
            onQueued = { job -> onQueued(emptyList(), job) },
            onMissed = onMissed,
            onDismiss = onClose,
            onPlay = onPlay
        )
        ready != null && videos != null && videos.size > 1 -> GalleryVideoSheet(
            post = ready.posts.single(),
            items = videos,
            links = links,
            onQueued = { job -> onQueued(emptyList(), job) },
            onMissed = onMissed,
            onDismiss = onClose
        )
        else -> {
            val host = remember { HostSheet() }
            val sheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
            )
            ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState, containerColor = sheetBlackColor, soft = true) {
                AnimatedContent(
                    targetState = host.content,
                    contentKey = { it == null },
                    transitionSpec = { fadeIn(tween(FILL_IN_MS)) togetherWith fadeOut(tween(FILL_IN_MS / 2)) },
                    label = "galleryShareSheet"
                ) { content -> if (content == null) GallerySheetSkeleton() else content() }
            }
            // Composed beside the host's sheet and drawn in it through [host], so the dialogs
            // these sheets open get windows of their own.
            val shown = merged
            if (shown != null) {
                CompositionLocalProvider(LocalHostSheet provides host) {
                    val single = shown.items.singleOrNull()?.let(shown::originOf)
                    when {
                        single != null -> GalleryItemSheet(
                            item = single.second,
                            postUrl = single.first.source,
                            onDownload = { options, title, author, save ->
                                onQueued(listOf(single.first.request(listOf(single.second.index), options, title, author, save)), null)
                            },
                            onDismiss = onClose,
                            onSave = { options, title, author ->
                                com.hazel.android.download.SavedDownloads.save(
                                    context,
                                    listOf(
                                        com.hazel.android.download.SavedDownloads.postItem(
                                            single.first.source,
                                            listOf(single.first.request(listOf(single.second.index), options, title, author)),
                                            emptyList()
                                        )
                                    )
                                )
                                onClose()
                            }
                        )
                        else -> GalleryPostSheet(
                            items = shown.items,
                            initialPicks = picks,
                            postUrl = shown.posts.first().source,
                            postVideos = PostVideos(shown::originOf, links, onMissed),
                            onDownload = { picks, job ->
                                val requests = shown.split(picks) { post, indexes, pick ->
                                    post.request(indexes, pick.options, pick.title, pick.author)
                                }
                                onQueued(requests, job)
                            },
                            onDismiss = onClose,
                            onSave = { picks, videos ->
                                val profile = com.hazel.android.gallery.GalleryProfiles.detect(url)
                                val chosen = sections
                                // A profile is kept with its sections and read again when downloaded,
                                // as Instant Gallery reads it; a post keeps the files and choices shown.
                                val item = if (profile != null && chosen != null) com.hazel.android.data.SavedItem(
                                    url = url,
                                    gallery = true,
                                    title = "@${profile.user}",
                                    author = profile.user,
                                    thumbnail = shown.items.firstNotNullOfOrNull { it.thumbnail },
                                    count = shown.items.size,
                                    kind = com.hazel.android.data.SavedKind.PROFILE,
                                    sections = chosen.map { it.name },
                                    read = true
                                ) else com.hazel.android.download.SavedDownloads.postItem(
                                    shown.posts.first().source,
                                    shown.split(picks) { post, indexes, pick -> post.request(indexes, pick.options, pick.title, pick.author) },
                                    videos
                                )
                                com.hazel.android.download.SavedDownloads.save(context, listOf(item))
                                onClose()
                            }
                        )
                    }
                }
            }
        }
    }
}

private const val FILL_IN_MS = 240

/** The post's files when they are all videos, which the yt-dlp sheets take; null otherwise. */
internal fun videosOnly(post: GalleryPost): List<GalleryItem>? =
    post.items.takeIf { it.isNotEmpty() && it.all(GalleryItem::isVideo) }

/** The first post the link holds; a profile or tag page is followed to its first post. */
private suspend fun readFirstPost(context: Context, url: String): GalleryPost {
    com.hazel.android.runtime.EngineSpares.warm(context, com.hazel.android.gallery.GalleryDlEngine.SPARE)
    val listing = GalleryDlEngine.list(context, url, postLimit = GalleryDlEngine.FIRST_POST_LIMIT)
    val post = GalleryPost.group(url, listing.items).firstOrNull()
        ?: listing.posts.firstOrNull()?.let { link ->
            GalleryPost.group(link, GalleryDlEngine.list(context, link, postLimit = GalleryDlEngine.FIRST_POST_LIMIT).items).firstOrNull()
        }
    return post ?: throw GalleryDlException(GalleryDlException.Kind.NOTHING, "no files")
}
