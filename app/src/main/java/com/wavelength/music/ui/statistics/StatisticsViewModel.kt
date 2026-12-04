package com.wavelength.music.ui.statistics

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wavelength.music.data.model.ArtistStat
import com.wavelength.music.data.model.ListeningStats
import com.wavelength.music.data.model.Track
import com.wavelength.music.data.repository.MusicRepository
import com.wavelength.music.data.repository.ListeningTimeRepository
import com.wavelength.music.data.repository.ListeningTimeSummary
import com.wavelength.music.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject

@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val listeningTimeRepository: ListeningTimeRepository,
    private val playerController: PlayerController
) : ViewModel() {

    val listeningTime: StateFlow<ListeningTimeSummary> = listeningTimeRepository.summary

    val stats: StateFlow<ListeningStats> = repository.observeListeningStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStats(0, 0, 0))

    private val now = System.currentTimeMillis()

    val playsLast7Days: StateFlow<Int> = repository.observePlaysSince(now - 7L * 24 * 60 * 60 * 1000)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val playsLast30Days: StateFlow<Int> = repository.observePlaysSince(now - 30L * 24 * 60 * 60 * 1000)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val topArtists: StateFlow<List<ArtistStat>> = repository.observeTopArtists(5)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topTracks: StateFlow<List<Track>> = repository.observeTopTracks(10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun replay(range: com.wavelength.music.data.model.ReplayRange) =
        repository.observeReplayCounts(range.since())
            .map { rows ->
                val refreshed = mutableMapOf<String, String>()
                val legacyIds = rows.filter { it.trackId.startsWith("jiosaavn_") && !it.replayCredits.startsWith("v2\n") }
                    .groupBy { it.trackId }.entries.sortedByDescending { entry -> entry.value.sumOf { it.playCount } }
                for ((id, _) in legacyIds.take(30)) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val credits = kotlinx.coroutines.withTimeoutOrNull(2500L) { repository.replayTrackMetadata(id)?.replayCredits }
                    if (credits != null && credits.startsWith("v2\n")) refreshed[id] = credits
                }
                com.wavelength.music.data.model.aggregateReplay(rows.map { row ->
                    refreshed[row.trackId]?.let { row.copy(replayCredits = it) } ?: row
                })
            }
            .flowOn(kotlinx.coroutines.Dispatchers.Default)
    fun refreshReplayTime() = listeningTimeRepository.refresh()
    suspend fun replayDownloadedTrack(id: String) =
        repository.observeDownloadedTracks().first().firstOrNull { it.id == id }

    suspend fun replayTrackMetadata(id: String) = repository.replayTrackMetadata(id)
    suspend fun replayPortrait(name: String, id: String) = repository.replayPortrait(name, id)

    fun playTrack(queue: List<Track>, index: Int) {
        playerController.playQueue(queue, index)
    }
}
