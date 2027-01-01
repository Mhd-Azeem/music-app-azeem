package com.wavelength.music.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wavelength.music.data.model.Track
import com.wavelength.music.data.model.baseTitleQuery
import com.wavelength.music.data.model.canonicalSongTitle
import com.wavelength.music.data.model.normalizeForMatch
import com.wavelength.music.data.model.requestedVariantTokens
import com.wavelength.music.data.model.variantSignature
import com.wavelength.music.data.repository.MusicRepository
import com.wavelength.music.playback.PlayerController
import com.wavelength.music.ui.components.ScreenState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val playerController: PlayerController,
    private val pendingSearchQuery: PendingSearchQuery
) : ViewModel() {

    private val _category = MutableStateFlow<BrowseCategory?>(null)
    internal val category = _category.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow<ScreenState<List<Track>>>(ScreenState.Empty)
    val results: StateFlow<ScreenState<List<Track>>> = _results.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(pendingSearchQuery.language.value)
    val selectedLanguage: StateFlow<String> = _selectedLanguage.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    val searchHistory: StateFlow<List<String>> = repository.observeSearchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var searchJob: Job? = null
    private var pageJob: Job? = null

    // Paging state for the currently-displayed query only — reset on every new search, not tied
    // to _query directly since onQueryChange fires on every keystroke but a page only ever
    // belongs to the query that was actually committed to _results.
    private var pagedQuery: String = ""
    private var currentPage = 0
    private var canLoadMore = true

    /** Called from [SearchScreen] every time it's actually navigated to (via `LaunchedEffect`),
     * not just once from `init` — bottom-nav tabs reuse the same ViewModel instance across
     * revisits (`restoreState`/`launchSingleTop`), so a query set by a later Home chip tap would
     * otherwise never be picked up once this ViewModel already exists from an earlier visit. */
    fun consumePendingSearch() {
        val pending = pendingSearchQuery.consume()
        if (pending != null) {
            _selectedLanguage.value = pendingSearchQuery.language.value
            onHistoryItemClick(pending)
        } else selectLanguage(pendingSearchQuery.language.value)
    }

    fun onQueryChange(newQuery: String) = search(newQuery, null)

    private fun search(newQuery: String, collection: BrowseCategory?) {
        _category.value = collection
        _query.value = newQuery
        cancelRequests()
        if (newQuery.isBlank()) {
            _results.value = ScreenState.Empty
            return
        }
        _results.value = ScreenState.Loading
        searchJob = viewModelScope.launch {
            if (collection == null) delay(350)
            _results.value = ScreenState.Loading
            runSearch(newQuery)
        }
    }

    private fun cancelRequests() {
        searchJob?.cancel()
        pageJob?.cancel()
        _isLoadingMore.value = false
        pagedQuery = ""
    }

    private suspend fun runSearch(q: String) {
        try {
            kotlinx.coroutines.withTimeout(20_000L) { performSearch(q) }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            coroutineContext.ensureActive()
            if (_results.value is ScreenState.Loading) _results.value = ScreenState.Error("Search timed out. Please retry.")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (_results.value is ScreenState.Loading) _results.value = ScreenState.Error(e.message ?: "Search failed. Please retry.")
        }
    }

    private suspend fun performSearch(q: String) {
        val selected = _selectedLanguage.value
        val category = _category.value
        if (category != null) {
            canLoadMore = false
            pagedQuery = ""
            val songs = repository.browse(category, selected)
            coroutineContext.ensureActive()
            _results.value = if (songs.isEmpty()) ScreenState.Empty else ScreenState.Success(songs)
            return
        }
        val effectiveQuery = if (selected == "All") q else "$q $selected"
        pagedQuery = effectiveQuery
        currentPage = 0
        canLoadMore = true
        val result = repository.searchTracks(effectiveQuery, page = 0, limit = SEARCH_PAGE_SIZE)
        coroutineContext.ensureActive()
        val title = normalizeForMatch(q)
        val movie = title == "om" || title == "o m" || title == "om movie" ||
            title == "o m movie" || "operation mole" in title
        val song = when (title) {
            "fa fa", "fa fa fa" -> "fa fa fa"
            "veezha", "veezha veera" -> "veezha veera"
            else -> null
        }
        val soundtrackQuery = if (movie || song != null) "Operation Mole" else q
        result.fold(
            onSuccess = { tracks ->
                // Modifier-heavy queries such as "song name slowed reverb" often make JioSaavn
                // over-weight the generic modifier words. Fetch the base title too, merge both
                // result sets, then let our local ranker prefer the exact song + requested variant.
                val baseQuery = baseTitleQuery(q)
                val baseTracks = if (selected != "All") {
                    repository.searchTracks(q, page = 0, limit = SEARCH_PAGE_SIZE).getOrDefault(emptyList())
                } else if (baseQuery.isNotBlank() && baseQuery != normalizeForMatch(q)) {
                    val baseEffective = if (selected == "All") baseQuery else "$baseQuery $selected"
                    repository.searchTracks(baseEffective, page = 0, limit = SEARCH_PAGE_SIZE)
                        .getOrElse { emptyList() }
                } else {
                    emptyList()
                }
                val ranked = withContext(Dispatchers.Default) {
                    rankTracks(dedupeTracks((tracks + baseTracks).inLanguage(selected)), q)
                }
                canLoadMore = tracks.isNotEmpty()
                _results.value = if (ranked.isEmpty()) ScreenState.Empty else ScreenState.Success(ranked)

                // Phrase-like searches are also checked against lyrics. These matches are merged
                // in after the normal list so title/artist search stays fast while lyric discovery
                // can enrich it a moment later.
                if (movie || song != null || ranked.isEmpty() || "soundtrack" in title) {
                    val album = repository.searchSoundtrackTracks(soundtrackQuery)
                    val exact = if (song != null) {
                        repository.searchOnlineTracks("$song Operation Mole", limit = SEARCH_PAGE_SIZE)
                            .getOrDefault(emptyList())
                    } else emptyList()
                    coroutineContext.ensureActive()
                    val matching = (album + exact).inLanguage(selected).filter { track ->
                            (song == null || canonicalSongTitle(track.name) == song)
                    }
                    if (matching.isNotEmpty()) {
                        val latest = (_results.value as? ScreenState.Success)?.data.orEmpty()
                        _results.value = ScreenState.Success(dedupeTracks(matching + latest))
                    }
                }
                if (shouldTryLyricsSearch(q)) {
                    val language = selected.takeUnless { it == "All" }
                    val lyricMatches = repository.searchTracksByLyrics(q, language = language).inLanguage(selected)
                    coroutineContext.ensureActive()
                    if (pagedQuery == effectiveQuery && lyricMatches.isNotEmpty()) {
                        val latest = (_results.value as? ScreenState.Success)?.data.orEmpty()
                        val merged = dedupeTracks(lyricMatches + latest)
                        _results.value = ScreenState.Success(merged)
                    }
                }
            },
            onFailure = { e ->
                if (shouldTryLyricsSearch(q)) {
                    val language = selected.takeUnless { it == "All" }
                    val lyricMatches = repository.searchTracksByLyrics(q, language = language).inLanguage(selected)
                    coroutineContext.ensureActive()
                    if (lyricMatches.isNotEmpty()) {
                        _results.value = ScreenState.Success(dedupeTracks(lyricMatches))
                    } else {
                        _results.value = ScreenState.Error(e.message ?: "Something went wrong")
                    }
                } else {
                    _results.value = ScreenState.Error(e.message ?: "Something went wrong")
                }
            }
        )
    }

    /** Loads later result pages until the API actually returns an empty page. Artist searches
     * can return short or overlapping pages, so page size is not a reliable end-of-results signal. */
    fun loadMore() {
        val first = _results.value
        if (first !is ScreenState.Success || _isLoadingMore.value || !canLoadMore || pagedQuery.isBlank()) return
        val q = pagedQuery
        val language = _selectedLanguage.value
        val rankingQuery = _query.value.trim()
        pageJob = viewModelScope.launch {
            _isLoadingMore.value = true
            try {
                var attempts = 0
                while (attempts < 3 && canLoadMore && pagedQuery == q) {
                    val nextPage = currentPage + 1
                    val result = repository.searchTracks(q, page = nextPage, limit = SEARCH_PAGE_SIZE)
                    coroutineContext.ensureActive()
                    val newTracks = result.getOrElse {
                        // Keep current results and allow the next scroll to retry.
                        return@launch
                    }

                    if (pagedQuery != q) return@launch
                    currentPage = nextPage

                    if (newTracks.isEmpty()) {
                        canLoadMore = false
                        break
                    }

                    canLoadMore = true
                    val latest = (_results.value as? ScreenState.Success)?.data ?: first.data
                    val ranked = withContext(Dispatchers.Default) {
                        rankTracks(dedupeTracks(latest + newTracks.inLanguage(language)), rankingQuery)
                    }
                    val now = (_results.value as? ScreenState.Success)?.data.orEmpty()
                    val merged = if (now === latest) ranked else dedupeTracks(now + ranked)
                    if (merged.size > latest.size) {
                        _results.value = ScreenState.Success(merged)
                        break
                    }

                    // Entire page overlapped with what we already have; try a few later pages
                    // immediately so the user does not get stuck at the bottom of an artist list.
                    attempts++
                }
            } finally {
                if (pagedQuery == q && coroutineContext[kotlinx.coroutines.Job]?.isActive == true) {
                    _isLoadingMore.value = false
                }
            }
        }
    }

    fun selectLanguage(language: String) {
        if (_selectedLanguage.value == language) return
        pendingSearchQuery.chooseLanguage(language)
        _selectedLanguage.value = language
        val baseQuery = _query.value.trim()
        if (baseQuery.isBlank()) return

        cancelRequests()
        searchJob = viewModelScope.launch {
            _results.value = ScreenState.Loading
            runSearch(baseQuery)
        }
    }

    fun availableLanguages(tracks: List<Track>): List<String> {
        val common = browseLanguages.drop(1)
        val detected = tracks.mapNotNull { track ->
            track.language.languageKey().takeIf { it.isNotBlank() && it != "all" }?.replaceFirstChar { it.uppercase() }
        }.distinct().sorted()
        return listOf("All") + (common + detected).distinct()
    }


    private fun dedupeTracks(tracks: List<Track>): List<Track> {
        val seen = hashSetOf<String>()
        val ids = hashSetOf<String>()
        return tracks.filter { track ->
            val canonicalTitle = canonicalSongTitle(track.name)
            val canonicalLanguage = track.language.lowercase().trim()
            val variant = variantSignature(track.name)

            // Keep true duplicates collapsed, but preserve meaningful versions such as
            // slowed/reverb, lofi, sped-up, remix and instrumental as separate results.
            val key = "$canonicalLanguage|$canonicalTitle|${normalizeForMatch(track.artistName)}|$variant"
            track.id !in ids && seen.add(key) && ids.add(track.id)
        }
    }

    private fun shouldTryLyricsSearch(query: String): Boolean {
        val words = normalizeForMatch(query).split(' ').filter { it.isNotBlank() }
        return words.size >= 3 && query.trim().length >= 10
    }

    private fun rankTracks(tracks: List<Track>, query: String): List<Track> {
        val q = normalizeForMatch(query)
        if (q.isBlank()) return tracks
        val base = baseTitleQuery(query)
        val requestedVariants = requestedVariantTokens(query)
        val queryWords = base.split(' ').filter { it.isNotBlank() }

        fun tokenSimilarity(a: String, b: String): Int {
            if (a == b) return 100
            if (a.startsWith(b) || b.startsWith(a)) return 70
            if (a.length >= 5 && b.length >= 5 && levenshtein(a, b) <= 2) return 55
            return 0
        }

        fun baseMatchScore(titleBase: String): Int {
            if (base.isBlank()) return 0
            if (titleBase == base) return 1800
            if (titleBase.startsWith(base) || base.startsWith(titleBase)) return 1200
            if (titleBase.contains(base) || base.contains(titleBase)) return 900
            val titleWords = titleBase.split(' ').filter { it.isNotBlank() }
            return queryWords.sumOf { qw -> titleWords.maxOfOrNull { tw -> tokenSimilarity(qw, tw) } ?: 0 } * 5
        }

        fun score(track: Track): Int {
            val title = normalizeForMatch(track.name)
            val titleBase = canonicalSongTitle(track.name)
            val artist = normalizeForMatch(track.artistName)
            val album = normalizeForMatch(track.albumName)
            val variants = variantSignature(track.name).split('+').filter { it.isNotBlank() }.toSet()
            var score = baseMatchScore(titleBase)

            // Requested versions are strong positive signals only after title relevance.
            if (requestedVariants.isNotEmpty()) {
                score += requestedVariants.count { it in variants } * 420
                if (requestedVariants.all { it in variants }) score += 500
                if (variants.isEmpty()) score -= 120
            } else if (variants.isNotEmpty()) {
                score -= 40
            }

            if (title == q) score += 700
            if (artist == q) score += 350
            if (artist.contains(base)) score += 120
            if (album.contains(base)) score += 80
            if (track.source != com.wavelength.music.data.model.TrackSource.JIOSAAVN) score += 40
            return score
        }

        return tracks.map { it to score(it) }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val current = IntArray(b.length + 1)
            current[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                current[j + 1] = minOf(current[j] + 1, previous[j + 1] + 1, previous[j] + cost)
            }
            previous = current
        }
        return previous[b.length]
    }

    fun retry() {
        val q = _query.value
        if (q.isNotBlank()) {
            cancelRequests()
            searchJob = viewModelScope.launch {
                _results.value = ScreenState.Loading
                runSearch(q)
            }
        }
    }

    fun playTrack(queue: List<Track>, index: Int) {
        val selected = queue.getOrNull(index) ?: return
        if (_category.value != null) {
            playerController.playQueue(queue, index)
            return
        }
        val language = _selectedLanguage.value
        // Search is discovery, not a queue definition. Start the selected song immediately and
        // build Up Next from its album/artist instead of dumping every search result into it.
        val generation = playerController.playQueue(listOf(selected), 0) ?: return
        viewModelScope.launch {
            val albumMatches = if (selected.albumName.isNotBlank()) {
                repository.searchOnlineTracks(selected.albumName, limit = 15).getOrDefault(emptyList())
            } else emptyList()
            val artistMatches = if (selected.artistName.isNotBlank()) {
                repository.searchOnlineTracks(selected.artistName.substringBefore(',').trim(), limit = 20)
                    .getOrDefault(emptyList())
            } else emptyList()
            val seen = linkedSetOf(selected.id)
            val recommendations = (albumMatches + artistMatches).inLanguage(language)
                .filter { candidate ->
                    candidate.source == com.wavelength.music.data.model.TrackSource.JIOSAAVN &&
                        candidate.id != selected.id && seen.add(candidate.id) &&
                        (candidate.albumName.equals(selected.albumName, ignoreCase = true) ||
                            candidate.artistName.split(',').any { artist ->
                                selected.artistName.split(',').any { selectedArtist ->
                                    artist.trim().equals(selectedArtist.trim(), ignoreCase = true)
                                }
                            })
                }
                .take(15)
            coroutineContext.ensureActive()
            playerController.appendRecommendations(generation, recommendations)
        }
    }

    fun commitSearch() {
        val q = _query.value.trim()
        if (q.isNotEmpty()) {
            viewModelScope.launch { repository.recordSearch(q) }
        }
    }

    fun onHistoryItemClick(historyQuery: String) {
        if (historyQuery.equals("Tamil hits", true)) {
            pendingSearchQuery.chooseLanguage("Tamil")
            _selectedLanguage.value = "Tamil"
            search(BrowseCategory.HITS.title, BrowseCategory.HITS)
        } else search(historyQuery, categoryFor(historyQuery))
        commitSearch()
    }

    fun removeHistoryEntry(historyQuery: String) {
        viewModelScope.launch { repository.removeSearchHistoryEntry(historyQuery) }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearSearchHistory() }
    }

    private companion object {
        const val SEARCH_PAGE_SIZE = 20
    }
}
