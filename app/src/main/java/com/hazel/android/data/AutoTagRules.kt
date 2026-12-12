package com.hazel.android.data

/** Tags a new download gets by itself: its author, the site it came from, and its kind. */
data class AutoTagRules(val author: Boolean = false, val site: Boolean = false, val type: Boolean = false) {
    val any: Boolean get() = author || site || type
}
