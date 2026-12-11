package com.wavelength.music

import android.Manifest
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateColor
import androidx.compose.foundation.background
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.Coil
import coil.request.ImageRequest
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.wavelength.music.ui.components.OfflineBanner
import com.wavelength.music.playback.FloatingIslandService
import com.wavelength.music.data.repository.VisualThemeMode
import com.wavelength.music.data.repository.SettingsRepository
import com.wavelength.music.ui.nowplaying.PlayerViewModel
import com.wavelength.music.ui.navigation.WavelengthNavHost
import com.wavelength.music.ui.settings.AppSettingsViewModel
import com.wavelength.music.ui.splash.AzMusicSplashScreen
import com.wavelength.music.ui.theme.WavelengthTheme
import com.wavelength.music.ui.theme.AzMusicBlue
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private var updateDownloadReceiver: BroadcastReceiver? = null
    private var updateWatcher: Job? = null
    private var updateRetryCount by mutableStateOf(0)
    private val updaterClient by lazy { OkHttpClient.Builder().callTimeout(15, java.util.concurrent.TimeUnit.SECONDS).build() }
    private val updaterPrefs by lazy {
        getSharedPreferences("azmusic_updater", Context.MODE_PRIVATE)
    }

    override fun onStart() {
        super.onStart()
        getSharedPreferences(FloatingIslandService.VISIBILITY_PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(FloatingIslandService.KEY_APP_VISIBLE, true).apply()
        sendBroadcast(
            Intent(FloatingIslandService.ACTION_APP_FOREGROUND).setPackage(packageName)
        )
    }

    override fun onStop() {
        updateWatcher?.cancel()
        updateWatcher = null
        getSharedPreferences(FloatingIslandService.VISIBILITY_PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(FloatingIslandService.KEY_APP_VISIBLE, false).apply()
        sendBroadcast(
            Intent(FloatingIslandService.ACTION_APP_BACKGROUND).setPackage(packageName)
        )
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        // The preference survives process/Recents removal, but an overlay Service does not.
        // Recreate Live Island whenever AzMusic itself is launched again.
        if (settingsRepository.state.value.floatingIslandEnabled && Settings.canDrawOverlays(this)) {
            startService(Intent(this, FloatingIslandService::class.java))
        }

        val runtime = Runtime.getRuntime()
        android.util.Log.i("AzMusicDiagnostics", "Startup heap bytes=${runtime.totalMemory() - runtime.freeMemory()}")
        setContent {
            val settingsViewModel: AppSettingsViewModel = hiltViewModel()
            val settings by settingsViewModel.state.collectAsStateWithLifecycle()
            val playerViewModel: PlayerViewModel = hiltViewModel()
            // The app background needs artwork changes, never playback-position ticks.
            val artworkFlow = remember(playerViewModel) {
                playerViewModel.state.map { it.currentTrack?.albumArtUrl }.distinctUntilChanged()
            }
            val artworkUrl by artworkFlow.collectAsStateWithLifecycle(initialValue = null)
            var albumAdaptiveAccent by remember { mutableStateOf<Color?>(null) }

            LaunchedEffect(
                artworkUrl,
                settings.visualThemeMode
            ) {
                albumAdaptiveAccent = if (settings.visualThemeMode == VisualThemeMode.ALBUM_ADAPTIVE) {
                    loadAppAlbumAccent(this@MainActivity, artworkUrl)
                } else {
                    null
                }
            }
            val updateScope = androidx.compose.runtime.rememberCoroutineScope()
            var manualStatus by remember { mutableStateOf<String?>(null) }
            var checkingForUpdate by remember { mutableStateOf(false) }
            var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
            var dismissedBuild by remember(updateRetryCount) { mutableStateOf<Long?>(null) }
            var showSplash by remember { mutableStateOf(savedInstanceState == null && settings.experienceMode == com.wavelength.music.data.repository.AppExperienceMode.NORMAL) }

            LaunchedEffect(Unit) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    while (true) {
                        val available = checkForUpdate()
                        if (available != null) updateInfo = available
                        delay(UPDATE_CHECK_INTERVAL_MS)
                    }
                }
            }

            LaunchedEffect(showSplash) {
                if (!showSplash && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            // Keep AzMusic's brand accent constant across every theme. Album-adaptive colors may
            // still influence ambient backgrounds, but controls/selection/playback identity stay blue.
            val targetAccent = AzMusicBlue
            val animatedAccent by animateColorAsState(
                targetValue = targetAccent,
                animationSpec = tween(if (settings.animateThemeTransitions) 500 else 0),
                label = "appThemeAccent"
            )

            WavelengthTheme(
                theme = settings.theme,
                customLiquidAccent = animatedAccent,
                glassmorphismEnabled = settings.visualThemeMode == VisualThemeMode.GLASSMORPHISM,
                neomorphismEnabled = settings.visualThemeMode == VisualThemeMode.NEOMORPHISM,
                amoledEnabled = settings.visualThemeMode == VisualThemeMode.AMOLED,
                visualThemeMode = settings.visualThemeMode,
                minimal = settings.experienceMode == com.wavelength.music.data.repository.AppExperienceMode.MINIMAL,
                animateTransitions = settings.animateThemeTransitions
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    OfflineBanner()
                    val auroraColors = if (settings.visualThemeMode == VisualThemeMode.AURORA) {
                    val aurora = rememberInfiniteTransition(label = "auroraTheme")
                    val auroraA by aurora.animateColor(
                        initialValue = Color(0xFF0A2342),
                        targetValue = Color(0xFF4C1D95),
                        animationSpec = infiniteRepeatable(
                            animation = tween(4200),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "auroraA"
                    )
                    val auroraB by aurora.animateColor(
                        initialValue = Color(0xFF0E7490),
                        targetValue = Color(0xFF312E81),
                        animationSpec = infiniteRepeatable(
                            animation = tween(5200),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "auroraB"
                    )

                    auroraA to auroraB
                    } else Color.Black to Color.Black
                    val auroraA = auroraColors.first
                    val auroraB = auroraColors.second
                    val bgTopTarget = when (settings.visualThemeMode) {
                        VisualThemeMode.GLASSMORPHISM -> animatedAccent.copy(alpha = 0.32f)
                        VisualThemeMode.NEOMORPHISM -> Color(0xFF303846)
                        VisualThemeMode.AMOLED -> Color.Black
                        VisualThemeMode.ALBUM_ADAPTIVE -> Color.Transparent
                        VisualThemeMode.AURORA -> auroraA
                        VisualThemeMode.LIQUID -> animatedAccent.copy(alpha = 0.22f)
                        VisualThemeMode.SOLID -> Color.Black
                    }
                    val bgBottomTarget = when (settings.visualThemeMode) {
                        VisualThemeMode.GLASSMORPHISM -> Color(0xFF0A1628)
                        VisualThemeMode.NEOMORPHISM -> Color(0xFF1B2029)
                        VisualThemeMode.AMOLED -> Color.Black
                        VisualThemeMode.ALBUM_ADAPTIVE -> Color.Transparent
                        VisualThemeMode.AURORA -> auroraB
                        VisualThemeMode.LIQUID -> Color(0xFF101522)
                        VisualThemeMode.SOLID -> Color.Black
                    }
                    val transitionMs = if (settings.animateThemeTransitions) 520 else 0
                    val bgTop by animateColorAsState(bgTopTarget, tween(transitionMs), label = "themeBgTop")
                    val bgBottom by animateColorAsState(bgBottomTarget, tween(transitionMs), label = "themeBgBottom")
                    val appSurface = if (settings.experienceMode == com.wavelength.music.data.repository.AppExperienceMode.MINIMAL) Modifier.background(MinimalBackgroundBrush) else Modifier.background(
                        Brush.verticalGradient(listOf(bgTop, bgBottom))
                    )
                    Box(modifier = Modifier.fillMaxWidth().weight(1f).then(appSurface)) {
                        when (settings.visualThemeMode) {
                            VisualThemeMode.LIQUID -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(
                                                    animatedAccent.copy(alpha = 0.22f),
                                                    Color.Transparent
                                                ),
                                                radius = 900f
                                            )
                                        )
                                )
                            }
                            VisualThemeMode.GLASSMORPHISM -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = 0.08f),
                                                    animatedAccent.copy(alpha = 0.12f),
                                                    Color.Transparent
                                                ),
                                                radius = 760f
                                            )
                                        )
                                )
                            }
                            VisualThemeMode.NEOMORPHISM -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    Color.White.copy(alpha = 0.035f),
                                                    Color.Transparent,
                                                    Color.Black.copy(alpha = 0.18f)
                                                )
                                            )
                                        )
                                )
                            }
                            VisualThemeMode.ALBUM_ADAPTIVE -> Unit
                            VisualThemeMode.AURORA -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    auroraA.copy(alpha = 0.56f),
                                                    Color.Transparent,
                                                    auroraB.copy(alpha = 0.52f)
                                                )
                                            )
                                        )
                                )
                            }
                            VisualThemeMode.AMOLED, VisualThemeMode.SOLID -> Unit
                        }
                        WavelengthNavHost(
                            updateStatus = manualStatus,
                            checkingForUpdate = checkingForUpdate,
                            onCheckForUpdate = {
                                if (!checkingForUpdate) {
                                    checkingForUpdate = true
                                    manualStatus = "Checking…"
                                    updateScope.launch {
                                        try {
                                            if (updaterPrefs.getLong(KEY_PENDING_DOWNLOAD_ID, -1L) != -1L) {
                                                manualStatus = "An update download is already active."
                                                return@launch
                                            }
                                            val latest = checkForUpdate(force = true)
                                            updateInfo = latest
                                            dismissedBuild = null
                                            manualStatus = latest?.let { "Latest build: ${it.buildNumber}" }
                                                ?: "You are on the latest available build."
                                        } catch (cancel: kotlinx.coroutines.CancellationException) {
                                            throw cancel
                                        } catch (_: Exception) {
                                            manualStatus = "Couldn't check for updates. Try again."
                                        } finally {
                                            checkingForUpdate = false
                                        }
                                    }
                                }
                            }
                        )
                    }
                }

                val available = updateInfo
                if (available != null && available.buildNumber != dismissedBuild) {
                    AlertDialog(
                        onDismissRequest = { dismissedBuild = available.buildNumber },
                        title = { Text("AzMusic update available") },
                        text = {
                            Text(
                                "A newer GitHub release is available (build ${available.buildNumber}). " +
                                    "Installed build: ${BuildConfig.VERSION_CODE}."
                            )
                        },
                        dismissButton = {
                            TextButton(onClick = { dismissedBuild = available.buildNumber }) {
                                Text("Later")
                            }
                        },
                        confirmButton = {
                            Button(onClick = {
                                if (canInstallPackages()) {
                                    downloadAndInstall(available)
                                } else {
                                    updaterPrefs.edit()
                                        .putString(KEY_PENDING_APK_URL, available.apkUrl)
                                        .putLong(KEY_PENDING_BUILD_NUMBER, available.buildNumber)
                                        .apply()
                                    openUnknownAppsSettings()
                                }
                                dismissedBuild = available.buildNumber
                            }) {
                                Text("Download & install")
                            }
                        }
                    )
                }

                if (showSplash) {
                    AzMusicSplashScreen(
                        onFinished = { showSplash = false }
                    )
                }
                }
            }
        }
    }

    private suspend fun loadAppAlbumAccent(context: Context, url: String?): Color? {
        if (url.isNullOrBlank()) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .build()
                val drawable = Coil.imageLoader(context).execute(request).drawable ?: return@runCatching null
                val bitmap = drawable.toBitmap()
                val palette = Palette.from(bitmap).generate()
                val fallback = palette.dominantSwatch?.rgb ?: return@runCatching null
                Color(
                    palette.vibrantSwatch?.rgb
                        ?: palette.lightVibrantSwatch?.rgb
                        ?: palette.mutedSwatch?.rgb
                        ?: fallback
                )
            }.getOrNull()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!canInstallPackages()) return

        val pendingDownloadId = updaterPrefs.getLong(KEY_PENDING_DOWNLOAD_ID, -1L)
        if (pendingDownloadId != -1L) {
            watchDownloadAndLaunchInstaller(pendingDownloadId)
            return
        }

        val pendingUrl = updaterPrefs.getString(KEY_PENDING_APK_URL, null)
        val pendingBuild = updaterPrefs.getLong(KEY_PENDING_BUILD_NUMBER, -1L)
        if (!pendingUrl.isNullOrBlank() && pendingBuild > 0L) {
            updaterPrefs.edit()
                .remove(KEY_PENDING_APK_URL)
                .remove(KEY_PENDING_BUILD_NUMBER)
                .apply()
            downloadAndInstall(UpdateInfo(pendingBuild, pendingUrl))
        }
    }

    private suspend fun checkForUpdate(force: Boolean = false): UpdateInfo? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val age = now - updaterPrefs.getLong("last_release_check", 0L)
        if (!force && age in 0 until UPDATE_CHECK_INTERVAL_MS) {
            val cachedBuild = updaterPrefs.getLong("cached_release_build", -1L)
            val cachedUrl = updaterPrefs.getString("cached_release_url", null)
            return@withContext if (cachedBuild > BuildConfig.VERSION_CODE && cachedUrl != null) {
                UpdateInfo(cachedBuild, cachedUrl)
            } else null
        }
        runCatching {
            val request = Request.Builder()
                .url("https://api.github.com/repos/Mhd-Azeem/music-app-azeem/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AzMusic-Updater")
                .header("Cache-Control", "no-cache")
                .build()

            updaterClient.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Release lookup failed" }
                val json = JSONObject(response.body?.string().orEmpty())
                val releaseBody = json.optString("body")
                val buildNumber = Regex("Build number:\\s*(\\d+)")
                    .find(releaseBody)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toLongOrNull()
                    ?: error("Release metadata incomplete")

                if (buildNumber <= BuildConfig.VERSION_CODE.toLong()) {
                    updaterPrefs.edit().putLong("last_release_check", now)
                        .remove("cached_release_build").remove("cached_release_url").apply()
                    return@use null
                }

                val assets = json.optJSONArray("assets") ?: error("Release metadata incomplete")
                var apkUrl: String? = null
                for (index in 0 until assets.length()) {
                    val asset = assets.optJSONObject(index) ?: continue
                    val name = asset.optString("name")
                    if (name == "AzMusic.apk") {
                        apkUrl = asset.optString("browser_download_url")
                        if (apkUrl.isNotBlank()) break
                    }
                }

                val url = apkUrl?.takeIf {
                    it == "https://github.com/Mhd-Azeem/music-app-azeem/releases/download/latest/AzMusic.apk"
                } ?: error("Release metadata incomplete")
                updaterPrefs.edit().putLong("last_release_check", now)
                    .putLong("cached_release_build", buildNumber).putString("cached_release_url", url).apply()
                UpdateInfo(buildNumber = buildNumber, apkUrl = url)
            }
        }.getOrElse { failure ->
            if (force || failure is kotlinx.coroutines.CancellationException) throw failure
            null
        }
    }

    private fun canInstallPackages(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()
    }

    private fun openUnknownAppsSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Toast.makeText(
                this,
                "Allow AzMusic to install updates. When you return, the update will continue automatically.",
                Toast.LENGTH_LONG
            ).show()
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    private fun downloadAndInstall(info: UpdateInfo) {
        if (updaterPrefs.getLong(KEY_PENDING_DOWNLOAD_ID, -1L) != -1L) return
        val downloadManager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val fileName = "AzMusic-update-${info.buildNumber}-${System.currentTimeMillis()}.apk"
        val request = DownloadManager.Request(Uri.parse(info.apkUrl))
            .setTitle("AzMusic update")
            .setDescription("Downloading build ${info.buildNumber}")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, fileName)

        val downloadId = try {
            downloadManager.enqueue(request)
        } catch (_: RuntimeException) {
            Toast.makeText(this, "Could not start the update download. Please try again.", Toast.LENGTH_LONG).show()
            updateRetryCount++
            return
        }
        updaterPrefs.edit().putLong(KEY_PENDING_DOWNLOAD_ID, downloadId).apply()
        Toast.makeText(this, "AzMusic update downloading…", Toast.LENGTH_SHORT).show()

        // Keep a foreground watcher as the primary path. Some Android builds deliver the
        // DownloadManager completion broadcast late, or won't allow the receiver to launch an
        // activity immediately. While AzMusic is visible, poll this exact download and open the
        // installer the moment it becomes successful. The broadcast receiver and onResume()
        // logic below remain as fallbacks.
        unregisterUpdateDownloadReceiver()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != downloadId) return
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    watchDownloadAndLaunchInstaller(downloadId)
                }
            }
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
        updateDownloadReceiver = receiver
        watchDownloadAndLaunchInstaller(downloadId)
    }

    override fun onPause() {
        updateWatcher?.cancel()
        updateWatcher = null
        super.onPause()
    }

    override fun onDestroy() {
        unregisterUpdateDownloadReceiver()
        super.onDestroy()
    }

    private fun unregisterUpdateDownloadReceiver() {
        updateDownloadReceiver?.let { unregisterReceiver(it) }
        updateDownloadReceiver = null
    }

    private fun watchDownloadAndLaunchInstaller(downloadId: Long) {
        if (updateWatcher?.isActive == true) return
        updateWatcher = lifecycleScope.launch {
            while (!isFinishing && updaterPrefs.getLong(KEY_PENDING_DOWNLOAD_ID, -1L) == downloadId) {
                if (tryLaunchDownloadedUpdate(downloadId)) break
                delay(750L)
            }
        }
    }

    private suspend fun tryLaunchDownloadedUpdate(downloadId: Long): Boolean {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || !canInstallPackages()) return false
        val downloadManager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val (status, uri) = withContext(Dispatchers.IO) {
            val query = DownloadManager.Query().setFilterById(downloadId)
            val status = downloadManager.query(query)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                else null
            }
            val uri = when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> downloadManager.getUriForDownloadedFile(downloadId)
                DownloadManager.STATUS_FAILED -> {
                    downloadManager.remove(downloadId)
                    null
                }
                else -> null
            }
            status to uri
        }
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            updaterPrefs.getLong(KEY_PENDING_DOWNLOAD_ID, -1L) != downloadId
        ) return false

        when (status) {
            DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED -> return false
            DownloadManager.STATUS_SUCCESSFUL -> if (uri != null) {
                finishUpdateDownload()
                launchPackageInstaller(uri)
                return true
            }
        }
        finishUpdateDownload()
        updateRetryCount++
        Toast.makeText(this, "Update download is unavailable. Please try again.", Toast.LENGTH_LONG).show()
        return true
    }

    private fun finishUpdateDownload() {
        updaterPrefs.edit().remove(KEY_PENDING_DOWNLOAD_ID).apply()
        updateWatcher?.cancel()
        updateWatcher = null
        unregisterUpdateDownloadReceiver()
    }

    private fun launchPackageInstaller(uri: Uri) {
        val installIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            data = uri
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            startActivity(installIntent)
        }.recoverCatching {
            startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }.onFailure {
            Toast.makeText(
                this,
                "Download finished. Tap the completed AzMusic download to install it.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private data class UpdateInfo(
        val buildNumber: Long,
        val apkUrl: String
    )

    private companion object {
        const val UPDATE_CHECK_INTERVAL_MS = 2 * 60_000L
        const val KEY_PENDING_DOWNLOAD_ID = "pending_update_download_id"
        const val KEY_PENDING_APK_URL = "pending_update_apk_url"
        const val KEY_PENDING_BUILD_NUMBER = "pending_update_build_number"
    }
}

private val MinimalBackgroundBrush = Brush.linearGradient(listOf(Color(0xFF080808), Color(0xFF140909), Color(0xFF350B10)))
