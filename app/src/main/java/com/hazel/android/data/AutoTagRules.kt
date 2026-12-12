package com.hazel.android.data

/** Tags a new download gets by itself: its author, the site it came from, and its kind. */
data class AutoTagRules(val author: Boolean = false, val site: Boolean = false, val type: Boolean = false) {
    val any: Boolean get() = author || site || type
}

/**
 * Maintenance switch for the Hidden folder row and Tag new downloads in Downloads settings.
 * While true their rows are greyed out and auto tags are paused: new downloads get none,
 * and the switches read as off whatever was saved. Set to false to bring them back.
 */
const val LOCK_HIDDEN_AND_AUTO_TAGS = true

/**
 * Maintenance switch for tags in All Downloads. While true, the downloads list shows no tags
 * (so no tag chips and no Group by tag), the Tags row in the download menus is greyed out,
 * and on launch every saved tag is deleted and the tag settings are switched off.
 * Set to false to bring tags back.
 */
const val TAGS_PAUSED = true
