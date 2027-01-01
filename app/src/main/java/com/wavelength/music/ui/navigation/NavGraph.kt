package com.wavelength.music.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wavelength.music.activation.ActivationScreen
import com.wavelength.music.activation.ActivationStatus
import com.wavelength.music.activation.ActivationViewModel
import com.wavelength.music.activation.AdminActivationScreen
import com.wavelength.music.data.repository.VisualThemeMode
import com.wavelength.music.ui.components.AppBackground
import com.wavelength.music.ui.components.MiniPlayerBar
import com.wavelength.music.ui.home.GenreScreen
import com.wavelength.music.ui.home.HomeScreen
import com.wavelength.music.ui.radio.RadioScreen
import com.wavelength.music.ui.library.LibraryScreen
import com.wavelength.music.ui.nowplaying.NowPlayingScreen
import com.wavelength.music.ui.nowplaying.PlayerViewModel
import com.wavelength.music.ui.playlist.PlaylistDetailScreen
import com.wavelength.music.ui.search.SearchScreen
import com.wavelength.music.ui.settings.AppSettingsViewModel
import com.wavelength.music.ui.settings.SettingsScreen
import com.wavelength.music.ui.statistics.StatisticsScreen
import com.wavelength.music.ui.theme.glassStyleFor
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild

@OptIn(ExperimentalHazeApi::class)
@Composable
fun WavelengthNavHost(
    updateStatus: String? = null,
    checkingForUpdate: Boolean = false,
    onCheckForUpdate: () -> Unit = {}
) {
    val navController = rememberNavController()
    val playerViewModel: PlayerViewModel = hiltViewModel()
    val settingsViewModel: AppSettingsViewModel = hiltViewModel()
    val settings by settingsViewModel.state.collectAsStateWithLifecycle()
    val activationViewModel: ActivationViewModel = hiltViewModel()
    val activation by activationViewModel.activation.collectAsStateWithLifecycle()
    val minimal = settings.experienceMode == com.wavelength.music.data.repository.AppExperienceMode.MINIMAL
    val isLiquid = settings.theme.isGlass
    val glassStyle = glassStyleFor(settings.theme)
    val hazeState = remember { HazeState() }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showChrome = currentRoute != Screen.NowPlaying.route &&
        currentRoute != Screen.Settings.route &&
        currentRoute != Screen.Activation.route &&
        currentRoute != Screen.AdminActivation.route &&
        currentRoute != Screen.Radio.route
    val activationRequiredSequence by playerViewModel.activationRequiredSequence.collectAsStateWithLifecycle()
    var showActivationPrompt by remember { mutableStateOf(false) }
    var searchFocusRequestSequence by remember { mutableIntStateOf(0) }

    LaunchedEffect(activationRequiredSequence) {
        if (activationRequiredSequence > 0L && activation.status != ActivationStatus.ACTIVE) {
            showActivationPrompt = true
        }
    }

    if (showActivationPrompt && currentRoute != Screen.Radio.route) {
        AlertDialog(
            onDismissRequest = { showActivationPrompt = false },
            title = { Text("Email activation required") },
            text = { Text("Your email has not been activated.") },
            dismissButton = {
                TextButton(onClick = { showActivationPrompt = false }) { Text("Later") }
            },
            confirmButton = {
                Button(onClick = {
                    showActivationPrompt = false
                    navController.navigate(Screen.Activation.route) { launchSingleTop = true }
                }) { Text("Activate Email") }
            }
        )
    }

    Scaffold(
        topBar = {
            if (showChrome && activation.status != ActivationStatus.ACTIVE) {
                Button(
                    onClick = { navController.navigate(Screen.Activation.route) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Email Activation")
                }
            }
        },
        bottomBar = {
            if (showChrome) {
                Column {
                    val playbackState = playerViewModel.state.collectAsStateWithLifecycle()
                    MiniPlayerBar(
                        minimal = settings.experienceMode == com.wavelength.music.data.repository.AppExperienceMode.MINIMAL,
                        state = playbackState,
                        onClick = { navController.navigate(Screen.NowPlaying.route) },
                        onPlayPause = playerViewModel::playPause,
                        onSkipNext = playerViewModel::skipNext,
                        onSkipPrevious = playerViewModel::skipPrevious,
                        hazeState = if (isLiquid) hazeState else null,
                        glassStyle = glassStyle,
                        trackTransitionEnabled = settings.trackTransitionEnabled,
                        trackTransitionDurationMs = settings.trackTransitionDurationMs,
                        visualThemeMode = settings.visualThemeMode
                    )
                    if (minimal) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(horizontal = 30.dp)
                                .widthIn(max = 300.dp)
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            bottomNavScreens.forEach { screen ->
                                val selected = currentRoute == screen.route
                                val tint = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                TextButton(
                                    onClick = {
                                        if (selected && screen == Screen.Search) {
                                            searchFocusRequestSequence++
                                        } else {
                                            navController.navigate(screen.route) {
                                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(navLabelFor(screen), color = tint, maxLines = 1)
                                }
                            }
                        }
                    } else {
                        NaturalLiquidNavigation(
                            selectedIndex = bottomNavScreens.indexOfFirst { currentRoute == it.route }.coerceAtLeast(0),
                            icons = bottomNavScreens.map { iconFor(it) },
                            labels = bottomNavScreens.map { navLabelFor(it) },
                            onSelect = { index, tapped ->
                                val screen = bottomNavScreens[index]
                                if (currentRoute == screen.route) {
                                    if (tapped && screen == Screen.Search) searchFocusRequestSequence++
                                } else {
                                    navController.navigate(screen.route) {
                                        popUpTo(navController.graph.startDestinationId) {
                                            inclusive = false
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    ) { padding ->
        var contentModifier: Modifier = Modifier.fillMaxSize()
        if (isLiquid) {
            contentModifier = contentModifier.haze(state = hazeState)
        }
        Box(modifier = contentModifier) {
            if (settings.experienceMode == com.wavelength.music.data.repository.AppExperienceMode.NORMAL) AppBackground(
                hasCustomBackground = settings.hasCustomBackground,
                customBackgroundFile = settingsViewModel.customBackgroundFile,
                opacity = settings.backgroundOpacity,
                builtInWallpaper = settings.builtInWallpaper
            )
            // Shade the full wallpaper once, before navigation applies its bar insets.
            if (!minimal && (currentRoute == Screen.Home.route || currentRoute == Screen.Search.route ||
                    currentRoute == Screen.Library.route || currentRoute == null)) {
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .42f)))
            }
            NavHost(
                navController = navController,
                startDestination = Screen.Home.route,
                modifier = Modifier.padding(padding)
            ) {
                composable(Screen.Radio.route) {
                    RadioScreen(
                        onOpenMusic = { navController.popBackStack() },
                        onStartRadio = playerViewModel::pause,
                        visualThemeMode = settings.visualThemeMode,
                        minimal = minimal
                    )
                }
                composable(Screen.Home.route) {
                    HomeScreen(
                        onOpenRadio = {
                            navController.navigate(Screen.Radio.route) { launchSingleTop = true }
                        },
                        onTrackClick = { navController.navigate(Screen.NowPlaying.route) },
                        onGenreClick = { tag, label ->
                            navController.navigate(Screen.Genre.createRoute(tag, label))
                        },
                        onArtistClick = { artist ->
                            navController.navigate(Screen.Artist.createRoute(artist))
                        },
                        onSettingsClick = { navController.navigate(Screen.Settings.route) },
                        onStatisticsClick = { navController.navigate(Screen.Statistics.route) },
                        onPlaylistClick = { id ->
                            navController.navigate(Screen.PlaylistDetail.createRoute(id))
                        },
                        onBrowseArtist = { artist ->
                            navController.navigate(Screen.Artist.createRoute(artist))
                        },
                        onBrowseAlbum = { album ->
                            navController.navigate(Screen.Genre.createRoute(album, album))
                        },
                        onStartListeningViewAll = {
                            navController.navigate(Screen.Genre.createRoute("latest songs", "Start listening"))
                        },
                        onSearchClick = {
                            navController.navigate(Screen.Search.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onSwipeToSearch = {
                            if (navController.currentDestination?.route != Screen.Search.route) {
                                navController.navigate(Screen.Search.route) {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    )
                }
                composable(Screen.Search.route) {
                    SearchScreen(
                        minimal = minimal,
                        onTrackClick = { navController.navigate(Screen.NowPlaying.route) },
                        focusRequestSequence = searchFocusRequestSequence,
                        onBrowseArtist = { artist -> navController.navigate(Screen.Artist.createRoute(artist)) },
                        onBrowseAlbum = { album ->
                            navController.navigate(Screen.Genre.createRoute(album, album))
                        },
                        onSwipeToLibrary = {
                            if (navController.currentDestination?.route != Screen.Library.route) {
                                navController.navigate(Screen.Library.route) {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        onSwipeToHome = {
                            if (navController.currentDestination?.route != Screen.Home.route) {
                                navController.navigate(Screen.Home.route) {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    )
                }
                composable(Screen.Library.route) {
                    LibraryScreen(
                        minimal = minimal,
                        onTrackClick = { navController.navigate(Screen.NowPlaying.route) },
                        onPlaylistClick = { id ->
                            navController.navigate(Screen.PlaylistDetail.createRoute(id))
                        },
                        onBrowseArtist = { artist -> navController.navigate(Screen.Artist.createRoute(artist)) },
                        onBrowseAlbum = { album ->
                            navController.navigate(Screen.Genre.createRoute(album, album))
                        },
                        onSwipeToSearch = {
                            if (navController.currentDestination?.route != Screen.Search.route) {
                                navController.navigate(Screen.Search.route) {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    )
                }

composable(
                    route = Screen.NowPlaying.route,
                    enterTransition = {
                        slideInVertically(initialOffsetY = { it }, animationSpec = tween(if (settings.experienceMode == com.wavelength.music.data.repository.AppExperienceMode.MINIMAL) 0 else 320))
                    },
                    exitTransition = {
                        slideOutVertically(targetOffsetY = { it }, animationSpec = tween(if (settings.experienceMode == com.wavelength.music.data.repository.AppExperienceMode.MINIMAL) 0 else 280))
                    },
                    popEnterTransition = {
                        slideInVertically(initialOffsetY = { it }, animationSpec = tween(if (settings.experienceMode == com.wavelength.music.data.repository.AppExperienceMode.MINIMAL) 0 else 320))
                    },
                    popExitTransition = {
                        slideOutVertically(targetOffsetY = { it }, animationSpec = tween(if (settings.experienceMode == com.wavelength.music.data.repository.AppExperienceMode.MINIMAL) 0 else 280))
                    }
                ) {
                    NowPlayingScreen(
                        onCollapse = { navController.popBackStack() },
                        onBrowseArtist = { artist ->
                            navController.navigate(Screen.Artist.createRoute(artist))
                        },
                        onBrowseAlbum = { album ->
                            navController.navigate(Screen.Genre.createRoute(album, album))
                        },
                        viewModel = playerViewModel,
                        isLiquid = isLiquid,
                        glassStyle = glassStyle,
                        expandUpNextOnScroll = settings.expandUpNextOnScroll,
                        dynamicThemeFromAlbumArt = settings.dynamicThemeFromAlbumArt,
                        minimal = settings.experienceMode == com.wavelength.music.data.repository.AppExperienceMode.MINIMAL,
                        albumArtStyle = settings.albumArtStyle,
                        audioVisualizerEnabled = settings.audioVisualizerEnabled,
                        trackTransitionEnabled = settings.trackTransitionEnabled,
                        trackTransitionDurationMs = settings.trackTransitionDurationMs,
                        syncVolumeWithSystem = settings.syncVolumeWithSystem,
                        glassmorphismNowPlaying = settings.glassmorphismNowPlaying,
                        glassTimelineArgb = settings.glassTimelineArgb,
                        glassPlayedGlowArgb = settings.glassPlayedGlowArgb,
                        liquidAlbumArtBackground = false
                    )
                }
                composable(Screen.Settings.route) {
                    SettingsScreen(
                        updateStatus = updateStatus,
                        checkingForUpdate = checkingForUpdate,
                        onCheckForUpdate = onCheckForUpdate,
                        onBack = { navController.popBackStack() },
                        onStatisticsClick = { navController.navigate(Screen.Statistics.route) },
                        onEmailActivationClick = { navController.navigate(Screen.Activation.route) }
                    )
                }
                composable(Screen.Activation.route) {
                    ActivationScreen(
                        onBack = { navController.popBackStack() },
                        onAdminClick = { navController.navigate(Screen.AdminActivation.route) }
                    )
                }
                composable(Screen.AdminActivation.route) {
                    AdminActivationScreen(onBack = { navController.popBackStack() })
                }
                composable(Screen.Statistics.route) {
                    StatisticsScreen(
                        minimal = minimal,
                        onBack = { navController.popBackStack() },
                        onOpenAdmin = { navController.navigate(Screen.AdminActivation.route) },
                        onOpenPlaylist = { navController.navigate(Screen.PlaylistDetail.createRoute(it)) }
                    )
                }
                composable(
                    route = Screen.Artist.route,
                    arguments = listOf(
                        navArgument("tag") { type = NavType.StringType },
                        navArgument("label") { type = NavType.StringType }
                    )
                ) {
                    GenreScreen(
                        onBack = { navController.popBackStack() },
                        onTrackClick = { navController.navigate(Screen.NowPlaying.route) },
                        onBrowseArtist = { artist -> navController.navigate(Screen.Artist.createRoute(artist)) },
                        onBrowseAlbum = { album -> navController.navigate(Screen.Genre.createRoute(album, album)) },
                        isArtistPage = true
                    )
                }
                composable(
                    route = Screen.Genre.route,
                    arguments = listOf(
                        navArgument("tag") { type = NavType.StringType },
                        navArgument("label") { type = NavType.StringType }
                    )
                ) {
                    GenreScreen(
                        onBack = { navController.popBackStack() },
                        onTrackClick = { navController.navigate(Screen.NowPlaying.route) },
                        onBrowseArtist = { artist -> navController.navigate(Screen.Artist.createRoute(artist)) },
                        onBrowseAlbum = { album -> navController.navigate(Screen.Genre.createRoute(album, album)) }
                    )
                }
                composable(
                    route = Screen.PlaylistDetail.route,
                    arguments = listOf(navArgument("playlistId") { type = NavType.LongType })
                ) {
                    PlaylistDetailScreen(
                        onBack = { navController.popBackStack() },
                        onTrackClick = { navController.navigate(Screen.NowPlaying.route) },
                        onBrowseArtist = { artist -> navController.navigate(Screen.Artist.createRoute(artist)) },
                        onBrowseAlbum = { album -> navController.navigate(Screen.Genre.createRoute(album, album)) }
                    )
                }
            }
        }
    }
}

private fun iconFor(screen: Screen) = when (screen) {
    Screen.Home -> Icons.Filled.Home
    Screen.Search -> Icons.Filled.Search
    Screen.Library -> Icons.Filled.LibraryMusic
    else -> Icons.Filled.Home
}


private fun navLabelFor(screen: Screen) = when (screen) {
    Screen.Home -> "Home"
    Screen.Search -> "Search"
    Screen.Library -> "Library"
    else -> ""
}
