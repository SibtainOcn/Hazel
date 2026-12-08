package com.hazel.android.gallery.queue

import android.content.Context
import android.util.Log
import com.hazel.android.data.SettingsRepository
import com.hazel.android.gallery.GalleryDlEngine
import com.hazel.android.gallery.GalleryPost
import com.hazel.android.gallery.GalleryProfile
import com.hazel.android.gallery.ProfileSection
import com.hazel.android.ui.share.readProfileSections
import com.hazel.android.ui.share.recordGalleryRead
import kotlinx.coroutines.flow.first

/** Gallery downloads with the saved gallery settings and no sheet, as Instant Gallery queues them. */
internal object InstantGallery {

    /**
     * Queues [url] as one post, or a feed (board, tag, search) as its first posts per search, each
     * on its own; a link that can't be read is still queued, so its failure shows in the Failed tab.
     */
    suspend fun queuePost(context: Context, url: String, announce: Boolean = true) {
        val app = context.applicationContext
        val options = SettingsRepository.getGalleryOptions(app).first()
        val limit = SettingsRepository.getGalleryPostsPerSearch(app).first()
        val posts = runCatching { GalleryPost.group(url, GalleryDlEngine.list(app, url, postLimit = limit).items) }
            .onFailure { Log.w("HazelGallery", "Could not read the post: ${it.javaClass.simpleName}") }
            .getOrDefault(emptyList())
        if (posts.size <= 1) return GalleryQueue.add(app, instantRequest(url, posts, options), announce)
        posts.forEachIndexed { i, post ->
            runCatching { GalleryQueue.add(app, post.request(null, options), announce = announce && i == 0) }
                .onFailure { Log.w("HazelGallery", "Could not queue a post of the feed", it) }
        }
    }

    /**
     * Queues exactly the listed files of [profile]'s chosen [sections], never its whole history.
     * Returns how many sections could be read; an unreadable profile is listed in the Failed tab.
     */
    suspend fun queueProfile(
        context: Context,
        url: String,
        profile: GalleryProfile,
        sections: List<ProfileSection>,
        announce: Boolean = true
    ): Int {
        val app = context.applicationContext
        val options = SettingsRepository.getGalleryOptions(app).first()
        val posts = runCatching { readProfileSections(app, profile, sections) }
            .onFailure { e ->
                Log.w("HazelGallery", "Could not read the profile: ${e.javaClass.simpleName}")
                recordGalleryRead(app, url, profile.user, e)
            }
            .getOrDefault(emptyList())
        posts.forEachIndexed { i, post ->
            runCatching { GalleryQueue.add(app, post.request(post.items.map { it.index }, options, author = profile.user), announce && i == 0) }
                .onFailure { Log.w("HazelGallery", "Could not queue a profile section", it) }
        }
        return posts.size
    }
}
