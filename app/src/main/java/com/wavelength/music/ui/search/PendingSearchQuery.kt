package com.wavelength.music.ui.search

import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Lets Home's "recent searches" chips jump to the Search tab with a query pre-filled, without
 * threading a nav argument through the bottom-nav route (which also handles plain tab taps). */
@Singleton
class PendingSearchQuery @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context
) {
    private val prefs = context.getSharedPreferences("browse", android.content.Context.MODE_PRIVATE)
    private val selected = MutableStateFlow(prefs.getString("language", "All") ?: "All")
    val language: kotlinx.coroutines.flow.StateFlow<String> = selected

    fun chooseLanguage(value: String) {
        selected.value = value
        prefs.edit().putString("language", value).apply()
    }

    private val pending = MutableStateFlow<String?>(null)

    fun set(query: String) {
        pending.value = query
    }

    fun consume(): String? {
        val value = pending.value
        pending.value = null
        return value
    }
}
