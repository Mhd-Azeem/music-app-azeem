package com.wavelength.music.ui.search

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wavelength.music.R
import com.wavelength.music.data.model.Track
import com.wavelength.music.ui.components.EmptyView
import com.wavelength.music.ui.components.ErrorView
import com.wavelength.music.ui.components.LoadingView
import com.wavelength.music.ui.components.ScreenState
import com.wavelength.music.ui.components.QuickAddToPlaylistDialog
import com.wavelength.music.ui.components.TrackOptionsSheet
import com.wavelength.music.ui.components.TrackRow
import com.wavelength.music.ui.components.swipeHorizontal
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(
    onTrackClick: () -> Unit,
    focusRequestSequence: Int = 0,
    onBrowseArtist: (String) -> Unit = {},
    onBrowseAlbum: (String) -> Unit = {},
    onSwipeToHome: () -> Unit = {},
    onSwipeToLibrary: () -> Unit = {},
    minimal: Boolean = false,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    var trackForMenu by remember { mutableStateOf<Track?>(null) }
    var trackForQuickAdd by remember { mutableStateOf<Track?>(null) }
    val context = LocalContext.current
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    // Initialize to the current sequence whenever Search enters composition. This prevents an old
    // second-tap request from reopening the IME when the user later returns to Search normally.
    var lastHandledFocusRequest by remember {
        mutableIntStateOf(focusRequestSequence)
    }

    LaunchedEffect(Unit) { viewModel.consumePendingSearch() }
    LaunchedEffect(focusRequestSequence) {
        if (focusRequestSequence > lastHandledFocusRequest) {
            lastHandledFocusRequest = focusRequestSequence
            delay(60)
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    trackForMenu?.let { track ->
        TrackOptionsSheet(track = track, onDismiss = { trackForMenu = null }, onBrowseArtist = { onBrowseArtist(track.artistName) }, onBrowseAlbum = { onBrowseAlbum(track.albumName) })
    }
    trackForQuickAdd?.let { track ->
        QuickAddToPlaylistDialog(track = track, onDismiss = { trackForQuickAdd = null })
    }

    val voiceSearchLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                viewModel.onQueryChange(spokenText)
                viewModel.commitSearch()
            }
        }
    }
    fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Search for a song or artist")
        }
        try {
            voiceSearchLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No voice search app found on this device", Toast.LENGTH_SHORT).show()
        }
    }

    val density = LocalDensity.current
    val tabSwipeThresholdPx = with(density) { 96.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .swipeHorizontal(
                thresholdPx = tabSwipeThresholdPx,
                onSwipeLeft = onSwipeToLibrary,
                onSwipeRight = onSwipeToHome
            )
    ) {
    Scaffold(
        topBar = {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .focusRequester(searchFocusRequester),
                shape = RoundedCornerShape(26.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear")
                        }
                    } else {
                        IconButton(onClick = { launchVoiceSearch() }) {
                            Icon(Icons.Filled.Mic, contentDescription = "Voice search")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(onSearch = { viewModel.commitSearch() })
            )
        }
    ) { padding ->
        if (query.isBlank()) {
            SearchHistoryList(
                modifier = Modifier.padding(padding),
                history = history,
                onItemClick = { viewModel.onHistoryItemClick(it) },
                onRemoveItem = viewModel::removeHistoryEntry,
                onClearAll = viewModel::clearHistory
            )
            return@Scaffold
        }

        val visibleTracks = (results as? ScreenState.Success)?.data.orEmpty()
        val languages = remember(visibleTracks, selectedLanguage) {
            (viewModel.availableLanguages(visibleTracks) + selectedLanguage).distinct()
        }
        val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()

        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(languages, key = { it }) { language ->
                    androidx.compose.material3.FilterChip(
                        selected = selectedLanguage == language,
                        onClick = { viewModel.selectLanguage(language) },
                        label = { Text(language) },
                        leadingIcon = if (selectedLanguage == language) {
                            { Text("✓") }
                        } else null
                    )
                }
            }

            when (val state = results) {
                is ScreenState.Loading -> LoadingView(modifier = Modifier.weight(1f))
                is ScreenState.Error -> ErrorView(
                    onRetry = viewModel::retry,
                    modifier = Modifier.weight(1f),
                    message = state.message
                )
                is ScreenState.Empty -> EmptyView(
                    modifier = Modifier.weight(1f),
                    message = if (selectedLanguage == "All") {
                        "No songs found. Try a different song title, artist, or spelling."
                    } else {
                        "No $selectedLanguage songs found. Choose another language or All."
                    }
                )
                is ScreenState.Success -> {
                    val tracks = viewModel.filteredTracks(state.data)
                    var separateVersions by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                    val groups = remember(tracks, minimal, separateVersions) {
                        if (minimal || separateVersions) tracks.map { listOf(it) } else groupSongVersions(tracks)
                    }
                    var expanded by remember(query, selectedLanguage) { mutableStateOf(emptySet<String>()) }
                    val positions = remember(tracks) { tracks.withIndex().associate { it.value.id to it.index } }
                    val access = com.wavelength.music.ui.components.rememberOnlineTrackAccess()
                    val listState = rememberLazyListState()
                    val shouldLoadMore by remember {
                        derivedStateOf {
                            val layoutInfo = listState.layoutInfo
                            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            layoutInfo.totalItemsCount > 0 && lastVisible >= layoutInfo.totalItemsCount - 3
                        }
                    }
                    LaunchedEffect(shouldLoadMore, tracks.size) {
                        if (shouldLoadMore) viewModel.loadMore()
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        state = listState
                    ) {
                        if (!minimal) item(key = "search:display", contentType = "display") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("${tracks.size} songs", modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall)
                                TextButton(onClick = { separateVersions = !separateVersions }) {
                                    Text(if (separateVersions) "Group versions" else "List all versions")
                                }
                            }
                        }
                        for (group in groups) {
                            val id = group.first().id
                            val open = id in expanded
                            items(if (open) group else group.take(1), key = { it.id }, contentType = { "track" }) { track ->
                                TrackRow(
                                    track = track,
                                    onClick = {
                                        viewModel.playTrack(tracks, positions.getValue(track.id))
                                        onTrackClick()
                                    },
                                    onAddToPlaylistClick = { trackForQuickAdd = track },
                                    onMoreClick = { trackForMenu = track },
                                    showLanguage = true,
                                    lightweight = minimal,
                                    onlineAccess = access
                                )
                            }
                            if (group.size > 1) {
                                item(key = "versions:$id", contentType = "versions") {
                                    TextButton(
                                        onClick = { expanded = if (open) expanded - id else expanded + id },
                                        modifier = Modifier.padding(start = 64.dp)
                                    ) {
                                        Text(if (open) "Hide other versions" else "Show other versions (${group.size - 1})")
                                    }
                                }
                            }
                        }
                        if (isLoadingMore) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SearchHistoryList(
    modifier: Modifier,
    history: List<String>,
    onItemClick: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val categories = remember {
        listOf(
            Triple("Tamil hits", "Tamil hits", 0xFF006B54), Triple("New releases", "latest songs", 0xFF7B317D),
            Triple("Chill", "chill melodies", 0xFF235BA3), Triple("Workout", "workout hits", 0xFFAD4216),
            Triple("Love songs", "romantic songs", 0xFFAF2D54), Triple("Focus", "instrumental lofi", 0xFF365A72),
            Triple("Throwbacks", "2000s hits", 0xFF6340A0), Triple("Road trip", "road trip songs", 0xFF8A5018)
        ).chunked(2)
    }
    LazyColumn(modifier = modifier.fillMaxSize()) {
        item { com.wavelength.music.ui.components.SectionHeader("Browse all") }
        items(categories) { pair ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, query, shade) ->
                    val color = Color(shade)
                    Box(Modifier.weight(1f).heightIn(min = 82.dp).clip(RoundedCornerShape(9.dp))
                        .background(Brush.linearGradient(listOf(color, androidx.compose.ui.graphics.lerp(color, Color.Black, .38f))))
                        .clickable { onItemClick(query) }.padding(13.dp)) {
                        Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                }
            }
        }
        if (history.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent searches", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onClearAll) { Text("Clear all") }
                }
            }
            items(history, key = { it }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onItemClick(entry) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.History, contentDescription = null)
                    Text(entry, modifier = Modifier.weight(1f).padding(start = 16.dp))
                    IconButton(onClick = { onRemoveItem(entry) }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Remove")
                    }
                }
            }
        }
    }
}
