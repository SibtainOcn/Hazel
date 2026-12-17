package com.hazel.android.ui.screens.history

import com.hazel.android.data.HistoryEntry

/** The downloads search: every word typed must turn up somewhere in the download. */
internal object HistorySearch {

    private val spaces = Regex("\\s+")

    fun words(query: String): List<String> = query.trim().split(spaces).filter { it.isNotEmpty() }

    fun matches(entry: HistoryEntry, words: List<String>): Boolean = words.all { hit(entry, it) }

    // Cheapest fields first; the site is parsed off the link only when nothing else matched.
    private fun hit(entry: HistoryEntry, word: String): Boolean =
        entry.title.contains(word, ignoreCase = true) ||
            entry.author.contains(word, ignoreCase = true) ||
            entry.tags.any { it.contains(word, ignoreCase = true) } ||
            entry.fileName.contains(word, ignoreCase = true) ||
            entry.formatLabel.contains(word, ignoreCase = true) ||
            entry.site.contains(word, ignoreCase = true)
}
