package com.hazel.android.download

import android.content.Context
import android.content.Intent
import android.util.Log
import com.hazel.android.HazelApp
import com.hazel.android.data.DownloadQueueRepository
import com.hazel.android.data.QueuedDownload
import com.hazel.android.data.SavedItem
import com.hazel.android.data.SavedKind
import com.hazel.android.data.SettingsRepository
import com.hazel.android.data.toPlan
import com.hazel.android.gallery.GalleryProfiles
import com.hazel.android.gallery.ProfileSection
import com.hazel.android.gallery.queue.GalleryDownloadRequest
import com.hazel.android.gallery.queue.GalleryQueue
import com.hazel.android.gallery.queue.InstantGallery
import com.hazel.android.ui.share.ShareOverlayActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Saved links handed to the queue: with the choice made when saving, else the user's defaults. */
object SavedDownloads {

    /** What a set of saved items becomes. */
    internal class Plan(
        val media: List<QueuedDownload>,
        val gallery: List<GalleryDownloadRequest>,
        /** Media links downloaded with the default settings. */
        val instantMedia: List<String>,
        /** Gallery links (posts, profiles) downloaded with the default settings. */
        val instantGallery: List<SavedItem>,
        /** Links that need their sheet first: playlists and channels. */
        val sheets: List<SavedItem>
    )

    internal fun plan(items: List<SavedItem>): Plan {
        val media = mutableListOf<QueuedDownload>()
        val gallery = mutableListOf<GalleryDownloadRequest>()
        val instantMedia = mutableListOf<String>()
        val instantGallery = mutableListOf<SavedItem>()
        val sheets = mutableListOf<SavedItem>()
        items.forEach { item ->
            val chosen = item.payloads.mapNotNull { payload ->
                GalleryDownloadRequest.fromPayload(payload)?.also { gallery += it }
                    ?: DownloadQueueRepository.decodeItem(payload)?.also { media += it }
            }
            when {
                chosen.isNotEmpty() -> Unit
                item.kind == SavedKind.PLAYLIST -> sheets += item
                item.gallery -> instantGallery += item
                else -> instantMedia += item.url
            }
        }
        return Plan(media.distinctBy { it.url }, gallery, instantMedia.distinct(), instantGallery, sheets)
    }

    /** Queues [items]; each leaves Saved as it is queued. A playlist opens its sheet instead (the first one, when several). */
    fun download(context: Context, items: List<SavedItem>) {
        if (items.isEmpty()) return
        val app = context.applicationContext
        val plan = plan(items)
        val downloads = DownloadViewModelHolder.get()
        plan.media.groupBy { it.options to it.treeUri }.forEach { (key, queued) ->
            downloads.startBatch(app, queued.map { it.toPlan() }, key.first, key.second)
        }
        plan.instantMedia.forEach { downloads.instantDownload(app, it) }
        if (plan.gallery.isNotEmpty() || plan.instantGallery.isNotEmpty()) {
            HazelApp.instance.applicationScope.launch {
                plan.gallery.forEach { request ->
                    runCatching { GalleryQueue.add(app, request.copy(id = GalleryDownloadRequest.nextId())) }
                        .onFailure { Log.w("HazelSaved", "Could not queue a saved gallery file", it) }
                }
                plan.instantGallery.forEach { item ->
                    runCatching { queueGallery(app, item) }
                        .onFailure { Log.w("HazelSaved", "Could not queue a saved gallery link", it) }
                }
            }
        }
        plan.sheets.firstOrNull()?.let { openMediaSheet(context, it.url) }
    }

    private suspend fun queueGallery(app: Context, item: SavedItem) {
        val profile = GalleryProfiles.detect(item.url) ?: return InstantGallery.queuePost(app, item.url)
        val sections = item.sections.mapNotNull { name -> ProfileSection.entries.firstOrNull { it.name == name } }
            .filter { it.site == profile.site }
            .ifEmpty { SettingsRepository.getGalleryProfileSections(app, profile.site).first() }
        InstantGallery.queueProfile(app, item.url, profile, sections)
    }

    /** The link's media sheet over the app, read afresh, as the share entry opens it. */
    fun openMediaSheet(context: Context, url: String) {
        context.startActivity(
            Intent(Intent.ACTION_SEND)
                .setClass(context, ShareOverlayActivity::class.java)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, url)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
