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
