package com.wavelength.music.ui.statistics

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import androidx.lifecycle.viewModelScope
import com.wavelength.music.data.model.ArtistStat
import com.wavelength.music.data.model.ReplaySnapshot
import com.wavelength.music.data.repository.CinematicReplayRepository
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
    private val playerController: PlayerController,
    private val cinematic: CinematicReplayRepository,
    @ApplicationContext private val context: Context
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
    internal var replayExperience by mutableStateOf<ReplayExperience?>(null)

    internal suspend fun replayPortraits(snapshot: ReplaySnapshot, online: Boolean): Map<String, String> = coroutineScope {
        val prefs = context.getSharedPreferences("replay_portraits", Context.MODE_PRIVATE)
        snapshot.rankings.artists.map { artist ->
            async {
                val key = artist.artistId.ifBlank { artist.name }
                val oldKey = artist.artistId.ifBlank { com.wavelength.music.data.model.replayNameKey(artist.name) }
                val cached = prefs.getString(key, null) ?: prefs.getString(oldKey, null)
                val url = cached ?: if (online) withTimeoutOrNull(2500) {
                    repository.replayPortrait(artist.name, artist.artistId)
                } else null
                if (online && url?.startsWith("https://") == true) {
                    loadPosterImage(context, url)
                    prefs.edit().putString(key, url).apply()
                }
                key to url.orEmpty()
            }
        }.awaitAll().toMap()
    }

    val earliestReplay = cinematic.earliest
    fun cinematicMusic(period: com.wavelength.music.data.model.ReplayPeriod) = cinematic.observeMusic(period)
    fun cinematicRadio(period: com.wavelength.music.data.model.ReplayPeriod) = cinematic.observeRadio(period)

    data class PlaylistResult(val id: Long?, val unavailable: Int)

    suspend fun saveReplayPlaylist(snapshot: ReplaySnapshot, online: Boolean): PlaylistResult {
        repository.findReplayPlaylist(snapshot.period.key)?.let { return PlaylistResult(it, 0) }
        val downloads = repository.observeDownloadedTracks().first()
        val localSongs = repository.observeLocalSongs().first()
        val local = withContext(kotlinx.coroutines.Dispatchers.IO) {
            val playableDownloads = downloads.filter {
                android.net.Uri.parse(it.audioUrl).path?.let { path -> java.io.File(path).isFile } == true
            }
            (localSongs + playableDownloads).associateBy { it.id }
        }
        val ids = snapshot.rankings.songs.map { it.trackId }.distinct()
        val tracks = ids.mapNotNull { id ->
            local[id] ?: if (online) kotlinx.coroutines.withTimeoutOrNull(2_500) {
                repository.replayTrackMetadata(id)?.takeIf { it.audioUrl.isNotBlank() }
            } else null
        }
        val id = if (tracks.isEmpty()) null else repository.saveReplayPlaylist(snapshot.period.key, snapshot.period.label, tracks)
        return PlaylistResult(id, ids.size - tracks.size)
    }

    fun refreshReplayTime() = listeningTimeRepository.refresh()
    suspend fun replayDownloadedTrack(id: String) =
        repository.observeDownloadedTracks().first().firstOrNull { it.id == id }

    suspend fun replayTrackMetadata(id: String) = repository.replayTrackMetadata(id)
    suspend fun replayPortrait(name: String, id: String) = repository.replayPortrait(name, id)

    fun playTrack(queue: List<Track>, index: Int) {
        playerController.playQueue(queue, index)
    }
}
