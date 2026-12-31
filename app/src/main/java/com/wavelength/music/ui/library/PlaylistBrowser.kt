package com.wavelength.music.ui.library

import com.wavelength.music.data.model.PlaylistSummary

internal fun browsePlaylists(entries: List<PlaylistSummary>, query: String, order: Int): List<PlaylistSummary> {
    val term = query.trim()
    val matches = if (term.isEmpty()) entries else entries.filter { it.name.contains(term, ignoreCase = true) }
    return when (order) {
        1 -> matches.sortedBy { it.name.lowercase() }
        2 -> matches.sortedByDescending { it.trackCount }
        else -> matches
    }
}
