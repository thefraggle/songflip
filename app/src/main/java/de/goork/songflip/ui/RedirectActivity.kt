package de.goork.songflip.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Browser
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import de.goork.songflip.R
import de.goork.songflip.core.cache.AndroidSharedPreferencesCacheStorage
import de.goork.songflip.core.util.UrlUtils
import de.goork.songflip.data.NetworkUtils
import de.goork.songflip.data.PackageUtils
import de.goork.songflip.data.PauseHelper
import de.goork.songflip.data.ProManager
import de.goork.songflip.data.SettingsRepository
import de.goork.songflip.ui.components.OfflineWaitingBottomSheet
import de.goork.songflip.ui.components.PreReleaseBottomSheet
import de.goork.songflip.ui.components.QuickTargetPickerBottomSheet
import de.goork.songflip.ui.theme.SongFlipTheme
import de.goork.songflip.ui.viewmodel.RedirectUiState
import de.goork.songflip.ui.viewmodel.RedirectViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Transparent activity that silently intercepts incoming music links (or shared URLs) in the background,
 * resolves them via RedirectViewModel and launches the target player.
 */
class RedirectActivity : ComponentActivity() {

    companion object {
        const val EXTRA_FORWARDED_FROM_SONGFLIP = "de.goork.songflip.FORWARDED_FROM_SONGFLIP"
        internal const val EXTERNAL_LAUNCH_FINISH_TIMEOUT_MS = 1_500L
        internal const val TIDAL_COLD_START_BOUNCE_WINDOW_MS = 2_400L
        internal const val TIDAL_TRACK_LAUNCH_FINISH_TIMEOUT_MS = 2_600L

        internal fun shouldFinishOnRestartAfterExternalLaunch(
            hasLaunchedExternalTarget: Boolean,
            isFinishing: Boolean
        ): Boolean = hasLaunchedExternalTarget && !isFinishing

        internal fun shouldAttemptTidalColdStartRecovery(
            hasLaunchedExternalTarget: Boolean,
            isFinishing: Boolean,
            pendingTidalTrackId: String?,
            hasAttemptedRecovery: Boolean,
            elapsedSinceLaunchMs: Long
        ): Boolean =
            hasLaunchedExternalTarget &&
                !isFinishing &&
                !pendingTidalTrackId.isNullOrBlank() &&
                !hasAttemptedRecovery &&
                elapsedSinceLaunchMs in 0L..TIDAL_COLD_START_BOUNCE_WINDOW_MS
    }

    private val viewModel by viewModels<RedirectViewModel>()
    private var networkRetryJob: Job? = null
    private var hasLaunchedExternalTarget = false
    private var externalLaunchFinishJob: Job? = null
    private var pendingTidalColdStartTrackId: String? = null
    private var tidalLaunchTimestampMs: Long = 0L
    private var hasAttemptedTidalColdStartRecovery = false
    @Volatile
    private var prefetchedTidalAlbumUrl: String? = null
    private var tidalAlbumPrefetchJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // 0. Loop Break: If this intent was already forwarded by SongFlip, never re-intercept
        if (intent?.getBooleanExtra(EXTRA_FORWARDED_FROM_SONGFLIP, false) == true) {
            finishEphemeralRedirect()
            return
        }

        var fallbackIncomingUri: Uri? = null
        try {
            AndroidSharedPreferencesCacheStorage.init(this)
            ProManager.init(this)
            val settingsRepository = SettingsRepository(this)

            // Extract raw input text from EXTRA_TEXT, ClipData, or Data URI
            val rawInput = when {
                Intent.ACTION_SEND == intent?.action -> {
                    intent.getStringExtra(Intent.EXTRA_TEXT)
                        ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                        ?: intent.dataString
                        ?: intent.data?.toString()
                        ?: ""
                }
                else -> intent?.dataString ?: intent?.data?.toString() ?: ""
            }

            val incomingUrl = UrlUtils.extractCleanUrl(rawInput) ?: rawInput
            if (incomingUrl.isBlank() || (!incomingUrl.startsWith("http://") && !incomingUrl.startsWith("https://"))) {
                finishEphemeralRedirect()
                return
            }

            // 0a. Check if incoming link is SongFlip's own domain (defensive loop & invalid share guard)
            if (UrlUtils.isSongFlipUrl(incomingUrl)) {
                Toast.makeText(this, getString(R.string.share_self_link_notice), Toast.LENGTH_LONG).show()
                finishEphemeralRedirect()
                return
            }

            val incomingUri = Uri.parse(incomingUrl)
            fallbackIncomingUri = incomingUri

            // 1. Check if SongFlip is currently paused
            if (PauseHelper.isCurrentlyPaused(this)) {
                forwardPausedUrl(incomingUri)
                scheduleFinishAfterExternalLaunch()
                return
            }

            // 1a. Check if incoming link is a playlist
            if (UrlUtils.isPlaylistUrl(incomingUrl)) {
                val incomingPlatform = UrlUtils.detectPlatform(incomingUrl)
                val targetPlatform = settingsRepository.targetPlatform
                val isSamePlatform = when (targetPlatform) {
                    "spotify" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.SPOTIFY
                    "appleMusic" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.APPLE_MUSIC
                    "youtubeMusic" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.YOUTUBE_MUSIC
                    "deezer" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.DEEZER
                    "tidal" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.TIDAL
                    "amazonMusic" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.AMAZON_MUSIC
                    "soundcloud" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.SOUNDCLOUD
                    "bandcamp" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.BANDCAMP
                    "qobuz" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.QOBUZ
                    "beatport" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.BEATPORT
                    "audiomack" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.AUDIOMACK
                    "idagio" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.IDAGIO
                    "anghami" -> incomingPlatform == de.goork.songflip.core.model.MusicPlatform.ANGHAMI
                    else -> false
                }
                if (isSamePlatform) {
                    // Issue #63: Same platform -> Open directly in target player without detour to converter
                    openTargetUrl(incomingUrl, targetPlatform)
                    scheduleFinishAfterExternalLaunch()
                    return
                }

                val mainIntent = Intent(this, MainActivity::class.java).apply {
                    putExtra("open_playlist_url", incomingUrl)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(mainIntent)
                finishEphemeralRedirect()
                return
            }

            val isShareAction = Intent.ACTION_SEND == intent?.action
            val hasNetwork = NetworkUtils.isNetworkAvailable(this)
            val isPro = ProManager.proState.value.isPro
            val authToken = ProManager.getAuthToken()

            // Initialize processing in ViewModel only on first launch (not upon configuration changes)
            if (savedInstanceState == null) {
                viewModel.processIncomingUrl(
                    incomingUrl = incomingUrl,
                    targetPlatform = settingsRepository.targetPlatform,
                    askEveryTime = settingsRepository.askEveryTime,
                    hasNetwork = hasNetwork,
                    isShare = isShareAction,
                    isPro = isPro,
                    authToken = authToken,
                    customApiUrl = settingsRepository.customApiUrl,
                    customApiToken = settingsRepository.customApiToken,
                    settingsRepository = settingsRepository
                )
            }

            setContent {
                val isDark = when (settingsRepository.themeMode) {
                    "light" -> false
                    "dark" -> true
                    else -> isSystemInDarkTheme()
                }

                SongFlipTheme(darkTheme = isDark) {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                    // Issue #210: 350ms threshold prevents UI flicker for instantaneous L1/L2 cache hits
                    var showResolvingOverlay by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(350L)
                        showResolvingOverlay = true
                    }

                    when (val state = uiState) {
                        is RedirectUiState.Idle -> {
                            if (showResolvingOverlay) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surface
                                        ),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.5.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = stringResource(R.string.listen_status_resolving),
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        is RedirectUiState.QuickPicker -> {
                            QuickTargetPickerBottomSheet(
                                trackTitle = state.trackTitle,
                                artistName = state.artistName,
                                isResolving = state.isResolving,
                                selectedPlatformKey = state.selectedPlatformKey,
                                isPro = ProManager.proState.value.isPro,
                                onShareUniversalLink = {
                                    if (ProManager.proState.value.isPro) {
                                        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                            val canonical = kotlinx.coroutines.withTimeoutOrNull(8000L) {
                                                if (UrlUtils.isShortLinkDomain(state.incomingUrl)) {
                                                    de.goork.songflip.core.engine.SongLinkEngine.shared.resolveCanonicalUrl(state.incomingUrl)
                                                } else {
                                                    state.incomingUrl
                                                }
                                            } ?: state.incomingUrl
                                            val targetKey = state.selectedPlatformKey.orEmpty().ifBlank { "youtubeMusic" }
                                            val isPlaylist = UrlUtils.isPlaylistUrl(canonical)
                                            val shareUrl = if (isPlaylist) {
                                                ProManager.getPlaylistWebShareUrl(canonical, targetKey)
                                            } else {
                                                ProManager.getUniversalWebShareUrl(canonical)
                                            }
                                            if (isPlaylist) {
                                                ProManager.warmupPlaylistShare(canonical, targetKey)
                                            } else {
                                                ProManager.warmupUniversalShare(canonical)
                                            }
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                clipboard?.setPrimaryClip(ClipData.newPlainText("SongFlip Universal Link", shareUrl))
                                                Toast.makeText(applicationContext, getString(R.string.share_universal_link_copied), Toast.LENGTH_SHORT).show()
                                                de.goork.songflip.core.analytics.AptabaseClient.shared.trackSharePageGenerated(target = "android_quick_picker")
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, shareUrl)
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                val chooser = Intent.createChooser(shareIntent, getString(R.string.share_universal_link)).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                try {
                                                    startActivity(chooser)
                                                } catch (e: Exception) {
                                                    android.util.Log.d("RedirectActivity", "Share chooser launch failed: ${e.message}")
                                                }
                                                finishEphemeralRedirect()
                                            }
                                        }
                                    } else {
                                        val paywallIntent = Intent(this@RedirectActivity, MainActivity::class.java).apply {
                                            putExtra("show_pro_paywall", true)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                        }
                                        startActivity(paywallIntent)
                                        finishEphemeralRedirect()
                                    }
                                },
                                onPlatformSelected = { key ->
                                    viewModel.onQuickPickerPlatformSelected(
                                        platformKey = key,
                                        hasNetwork = NetworkUtils.isNetworkAvailable(this@RedirectActivity),
                                        isPro = ProManager.proState.value.isPro,
                                        authToken = ProManager.getAuthToken(),
                                        settingsRepository = settingsRepository
                                    )
                                },
                                onDismissRequest = {
                                    forwardOriginalUrl(incomingUri)
                                    finishEphemeralRedirect()
                                }
                            )
                        }
                        is RedirectUiState.OfflineWaiting -> {
                            // Listen for network reconnect; restarts cleanly if manual retry fails
                            LaunchedEffect(state.incomingUrl, state.isRetrying) {
                                if (!state.isRetrying) {
                                    NetworkUtils.observeNetworkAvailability(this@RedirectActivity)
                                        .collect { isAvailable ->
                                            if (isAvailable) {
                                                viewModel.retryOffline(
                                                    isPro = ProManager.proState.value.isPro,
                                                    authToken = ProManager.getAuthToken(),
                                                    settingsRepository = settingsRepository
                                                )
                                            }
                                        }
                                }
                            }

                            OfflineWaitingBottomSheet(
                                isRetrying = state.isRetrying,
                                onRetry = {
                                    viewModel.retryOffline(
                                        isPro = ProManager.proState.value.isPro,
                                        authToken = ProManager.getAuthToken(),
                                        settingsRepository = settingsRepository
                                    )
                                },
                                onDismissRequest = {
                                    networkRetryJob?.cancel()
                                    forwardOriginalUrl(incomingUri)
                                    finishEphemeralRedirect()
                                }
                            )
                        }
                        is RedirectUiState.PreReleaseDetected -> {
                            PreReleaseBottomSheet(
                                title = state.title,
                                artist = state.artist,
                                targetPlatformKey = state.targetPlatform,
                                onPreSaveSpotify = {
                                    val spotifyUri = state.nativeSpotifyUri ?: state.originalUrl
                                    openTargetUrl(spotifyUri, "spotify")
                                    scheduleFinishAfterExternalLaunch()
                                },
                                onSearchTarget = {
                                    openTargetUrl(state.targetSearchUrl, state.targetPlatform)
                                    scheduleFinishAfterExternalLaunch()
                                },
                                onDismiss = {
                                    forwardOriginalUrl(incomingUri)
                                    finishEphemeralRedirect()
                                }
                            )
                        }
                        is RedirectUiState.LaunchTarget -> {
                            LaunchedEffect(state) {
                                val toastText = if (state.isSearchFallback) {
                                    val targetName = PackageUtils.getPlatformDisplayName(state.platform.substringBefore("_"))
                                    getString(R.string.redirect_search_fallback_toast, targetName)
                                } else {
                                    state.feedbackText
                                }
                                toastText?.let {
                                    Toast.makeText(applicationContext, it, Toast.LENGTH_SHORT).show()
                                }
                                openTargetUrl(state.targetUrl, state.platform, state.nativeAppUri)
                                scheduleFinishAfterExternalLaunch()
                            }
                        }
                        is RedirectUiState.OpenPlaylistInMain -> {
                            LaunchedEffect(state) {
                                val mainIntent = Intent(this@RedirectActivity, MainActivity::class.java).apply {
                                    putExtra("open_playlist_url", state.playlistUrl)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                }
                                startActivity(mainIntent)
                                finishEphemeralRedirect()
                            }
                        }
                        is RedirectUiState.DirectShareUniversal -> {
                            LaunchedEffect(state) {
                                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clip = ClipData.newPlainText("SongFlip Universal Link", state.shareUrl)
                                clipboard?.setPrimaryClip(clip)

                                de.goork.songflip.core.analytics.AptabaseClient.shared.trackSharePageGenerated(target = "share_sheet_same_platform")

                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, state.shareUrl)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                val chooser = Intent.createChooser(shareIntent, getString(R.string.share_universal_link)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                startActivity(chooser)
                                Toast.makeText(applicationContext, getString(R.string.share_universal_link_copied), Toast.LENGTH_SHORT).show()
                                finishEphemeralRedirect()
                            }
                        }
                        is RedirectUiState.ForwardOriginal -> {
                            LaunchedEffect(state) {
                                if (state.showErrorToast) {
                                    val errorMsg = when {
                                        state.isPrivatePlaylist -> getString(R.string.playlist_error_private_toast)
                                        !state.unsupportedServiceName.isNullOrBlank() -> getString(R.string.unsupported_music_service_toast, state.unsupportedServiceName)
                                        state.isUnsupportedDomain -> getString(R.string.unsupported_domain_toast)
                                        state.isPlaylistNotSupported -> getString(R.string.playlist_not_supported_toast)
                                        else -> getString(R.string.redirect_error_toast)
                                    }
                                    Toast.makeText(
                                        applicationContext,
                                        errorMsg,
                                        if (state.isUnsupportedDomain || state.isPrivatePlaylist) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
                                    ).show()
                                }
                                val forwarded = forwardOriginalUrl(state.uri)
                                if (!forwarded && state.showErrorToast) {
                                    startActivity(
                                        Intent(this@RedirectActivity, MainActivity::class.java).apply {
                                            putExtra("open_search", true)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                        }
                                    )
                                }
                                finishEphemeralRedirect()
                            }
                        }
                        is RedirectUiState.Dismiss -> {
                            LaunchedEffect(Unit) {
                                finishEphemeralRedirect()
                            }
                        }
                    }
                }
            }

        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            try {
                fallbackIncomingUri?.let { forwardOriginalUrl(it) }
            } catch (forwardError: Throwable) {
                // Last resort already failed; log so it shows up instead of vanishing silently.
                android.util.Log.w("RedirectActivity", "Forwarding original URL after error failed", forwardError)
            }
            finishEphemeralRedirect()
        }
    }

    /**
     * Opens target music link directly in target player app if installed (explicit package launch),
     * completely eliminating intent disambiguation dialogs and infinite intercept loops.
     * Uses native URI schemas for Spotify, Deezer, Tidal for zero latency.
     */
    private fun openTargetUrl(rawUrl: String, targetPlatformKey: String, candidateNativeUri: String? = null) {
        val url = if (rawUrl.contains("music.music.youtube.com")) {
            rawUrl.replace("music.music.youtube.com", "music.youtube.com")
        } else rawUrl

        if (!UrlUtils.isSafeTargetUrl(url)) {
            android.util.Log.w("RedirectActivity", "Blocked unsafe target URL: $url")
            finishEphemeralRedirect()
            return
        }

        de.goork.songflip.data.ShortcutHelper.updateShortcuts(this)
        val (targetPackage, nativeUriString) = PackageUtils.resolveEffectiveLaunchTarget(this, url, targetPlatformKey, candidateNativeUri)

        // Stage 1: Explicit target app launch (fastest, zero intent disambiguation, includes native search/play intents)
        if (targetPackage != null) {
            try {
                val orderedIntents = PackageUtils.buildOrderedPlayerLaunchIntents(url, nativeUriString, targetPackage)
                val resolvedIntent = orderedIntents.firstOrNull { candidateIntent ->
                    packageManager.resolveActivity(candidateIntent, 0) != null
                }
                if (resolvedIntent != null) {
                    startActivity(resolvedIntent)
                    if (targetPackage == PackageUtils.OFFICIAL_TIDAL_PACKAGE) {
                        val tidalTrackId = PackageUtils.extractTidalTrackId(url)
                            ?: PackageUtils.extractTidalTrackId(nativeUriString)
                        if (tidalTrackId != null) {
                            armTidalColdStartRecovery(tidalTrackId)
                        }
                    }
                    return
                }
            } catch (e: Exception) {
                android.util.Log.d("RedirectActivity", "Ordered target launch failed for $targetPackage: ${e.message}")
            }
        }

        // When target app is missing (e.g. YouTube Music app not installed), adapt URL for web / generic fallback
        val effectiveUrl = PackageUtils.toWebFallbackUrl(url, targetPlatformKey)

        // Stage 2: Implicit player intent (dispatch to discovered music player handler excluding SongFlip & browsers)
        try {
            val genericIntent = Intent(Intent.ACTION_VIEW, Uri.parse(effectiveUrl)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val handlers = packageManager.queryIntentActivities(genericIntent, 0)
                .map { it.activityInfo.packageName }
                .filter { it != packageName && !PackageUtils.isGenericBrowser(it) }

            if (handlers.isNotEmpty()) {
                val bestHandler = if (targetPackage != null && handlers.contains(targetPackage)) {
                    targetPackage
                } else {
                    handlers.first()
                }
                val launchIntent = Intent(Intent.ACTION_VIEW, Uri.parse(effectiveUrl)).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    setPackage(bestHandler)
                    putExtra(EXTRA_FORWARDED_FROM_SONGFLIP, true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(launchIntent)
                return
            }
        } catch (e: Exception) {
            android.util.Log.w("RedirectActivity", "Explicit player launch failed, falling back to browser: ${e.message}")
        }

        // Stage 3: Safe web browser fallback
        openInBrowser(Uri.parse(effectiveUrl))
    }

    /**
     * When SongFlip is paused, pass the link straight to the native source app if installed
     * (excluding SongFlip itself and generic browsers), falling back to the web browser.
     */
    private fun forwardPausedUrl(uri: Uri) {
        val rawUrl = uri.toString()
        val sourcePlatformKey = PauseHelper.resolvePausedSourcePlatformKey(rawUrl)
        if (sourcePlatformKey != null) {
            val (targetPackage, nativeUriString) = PackageUtils.resolveEffectiveLaunchTarget(
                this,
                rawUrl,
                sourcePlatformKey
            )
            if (targetPackage != null) {
                try {
                    val appIntent = PackageUtils.buildExplicitPlayerLaunchIntent(nativeUriString, targetPackage)
                    startActivity(appIntent)
                    if (targetPackage == PackageUtils.OFFICIAL_TIDAL_PACKAGE) {
                        val tidalTrackId = PackageUtils.extractTidalTrackId(rawUrl)
                            ?: PackageUtils.extractTidalTrackId(nativeUriString)
                        if (tidalTrackId != null) {
                            armTidalColdStartRecovery(tidalTrackId)
                        }
                    }
                    return
                } catch (e: Exception) {
                    android.util.Log.w(
                        "RedirectActivity",
                        "Paused native launch failed for $targetPackage, falling back to browser: ${e.message}"
                    )
                }
            }
        }
        openInBrowser(uri)
    }

    /**
     * Forwards original music URL to web browser when redirect is disabled, paused, or resolution fails.
     */
    private fun forwardOriginalUrl(uri: Uri): Boolean {
        return openInBrowser(uri)
    }

    private fun openInBrowser(uri: Uri): Boolean {
        val launched = de.goork.songflip.data.PackageUtils.openWebFallback(this, uri.toString())
        if (!launched) {
            android.util.Log.e("RedirectActivity", "Failed to launch web fallback for $uri")
        }
        return launched
    }

    private fun suppressTransitionAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun finishEphemeralRedirect() {
        try {
            finishAndRemoveTask()
        } catch (_: Throwable) {
            finish()
        }
        suppressTransitionAnimation()
    }

    /**
     * Prefetches the parent album App Link (`https://tidal.com/album/<albumId>`) in parallel while
     * Tidal's `/track/<id>` trampoline runs. If Tidal is cold-started and bounces back to
     * `onRestart()`, SongFlip recovers immediately to the album page (#317).
     */
    private fun armTidalColdStartRecovery(trackId: String) {
        pendingTidalColdStartTrackId = trackId
        tidalLaunchTimestampMs = android.os.SystemClock.elapsedRealtime()
        hasAttemptedTidalColdStartRecovery = false
        prefetchedTidalAlbumUrl = null
        tidalAlbumPrefetchJob?.cancel()
        tidalAlbumPrefetchJob = lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            prefetchedTidalAlbumUrl = PackageUtils.fetchTidalParentAlbumAppLink(trackId)
        }
    }

    private fun launchTidalColdStartRecoveryIntent(albumUrl: String?) {
        try {
            if (!albumUrl.isNullOrBlank()) {
                val albumIntent = PackageUtils.buildExplicitPlayerLaunchIntent(
                    candidateUri = albumUrl,
                    targetPackage = PackageUtils.OFFICIAL_TIDAL_PACKAGE
                )
                if (packageManager.resolveActivity(albumIntent, 0) != null) {
                    startActivity(albumIntent)
                    return
                }
            }
            val launcherIntent = packageManager.getLaunchIntentForPackage(PackageUtils.OFFICIAL_TIDAL_PACKAGE)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launcherIntent != null) {
                startActivity(launcherIntent)
            }
        } catch (e: Exception) {
            android.util.Log.w("RedirectActivity", "Tidal cold-start recovery launch failed: ${e.message}")
        }
    }

    /**
     * Keeps RedirectActivity's isolated task & foreground window token alive briefly even across
     * opaque external trampoline `onStop()` transitions, preventing Android 15/16 BAL from blocking
     * async deep-link resolvers (such as Tidal's `/track/<id>` -> album lookup) while passing touches through.
     */
    private fun scheduleFinishAfterExternalLaunch() {
        hasLaunchedExternalTarget = true
        suppressTransitionAnimation()
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        val timeoutMs = if (!pendingTidalColdStartTrackId.isNullOrBlank() && !hasAttemptedTidalColdStartRecovery) {
            TIDAL_TRACK_LAUNCH_FINISH_TIMEOUT_MS
        } else {
            EXTERNAL_LAUNCH_FINISH_TIMEOUT_MS
        }
        externalLaunchFinishJob?.cancel()
        externalLaunchFinishJob = lifecycleScope.launch {
            kotlinx.coroutines.delay(timeoutMs)
            if (!isFinishing) {
                finishEphemeralRedirect()
            }
        }
    }

    override fun onRestart() {
        super.onRestart()
        val elapsedMs = if (tidalLaunchTimestampMs > 0L) {
            android.os.SystemClock.elapsedRealtime() - tidalLaunchTimestampMs
        } else {
            -1L
        }
        if (shouldAttemptTidalColdStartRecovery(
                hasLaunchedExternalTarget = hasLaunchedExternalTarget,
                isFinishing = isFinishing,
                pendingTidalTrackId = pendingTidalColdStartTrackId,
                hasAttemptedRecovery = hasAttemptedTidalColdStartRecovery,
                elapsedSinceLaunchMs = elapsedMs
            )
        ) {
            hasAttemptedTidalColdStartRecovery = true
            externalLaunchFinishJob?.cancel()
            val readyAlbum = prefetchedTidalAlbumUrl
            if (!readyAlbum.isNullOrBlank()) {
                launchTidalColdStartRecoveryIntent(readyAlbum)
                scheduleFinishAfterExternalLaunch()
            } else {
                lifecycleScope.launch {
                    kotlinx.coroutines.withTimeoutOrNull(900L) {
                        tidalAlbumPrefetchJob?.join()
                    }
                    if (!isFinishing) {
                        launchTidalColdStartRecoveryIntent(prefetchedTidalAlbumUrl)
                        scheduleFinishAfterExternalLaunch()
                    }
                }
            }
            return
        }
        if (shouldFinishOnRestartAfterExternalLaunch(hasLaunchedExternalTarget, isFinishing)) {
            externalLaunchFinishJob?.cancel()
            tidalAlbumPrefetchJob?.cancel()
            finishEphemeralRedirect()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        externalLaunchFinishJob?.cancel()
        tidalAlbumPrefetchJob?.cancel()
        networkRetryJob?.cancel()
    }
}
