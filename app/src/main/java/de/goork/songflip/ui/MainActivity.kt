package de.goork.songflip.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import de.goork.songflip.data.PackageUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.compose.animation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import de.goork.songflip.R
import de.goork.songflip.core.cache.AndroidSharedPreferencesCacheStorage
import de.goork.songflip.core.engine.ParsedImportTrack
import de.goork.songflip.core.engine.PlaylistImportParser
import de.goork.songflip.core.engine.PromoBannerManager
import de.goork.songflip.core.engine.SongLinkEngine
import de.goork.songflip.data.AppCheckHelper
import de.goork.songflip.data.DomainVerificationUtils
import de.goork.songflip.data.PauseHelper
import de.goork.songflip.data.ProManager
import de.goork.songflip.data.SettingsRepository
import de.goork.songflip.core.util.UrlUtils
import de.goork.songflip.ui.components.*
import de.goork.songflip.ui.theme.*
import de.goork.songflip.ui.viewmodel.MainViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : AppCompatActivity() {

    private var showPauseSheetState = mutableStateOf(false)
    private var showPaywallSheetState = mutableStateOf(false)
    private var showSearchSheetState = mutableStateOf(false)
    private var flipClipboardRequestedState = mutableStateOf(false)
    private var openPlaylistUrlState = mutableStateOf<String?>(null)
    private val windowFocusState = mutableStateOf(false)
    private val windowFocusEpoch = mutableStateOf(0L)
    private val incomingSharedUrlState = mutableStateOf<String?>(null)

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        windowFocusState.value = hasFocus
        if (hasFocus) {
            windowFocusEpoch.value = System.currentTimeMillis()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AndroidSharedPreferencesCacheStorage.init(this)
        AppCheckHelper.initIfConfigured(this)
        showPauseSheetState.value = intent?.getBooleanExtra("show_pause_sheet", false) == true
        showPaywallSheetState.value = intent?.getBooleanExtra("show_pro_paywall", false) == true
        showSearchSheetState.value = intent?.getBooleanExtra("open_search", false) == true
        openPlaylistUrlState.value = intent?.getStringExtra("open_playlist_url")
            ?.takeIf { isSupportedMusicUrl(it) }
        handleShortcutIntent(intent)

        val shared = intent?.takeIf { it.action == Intent.ACTION_SEND }?.let {
            it.getStringExtra(Intent.EXTRA_TEXT) ?: it.clipData?.takeIf { cd -> cd.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        }?.let { UrlUtils.extractCleanUrl(it) ?: it }
        if (shared != null) {
            if (UrlUtils.isSongFlipUrl(shared)) {
                android.widget.Toast.makeText(this, getString(R.string.share_self_link_notice), android.widget.Toast.LENGTH_LONG).show()
            } else if (isSupportedMusicUrl(shared)) {
                if (UrlUtils.isPlaylistUrl(shared)) {
                    openPlaylistUrlState.value = shared
                } else {
                    incomingSharedUrlState.value = shared
                }
            }
        }

        // Consume intent extras to prevent re-triggering upon activity recreate (e.g. language/theme change)
        intent?.removeExtra("open_playlist_url")
        intent?.removeExtra("show_pause_sheet")
        intent?.removeExtra("show_pro_paywall")
        intent?.removeExtra("open_search")
        if (intent?.action == Intent.ACTION_SEND) {
            intent?.action = null
            intent?.removeExtra(Intent.EXTRA_TEXT)
        }

        val settingsRepo = SettingsRepository(this)
        val savedLang = settingsRepo.appLanguage
        val currentLocales = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()
        val targetLocales = androidx.core.os.LocaleListCompat.forLanguageTags(savedLang)
        if (currentLocales.toLanguageTags() != targetLocales.toLanguageTags()) {
            androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(targetLocales)
        }

        if (savedInstanceState == null) {
            de.goork.songflip.core.analytics.AptabaseClient.shared.trackAppLaunched(
                platform = "Android",
                language = savedLang
            )
        }

        val cachedPromo = settingsRepo.cachedPromoBannerJson
        if (!cachedPromo.isNullOrBlank()) {
            PromoBannerManager.initFromCachedJson(cachedPromo, System.currentTimeMillis())
        }
        PromoBannerManager.fetchPromoBanner(
            currentTimeMs = System.currentTimeMillis(),
            onSuccess = { rawJson ->
                settingsRepo.cachedPromoBannerJson = rawJson
            }
        )

        setContent {
            val themeMode = remember { mutableStateOf(settingsRepo.themeMode) }

            val darkTheme = when (themeMode.value) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }

            SongFlipTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(
                        showPauseSheetOnStart = showPauseSheetState.value,
                        onPauseSheetDismissed = { showPauseSheetState.value = false },
                        showPaywallOnStart = showPaywallSheetState.value,
                        onPaywallOnStartHandled = { showPaywallSheetState.value = false },
                        showSearchOnStart = showSearchSheetState.value,
                        onSearchOnStartHandled = { showSearchSheetState.value = false },
                        flipClipboardRequested = flipClipboardRequestedState.value,
                        onFlipClipboardHandled = { flipClipboardRequestedState.value = false },
                        initialPlaylistUrl = openPlaylistUrlState.value,
                        onPlaylistSheetDismissed = { openPlaylistUrlState.value = null },
                        windowFocused = windowFocusState.value,
                        windowFocusEpoch = windowFocusEpoch.value,
                        incomingSharedUrl = incomingSharedUrlState.value,
                        onIncomingSharedUrlHandled = { incomingSharedUrlState.value = null },
                        onThemeModeChanged = { newMode -> themeMode.value = newMode }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcutIntent(intent)

        val playlistUrl = intent.getStringExtra("open_playlist_url")
            ?.takeIf { isSupportedMusicUrl(it) }
        val shared = intent.takeIf { it.action == Intent.ACTION_SEND }?.let {
            it.getStringExtra(Intent.EXTRA_TEXT) ?: it.clipData?.takeIf { cd -> cd.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        }?.let { UrlUtils.extractCleanUrl(it) ?: it }

        if (shared != null) {
            if (UrlUtils.isSongFlipUrl(shared)) {
                android.widget.Toast.makeText(this, getString(R.string.share_self_link_notice), android.widget.Toast.LENGTH_LONG).show()
            } else if (isSupportedMusicUrl(shared)) {
                if (UrlUtils.isPlaylistUrl(shared)) {
                    openPlaylistUrlState.value = shared
                } else {
                    incomingSharedUrlState.value = shared
                }
            }
        } else if (playlistUrl != null) {
            openPlaylistUrlState.value = playlistUrl
        }

        if (intent.getBooleanExtra("show_pause_sheet", false)) {
            showPauseSheetState.value = true
        }
        if (intent.getBooleanExtra("show_pro_paywall", false)) {
            showPaywallSheetState.value = true
        }
        if (intent.getBooleanExtra("open_search", false)) {
            showSearchSheetState.value = true
        }

        // Consume intent extras
        intent.removeExtra("open_playlist_url")
        intent.removeExtra("show_pause_sheet")
        intent.removeExtra("show_pro_paywall")
        intent.removeExtra("open_search")
        if (intent.action == Intent.ACTION_SEND) {
            intent.action = null
            intent.removeExtra(Intent.EXTRA_TEXT)
        }
    }

    private fun handleShortcutIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            de.goork.songflip.data.ShortcutHelper.ACTION_FLIP_CLIPBOARD -> {
                flipClipboardRequestedState.value = true
                intent.action = null
            }
            de.goork.songflip.data.ShortcutHelper.ACTION_PAUSE_1H -> {
                PauseHelper.setPause(this, 60 * 60 * 1000L)
                Toast.makeText(this, getString(R.string.shortcut_pause_1h_toast), Toast.LENGTH_SHORT).show()
            }
            de.goork.songflip.data.ShortcutHelper.ACTION_PLAY_LAST_SONG -> {
                lifecycleScope.launch {
                    val lastEntry = try {
                        de.goork.songflip.core.engine.SongLinkEngine.shared.cache.getHistoryEntries(1).firstOrNull()
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        de.goork.songflip.core.util.SongFlipLogger.w("MainActivity", "Failed to load last history entry: ${e.message}", e)
                        null
                    }
                    val targetUrl = lastEntry?.targetUrl
                    if (!targetUrl.isNullOrBlank() && de.goork.songflip.core.util.UrlUtils.isSafeTargetUrl(targetUrl)) {
                        try {
                            PackageUtils.launchTargetOrFallback(this@MainActivity, targetUrl, lastEntry.targetPlatformKey)
                        } catch (e: Exception) {
                            de.goork.songflip.core.util.SongFlipLogger.w("MainActivity", "Failed to launch play last song intent: ${e.message}", e)
                            Toast.makeText(this@MainActivity, getString(R.string.shortcut_no_last_song), Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(this@MainActivity, getString(R.string.shortcut_no_last_song), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        de.goork.songflip.data.OAuthFlowCoordinator.onHostActivityPaused()
    }

    override fun onResume() {
        super.onResume()
        de.goork.songflip.data.OAuthFlowCoordinator.onHostActivityResumed()
    }

    override fun onStop() {
        super.onStop()
        de.goork.songflip.data.AcousticRecognizer.stopListening()
    }
}

data class ServiceInfo(
    val key: String,
    val nameResId: Int,
    val brandColor: Color,
    val iconResId: Int
)

data class LanguageItem(
    val code: String,
    val nativeName: String,
    val flag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    showPauseSheetOnStart: Boolean = false,
    onPauseSheetDismissed: () -> Unit = {},
    showPaywallOnStart: Boolean = false,
    onPaywallOnStartHandled: () -> Unit = {},
    showSearchOnStart: Boolean = false,
    onSearchOnStartHandled: () -> Unit = {},
    flipClipboardRequested: Boolean = false,
    onFlipClipboardHandled: () -> Unit = {},
    initialPlaylistUrl: String? = null,
    onPlaylistSheetDismissed: () -> Unit = {},
    windowFocused: Boolean = true,
    windowFocusEpoch: Long = 0L,
    incomingSharedUrl: String? = null,
    onIncomingSharedUrlHandled: () -> Unit = {},
    onThemeModeChanged: (String) -> Unit = {},
    viewModel: MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val repository = remember { SongLinkEngine.shared }
    val settingsRepository = remember { SettingsRepository(context) }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedTargetKey = uiState.targetPlatform
    val selectedLanguage = uiState.appLanguage
    val currentThemeMode = uiState.themeMode
    val isCurrentlyPaused = uiState.isCurrentlyPaused
    val pausedUntilTimestamp = uiState.pausedUntilTimestamp
    val domainStatus = uiState.domainStatus
    val linksActive = uiState.linksActive
    val diagnosisSummary = uiState.diagnosisSummary
    val recentHistory = uiState.recentHistory

    fun refreshStatus() {
        viewModel.refreshStatus()
    }

    val proState by ProManager.proState.collectAsState()
    val isPromoDismissed by PromoBannerManager.isDismissed.collectAsState()
    val promoBannerConfig by PromoBannerManager.config.collectAsState()

    LaunchedEffect(Unit) {
        if (!proState.isPro) {
            val cachedJson = settingsRepository.cachedPromoBannerJson
            if (!cachedJson.isNullOrBlank()) {
                PromoBannerManager.initFromCachedJson(cachedJson, System.currentTimeMillis())
            }
            PromoBannerManager.fetchPromoBanner(
                currentTimeMs = System.currentTimeMillis(),
                onSuccess = { rawJson ->
                    settingsRepository.cachedPromoBannerJson = rawJson
                }
            )
        }
    }

    var showPauseBottomSheet by rememberSaveable { mutableStateOf(showPauseSheetOnStart) }
    var showSettingsBottomSheet by rememberSaveable { mutableStateOf(false) }
    var showHistoryBottomSheet by rememberSaveable { mutableStateOf(false) }
    var showSearchBottomSheet by rememberSaveable { mutableStateOf(false) }
    var showListenBottomSheet by rememberSaveable { mutableStateOf(false) }
    var playerPickerPlatformKey by rememberSaveable { mutableStateOf<String?>(null) }
    var showAppLinksSetupBottomSheet by rememberSaveable { mutableStateOf(false) }
    var openedAppLinksFromSettings by rememberSaveable { mutableStateOf(false) }
    var showProPaywall by rememberSaveable { mutableStateOf(false) }
    var showCouponRedeemDialog by rememberSaveable { mutableStateOf(false) }
    var paywallShownThisSession by rememberSaveable { mutableStateOf(false) }
    var proPaywallSource by rememberSaveable { mutableStateOf("header_pro_badge") }
    var initialShowPromoInPaywall by rememberSaveable { mutableStateOf(false) }
    var showPlaylistConvertSheet by rememberSaveable { mutableStateOf(initialPlaylistUrl) }
    var showPlaylistTargetKey by rememberSaveable { mutableStateOf<String?>(null) }
    var importedPlaylistTracks by remember { mutableStateOf<List<ParsedImportTrack>?>(null) }
    var importedPlaylistTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var showPodcastNoticeSheet by rememberSaveable { mutableStateOf<String?>(null) }
    var showFirstLaunchGuide by rememberSaveable {
        mutableStateOf(!settingsRepository.hasSeenFirstLaunchGuide)
    }
    val activePlaylistConversion by viewModel.activePlaylistConversion.collectAsState()

    val playlistFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                try {
                    val result = withContext(Dispatchers.IO) {
                        var fileName: String? = null
                        var fileSize: Long = -1L
                        val cursor = context.contentResolver.query(uri, null, null, null, null)
                        cursor?.use {
                            if (it.moveToFirst()) {
                                val nameIndex = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                                if (nameIndex != -1) {
                                    fileName = it.getString(nameIndex)
                                }
                                val sizeIndex = it.getColumnIndex(android.provider.OpenableColumns.SIZE)
                                if (sizeIndex != -1) {
                                    fileSize = it.getLong(sizeIndex)
                                }
                            }
                        }

                        // Guard against oversized files (> 15 MB for .zip archives, > 2 MB for text/json/csv)
                        val isZipFile = fileName?.endsWith(".zip", ignoreCase = true) == true
                        val maxAllowedBytes = if (isZipFile) 15 * 1024 * 1024L else 2 * 1024 * 1024L
                        if (fileSize > maxAllowedBytes) {
                            return@withContext null
                        }

                        val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                            val buffer = ByteArray(8192)
                            val out = java.io.ByteArrayOutputStream()
                            var total = 0L
                            while (true) {
                                val read = stream.read(buffer)
                                if (read <= 0) break
                                total += read
                                if (total > 15 * 1024 * 1024L) {
                                    return@withContext null
                                }
                                out.write(buffer, 0, read)
                            }
                            out.toByteArray()
                        } ?: ByteArray(0)

                        val parsed = if (isZipFile || PlaylistImportParser.isZipMagic(rawBytes)) {
                            PlaylistImportParser.parseZipBytes(rawBytes)
                        } else {
                            if (rawBytes.size > 2 * 1024 * 1024) {
                                return@withContext null
                            }
                            PlaylistImportParser.parse(rawBytes.decodeToString(), fileNameHint = fileName)
                        }
                        val cleanTitle = fileName?.substringBeforeLast('.') ?: context.getString(R.string.playlist_import_default_title)
                        Pair(parsed, cleanTitle)
                    }

                    if (result == null || result.first.isEmpty()) {
                        Toast.makeText(context, context.getString(R.string.playlist_import_empty_error), Toast.LENGTH_SHORT).show()
                    } else {
                        val (parsed, cleanTitle) = result
                        importedPlaylistTracks = parsed
                        importedPlaylistTitle = cleanTitle
                        showSearchBottomSheet = false
                        showSettingsBottomSheet = false
                        showPlaylistConvertSheet = "https://songflip.link/file-import/${cleanTitle.hashCode()}"
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    de.goork.songflip.core.util.SongFlipLogger.w("MainActivity", "Failed to read imported playlist file: ${e.message}", e)
                    Toast.makeText(context, context.getString(R.string.playlist_import_empty_error), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Clipboard Smart-Banner State
    var detectedClipboardUrl by remember { mutableStateOf<String?>(null) }
    var dismissedClipboardUrl by remember { mutableStateOf<String?>(null) }
    var lastClipboardCheckTimestamp by remember { mutableStateOf(0L) }

    // Milestone Promo Nudge State
    var activeMilestone by remember { mutableStateOf(settingsRepository.getActiveProNudgeMilestone()) }

    fun checkClipboard(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastClipboardCheckTimestamp < 800L) {
            return
        }
        lastClipboardCheckTimestamp = now

        if (!settingsRepository.autoClipboardDetect) {
            detectedClipboardUrl = null
            return
        }

        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            if (clipboard != null && clipboard.hasPrimaryClip()) {
                val description = clipboard.primaryClipDescription
                if (description?.hasMimeType(android.content.ClipDescription.MIMETYPE_TEXT_PLAIN) == true ||
                    description?.hasMimeType(android.content.ClipDescription.MIMETYPE_TEXT_HTML) == true
                ) {
                    val item = clipboard.primaryClip?.getItemAt(0)
                    val text = item?.text?.toString() ?: item?.uri?.toString()
                    if (!text.isNullOrBlank()) {
                        val clean = UrlUtils.extractCleanUrl(text)
                        if (clean != null && isSupportedMusicUrl(clean)) {
                            if (clean != dismissedClipboardUrl) {
                                detectedClipboardUrl = clean
                                // Privacy: Do not prefetch over the network unprompted; prefetch only occurs when user interacts with the banner
                            }
                            return
                        }
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.d("MainActivity", "Clipboard check ignored: ${e.message}")
        }
        detectedClipboardUrl = null
    }

    LaunchedEffect(showPauseSheetOnStart) {
        if (showPauseSheetOnStart) {
            showPauseBottomSheet = true
            onPauseSheetDismissed()
        }
    }

    LaunchedEffect(showPaywallOnStart) {
        if (showPaywallOnStart) {
            proPaywallSource = "quick_picker_universal_share"
            showProPaywall = true
            onPaywallOnStartHandled()
        }
    }

    LaunchedEffect(showSearchOnStart) {
        if (showSearchOnStart) {
            showSearchBottomSheet = true
            onSearchOnStartHandled()
        }
    }

    LaunchedEffect(flipClipboardRequested, windowFocused, windowFocusEpoch) {
        if (flipClipboardRequested && windowFocused) {
            onFlipClipboardHandled()
            val clipText = try {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.let { item ->
                    item.text?.toString() ?: item.uri?.toString()
                }
            } catch (_: Exception) {
                null
            }
            val cleanClip = clipText?.let { UrlUtils.extractCleanUrl(it) }
            if (cleanClip != null && isSupportedMusicUrl(cleanClip)) {
                if (UrlUtils.isPlaylistUrl(cleanClip)) {
                    showPlaylistConvertSheet = cleanClip
                    viewModel.startPlaylistConversion(cleanClip, selectedTargetKey, proState.isPro)
                } else if (UrlUtils.isAudiobookUrl(cleanClip)) {
                    showPodcastNoticeSheet = cleanClip
                } else {
                    val redirectIntent = Intent(context, RedirectActivity::class.java).apply {
                        data = Uri.parse(cleanClip)
                        putExtra("from_clipboard_banner", true)
                    }
                    context.startActivity(redirectIntent)
                }
            } else {
                Toast.makeText(context, context.getString(R.string.clipboard_empty_toast), Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(initialPlaylistUrl) {
        if (!initialPlaylistUrl.isNullOrBlank()) {
            showPlaylistConvertSheet = initialPlaylistUrl
            viewModel.startPlaylistConversion(initialPlaylistUrl, selectedTargetKey, proState.isPro)
            onPlaylistSheetDismissed()
        }
    }

    LaunchedEffect(incomingSharedUrl) {
        if (!incomingSharedUrl.isNullOrBlank()) {
            if (UrlUtils.isPlaylistUrl(incomingSharedUrl)) {
                showPlaylistConvertSheet = incomingSharedUrl
                viewModel.startPlaylistConversion(incomingSharedUrl, selectedTargetKey, proState.isPro)
            } else {
                detectedClipboardUrl = incomingSharedUrl
                coroutineScope.launch(Dispatchers.IO) {
                    repository.prefetch(incomingSharedUrl, selectedTargetKey)
                }
            }
            onIncomingSharedUrlHandled()
        }
    }

    val currentTargetKey by androidx.compose.runtime.rememberUpdatedState(selectedTargetKey)
    val currentIsPro by androidx.compose.runtime.rememberUpdatedState(proState.isPro)

    // Update state when resuming from system settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshStatus()
                activeMilestone = settingsRepository.getActiveProNudgeMilestone()
                if (settingsRepository.shouldTriggerPostFlipPaywall(currentIsPro) && !showProPaywall) {
                    settingsRepository.hasShownPostFlipPaywall = true
                    paywallShownThisSession = true
                    proPaywallSource = "post_flip_2"
                    showProPaywall = true
                } else if (de.goork.songflip.data.ReviewHelper.canAutoRequestReviewInSession(showProPaywall, paywallShownThisSession)) {
                    val resumeTrigger = de.goork.songflip.data.ReviewHelper.resolveResumeTrigger(
                        settingsRepository.consumePendingReviewTrigger()
                    )
                    context.findActivity()?.let { act ->
                        de.goork.songflip.data.ReviewHelper.maybeRequestReview(
                            activity = act,
                            settingsRepository = settingsRepository,
                            trigger = resumeTrigger,
                            canRequestInSession = true
                        )
                    }
                }
                de.goork.songflip.data.ShortcutHelper.updateShortcuts(context)
                if (context.findActivity()?.hasWindowFocus() == true) {
                    checkClipboard(force = true)
                }
                coroutineScope.launch {
                    val resolvedCount = de.goork.songflip.data.AcousticRecognizer.processPendingOfflineScansIfNeeded(
                        context = context,
                        targetPlatformKey = currentTargetKey,
                        isPro = currentIsPro
                    )
                    if (resolvedCount > 0) {
                        Toast.makeText(
                            context,
                            context.resources.getQuantityString(R.plurals.listen_offline_resolved_toast, resolvedCount, resolvedCount),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(windowFocusEpoch) {
        if (windowFocusEpoch > 0L) {
            checkClipboard(force = true)
        }
    }

    LaunchedEffect(windowFocused) {
        if (windowFocused) {
            checkClipboard(force = true)
        }
    }

    val scrollState = rememberScrollState()

    val supportedLanguages = remember {
        listOf(
            LanguageItem("de", "Deutsch", "🇩🇪"),
            LanguageItem("en", "English", "🇬🇧"),
            LanguageItem("da", "Dansk", "🇩🇰"),
            LanguageItem("nb", "Norsk", "🇳🇴"),
            LanguageItem("sv", "Svenska", "🇸🇪"),
            LanguageItem("nl", "Nederlands", "🇳🇱"),
            LanguageItem("fr", "Français", "🇫🇷"),
            LanguageItem("es", "Español", "🇪🇸"),
            LanguageItem("it", "Italiano", "🇮🇹"),
            LanguageItem("pt", "Português", "🇵🇹"),
            LanguageItem("pl", "Polski", "🇵🇱"),
            LanguageItem("ru", "Русский", "🇷🇺"),
            LanguageItem("tr", "Türkçe", "🇹🇷"),
            LanguageItem("uk", "Українська", "🇺🇦"),
            LanguageItem("ja", "日本語", "🇯🇵"),
            LanguageItem("ko", "한국어", "🇰🇷"),
            LanguageItem("zh", "简体中文", "🇨🇳"),
            LanguageItem("zh-TW", "繁體中文", "🇹🇼"),
            LanguageItem("cs", "Čeština", "🇨🇿"),
            LanguageItem("hu", "Magyar", "🇭🇺"),
            LanguageItem("fi", "Suomi", "🇫🇮"),
            LanguageItem("el", "Ελληνικά", "🇬🇷"),
            LanguageItem("ro", "Română", "🇷🇴"),
            LanguageItem("th", "ไทย", "🇹🇭"),
            LanguageItem("in", "Bahasa Indonesia", "🇮🇩"),
            LanguageItem("vi", "Tiếng Việt", "🇻🇳"),
            LanguageItem("bn", "বাংলা", "🇧🇩"),
            LanguageItem("hi", "हिन्दी", "🇮🇳"),
            LanguageItem("mr", "मराठी", "🇮🇳"),
            LanguageItem("ar", "العربية", "🇸🇦")
        )
    }

    val targetServices = remember {
        listOf(
            ServiceInfo("youtubeMusic", R.string.target_youtube_music, BrandYouTubeMusic, R.drawable.ic_youtube_music),
            ServiceInfo("appleMusic", R.string.target_apple_music, BrandAppleMusic, R.drawable.ic_apple_music),
            ServiceInfo("spotify", R.string.target_spotify, BrandSpotify, R.drawable.ic_spotify),
            ServiceInfo("tidal", R.string.target_tidal, BrandTidal, R.drawable.ic_tidal),
            ServiceInfo("deezer", R.string.target_deezer, BrandDeezer, R.drawable.ic_deezer),
            ServiceInfo("amazonMusic", R.string.target_amazon_music, BrandAmazonMusic, R.drawable.ic_amazon_music),
            ServiceInfo("soundcloud", R.string.target_soundcloud, BrandSoundCloud, R.drawable.ic_soundcloud),
            ServiceInfo("qobuz", R.string.target_qobuz, BrandQobuz, R.drawable.ic_qobuz),
            ServiceInfo("audiomack", R.string.target_audiomack, BrandAudiomack, R.drawable.ic_audiomack),
            ServiceInfo("idagio", R.string.target_idagio, BrandIdagio, R.drawable.ic_idagio),
            ServiceInfo("anghami", R.string.target_anghami, BrandAnghami, R.drawable.ic_anghami)
        )
    }

    // Bottom Sheets
    if (showPauseBottomSheet) {
        PauseBottomSheet(
            onDismissRequest = { showPauseBottomSheet = false },
            onPauseOptionSelected = { durationMs, isUntilTomorrow ->
                if (isUntilTomorrow) {
                    val tomorrowTimestamp = PauseHelper.getTomorrowMorningTimestamp()
                    PauseHelper.setPauseUntil(context, tomorrowTimestamp)
                    viewModel.refreshStatus()
                    de.goork.songflip.core.analytics.AptabaseClient.shared.trackPauseStateChanged("paused_tomorrow")
                } else if (durationMs == 0L) {
                    viewModel.setPause(0L)
                    de.goork.songflip.core.analytics.AptabaseClient.shared.trackPauseStateChanged("paused_indefinitely")
                } else {
                    viewModel.setPause(durationMs)
                    val durationStr = if (durationMs == 15 * 60 * 1000L) "paused_15m" else "paused_1h"
                    de.goork.songflip.core.analytics.AptabaseClient.shared.trackPauseStateChanged(durationStr)
                }
                showPauseBottomSheet = false
            }
        )
    }

    if (showSettingsBottomSheet) {
        SettingsBottomSheet(
            onDismissRequest = { showSettingsBottomSheet = false },
            settingsRepository = settingsRepository,
            supportedLanguages = supportedLanguages,
            currentLanguageCode = selectedLanguage,
            onLanguageSelected = { newLang ->
                viewModel.setAppLanguage(newLang)
            },
            currentThemeMode = currentThemeMode,
            onThemeModeSelected = { newMode ->
                viewModel.setThemeMode(newMode)
                onThemeModeChanged(newMode)
            },
            isPro = proState.isPro,
            onOpenProPaywall = { source ->
                proPaywallSource = source
                showProPaywall = true
            },
            onOpenSetupGuide = {
                openedAppLinksFromSettings = true
                showSettingsBottomSheet = false
                showAppLinksSetupBottomSheet = true
            },
            onOpenPlaylist = { playlistUrl, targetKey ->
                showSettingsBottomSheet = false
                showPlaylistTargetKey = targetKey
                showPlaylistConvertSheet = playlistUrl
                viewModel.startPlaylistConversion(playlistUrl, targetKey, proState.isPro, force = false)
            },
            onImportPlaylistFile = {
                playlistFilePickerLauncher.launch("*/*")
            },
            onOpenFirstLaunchGuide = {
                showSettingsBottomSheet = false
                showFirstLaunchGuide = true
            }
        )
    }

    if (showAppLinksSetupBottomSheet) {
        AppLinksSetupBottomSheet(
            onDismissRequest = {
                showAppLinksSetupBottomSheet = false
                refreshStatus()
                if (openedAppLinksFromSettings) {
                    openedAppLinksFromSettings = false
                    showSettingsBottomSheet = true
                }
            },
            targetPlatformKey = selectedTargetKey,
            onOpenSystemSettings = {
                val intent = Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                try {
                    context.startActivity(intent)
                } catch (e: Exception) {
                    try {
                        val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(fallbackIntent)
                    } catch (fallbackEx: Exception) {
                        de.goork.songflip.core.util.SongFlipLogger.w("MainActivity", "Failed to open system app settings: ${fallbackEx.message}", fallbackEx)
                    }
                }
            }
        )
    }

    if (showProPaywall) {
        ProPaywallBottomSheet(
            onDismissRequest = {
                showProPaywall = false
                initialShowPromoInPaywall = false
            },
            initialShowPromo = initialShowPromoInPaywall,
            source = proPaywallSource
        )
    }

    if (showCouponRedeemDialog && !proState.isPro) {
        de.goork.songflip.ui.components.settings.CouponRedeemDialog(
            onDismissRequest = { showCouponRedeemDialog = false },
            onCouponRedeemed = {
                showCouponRedeemDialog = false
                if (activeMilestone > 0) {
                    settingsRepository.dismissProNudgeMilestone(activeMilestone)
                    activeMilestone = 0
                }
                refreshStatus()
            }
        )
    }

    if (showHistoryBottomSheet) {
        HistoryBottomSheet(
            onDismissRequest = {
                showHistoryBottomSheet = false
                refreshStatus()
            },
            isPro = proState.isPro,
            showProTeaser = !proState.isPro,
            onOpenProPaywall = { source ->
                showHistoryBottomSheet = false
                proPaywallSource = source
                showProPaywall = true
            },
            onOpenPlaylist = { playlistUrl, targetKey ->
                showHistoryBottomSheet = false
                showPlaylistTargetKey = targetKey
                showPlaylistConvertSheet = playlistUrl
                viewModel.startPlaylistConversion(playlistUrl, targetKey, proState.isPro, force = false)
            }
        )
    }

    if (showSearchBottomSheet) {
        SearchBottomSheet(
            targetPlatformKey = selectedTargetKey,
            canRequestReview = de.goork.songflip.data.ReviewHelper.canAutoRequestReviewInSession(showProPaywall, paywallShownThisSession),
            onDismissRequest = {
                showSearchBottomSheet = false
                refreshStatus()
            },
            onOpenProPaywall = {
                proPaywallSource = "search_universal_share"
                showProPaywall = true
            },
            onImportPlaylistFile = {
                playlistFilePickerLauncher.launch("*/*")
            },
            onOpenPlaylistConversion = { url ->
                showSearchBottomSheet = false
                viewModel.startPlaylistConversion(url, selectedTargetKey, proState.isPro)
                showPlaylistConvertSheet = url
            }
        )
    }

    if (showFirstLaunchGuide) {
        FirstLaunchGuideBottomSheet(
            onDismissRequest = {
                settingsRepository.hasSeenFirstLaunchGuide = true
                showFirstLaunchGuide = false
            }
        )
    }

    if (showListenBottomSheet) {
        ListenAndFlipBottomSheet(
            targetPlatformKey = selectedTargetKey,
            isPro = proState.isPro,
            canRequestReview = de.goork.songflip.data.ReviewHelper.canAutoRequestReviewInSession(showProPaywall, paywallShownThisSession),
            onDismissRequest = {
                showListenBottomSheet = false
                refreshStatus()
            },
            onOpenProPaywall = { source ->
                showListenBottomSheet = false
                proPaywallSource = source
                showProPaywall = true
            },
            onOpenSearch = {
                showListenBottomSheet = false
                showSearchBottomSheet = true
            }
        )
    }

    playerPickerPlatformKey?.let { pickerKey ->
        PlayerPickerBottomSheet(
            onDismissRequest = { playerPickerPlatformKey = null },
            platformKey = pickerKey
        )
    }

    showPlaylistConvertSheet?.let { playlistUrl ->
        val effectiveTargetKey = showPlaylistTargetKey ?: selectedTargetKey
        PlaylistConvertBottomSheet(
            playlistUrl = playlistUrl,
            targetPlatformKey = effectiveTargetKey,
            canRequestReview = de.goork.songflip.data.ReviewHelper.canAutoRequestReviewInSession(showProPaywall, paywallShownThisSession),
            onDismiss = {
                showPlaylistConvertSheet = null
                showPlaylistTargetKey = null
                importedPlaylistTracks = null
                importedPlaylistTitle = null
                refreshStatus()
            },
            onOpenPaywall = {
                proPaywallSource = "playlist_limit_gate"
                showProPaywall = true
            },
            onOpenFileImport = {
                playlistFilePickerLauncher.launch("*/*")
            },
            externalConversionState = activePlaylistConversion
                ?.takeIf { it.playlistUrl == playlistUrl && it.targetPlatformKey == effectiveTargetKey }
                ?.state,
            onRetryConversion = if (importedPlaylistTracks != null) {
                null
            } else {
                {
                    viewModel.startPlaylistConversion(playlistUrl, effectiveTargetKey, proState.isPro, force = true)
                }
            },
            importedTracks = importedPlaylistTracks,
            importedPlaylistTitle = importedPlaylistTitle
        )
    }

    showPodcastNoticeSheet?.let { podcastUrl ->
        val isAudiobook = UrlUtils.isAudiobookUrl(podcastUrl)
        val platformKey = UrlUtils.detectPlatform(podcastUrl)?.key ?: "spotify"
        PodcastNoticeBottomSheet(
            url = podcastUrl,
            platformKey = platformKey,
            isAudiobook = isAudiobook,
            onDismiss = { showPodcastNoticeSheet = null }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.systemBars
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Header Banner
            HeaderBanner(
                onOpenSettings = {
                    showSettingsBottomSheet = true
                },
                onOpenHistory = {
                    showHistoryBottomSheet = true
                },
                onOpenSearch = {
                    showSearchBottomSheet = true
                },
                onOpenListen = {
                    showListenBottomSheet = true
                },
                onOpenProPaywall = {
                    proPaywallSource = "header_pro_badge"
                    showProPaywall = true
                },
                isPro = proState.isPro
            )

            val isSetupRequired = !isCurrentlyPaused && (domainStatus?.let { it.enabledHosts == 0 } ?: (linksActive == false))
            val statusDisplay = resolveHomeStatusDisplay(
                isCurrentlyPaused = isCurrentlyPaused,
                enabledHosts = domainStatus?.enabledHosts,
                linksActive = linksActive,
                blockedCount = diagnosisSummary?.blockedCount ?: 0
            )

            // 2. Live Status & Quick Pause Card
            if (statusDisplay.showLiveStatusBanner) {
                LiveStatusBanner(
                    isCurrentlyPaused = isCurrentlyPaused,
                    pausedUntilTimestamp = pausedUntilTimestamp,
                    isSetupRequired = isSetupRequired,
                    domainStatus = if (statusDisplay.showDomainCountInLiveBanner) domainStatus else null,
                    onResumeClick = {
                        viewModel.cancelPause()
                        de.goork.songflip.core.analytics.AptabaseClient.shared.trackPauseStateChanged("unpaused")
                    },
                    onPauseClick = {
                        showPauseBottomSheet = true
                    },
                    onSetupClick = {
                        de.goork.songflip.core.analytics.AptabaseClient.shared.trackDomainSetupClicked()
                        showAppLinksSetupBottomSheet = true
                    },
                    onManageDomainsClick = {
                        showAppLinksSetupBottomSheet = true
                    }
                )
            }

            // 2.4 Persistent Active Playlist Banner (Issue #62 / 1.7.6)
            AnimatedVisibility(
                visible = activePlaylistConversion != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                activePlaylistConversion?.let { activeConversion ->
                    PlaylistActiveBanner(
                        activeConversion = activeConversion,
                        isPro = proState.isPro,
                        onOpenTarget = { targetUrl ->
                            PackageUtils.launchTargetOrFallback(context, targetUrl, activeConversion.targetPlatformKey)
                        },
                        onOpenOriginal = { originalUrl ->
                            PackageUtils.openWebFallback(context, originalUrl)
                        },
                        onOpenDetails = {
                            showPlaylistConvertSheet = activeConversion.playlistUrl
                        },
                        onRetry = {
                            viewModel.startPlaylistConversion(
                                activeConversion.playlistUrl,
                                selectedTargetKey,
                                proState.isPro,
                                force = true
                            )
                        },
                        onDismiss = {
                            viewModel.dismissActivePlaylistConversion()
                        }
                    )
                }
            }

            // 2.5 Clipboard Smart-Banner (when music link is copied in clipboard)
            AnimatedVisibility(
                visible = detectedClipboardUrl != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                detectedClipboardUrl?.let { clipUrl ->
                    val isPlaylist = UrlUtils.isPlaylistUrl(clipUrl)
                    val isPodcastOrAudiobook = UrlUtils.isPodcastOrAudiobookUrl(clipUrl)
                    val isAudiobook = UrlUtils.isAudiobookUrl(clipUrl)
                    val targetService = targetServices.find { it.key == selectedTargetKey }
                    val targetServiceName: String = targetService?.let { stringResource(it.nameResId) } ?: "Player"
                    ClipboardSmartBanner(
                        musicUrl = clipUrl,
                        targetPlatformName = targetServiceName,
                        isPro = proState.isPro,
                        isPlaylist = isPlaylist,
                        isPodcastOrAudiobook = isPodcastOrAudiobook,
                        isAudiobook = isAudiobook,
                        onOpenPlaylist = { url ->
                            viewModel.startPlaylistConversion(url, selectedTargetKey, proState.isPro)
                            showPlaylistConvertSheet = url
                        },
                        onOpenPodcast = { url ->
                            if (isAudiobook) {
                                showPodcastNoticeSheet = url
                            } else {
                                dismissedClipboardUrl = url
                                detectedClipboardUrl = null
                                val redirectIntent = Intent(context, RedirectActivity::class.java).apply {
                                    data = Uri.parse(url)
                                    putExtra("from_clipboard_banner", true)
                                }
                                context.startActivity(redirectIntent)
                            }
                        },
                        onOpenInTarget = { urlToOpen ->
                            if (isPlaylist) {
                                viewModel.startPlaylistConversion(urlToOpen, selectedTargetKey, proState.isPro)
                                showPlaylistConvertSheet = urlToOpen
                            } else if (isAudiobook) {
                                showPodcastNoticeSheet = urlToOpen
                            } else {
                                dismissedClipboardUrl = urlToOpen
                                detectedClipboardUrl = null
                                val redirectIntent = Intent(context, RedirectActivity::class.java).apply {
                                    data = Uri.parse(urlToOpen)
                                    putExtra("from_clipboard_banner", true)
                                }
                                context.startActivity(redirectIntent)
                            }
                        },
                        onShareUniversalLink = { urlToShare ->
                            if (proState.isPro) {
                                coroutineScope.launch {
                                    val canonical = if (UrlUtils.isShortLinkDomain(urlToShare)) {
                                        repository.resolveCanonicalUrl(urlToShare)
                                    } else {
                                        urlToShare
                                    }
                                    val isPlaylist = UrlUtils.isPlaylistUrl(canonical)
                                    val universalUrl = if (isPlaylist) {
                                        ProManager.getPlaylistWebShareUrl(canonical, selectedTargetKey)
                                    } else {
                                        ProManager.getUniversalWebShareUrl(canonical)
                                    }
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    val clip = android.content.ClipData.newPlainText("SongFlip Universal Link", universalUrl)
                                    clipboard?.setPrimaryClip(clip)
                                    Toast.makeText(context, context.getString(R.string.share_universal_link_copied), Toast.LENGTH_SHORT).show()
                                    if (isPlaylist) {
                                        ProManager.warmupPlaylistShare(canonical, selectedTargetKey)
                                    } else {
                                        ProManager.warmupUniversalShare(canonical)
                                    }
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, universalUrl)
                                    }
                                    try {
                                        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share_universal_link)))
                                    } catch (e: Exception) {
                                        de.goork.songflip.core.util.SongFlipLogger.w("MainActivity", "Failed to start share chooser: ${e.message}", e)
                                    }
                                }
                            } else {
                                proPaywallSource = "clipboard_banner_universal_share"
                                showProPaywall = true
                            }
                        },
                        onDismiss = {
                            dismissedClipboardUrl = clipUrl
                            detectedClipboardUrl = null
                        }
                    )
                }
            }

            // 2.6 PRO-Upgrade Milestone Nudge
            AnimatedVisibility(
                visible = !proState.isPro && activeMilestone > 0,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                ProNudgeBanner(
                    milestone = activeMilestone,
                    onRedeemPromo = {
                        showCouponRedeemDialog = true
                    },
                    onLearnMore = {
                        proPaywallSource = "milestone_${activeMilestone}_learn_more"
                        initialShowPromoInPaywall = false
                        showProPaywall = true
                    },
                    onDismiss = {
                        settingsRepository.dismissProNudgeMilestone(activeMilestone)
                        activeMilestone = 0
                    }
                )
            }

            // 2.7 Remote Campaign Promo Banner (e.g. World Music Day Flash Sale)
            val isPromoBannerVisible = !proState.isPro && !isPromoDismissed && promoBannerConfig.isValid(System.currentTimeMillis())
            AnimatedVisibility(
                visible = isPromoBannerVisible,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                PromoBannerCard(
                    config = promoBannerConfig,
                    onClick = {
                        proPaywallSource = "promo_banner_${promoBannerConfig.campaignId}"
                        initialShowPromoInPaywall = false
                        showProPaywall = true
                    },
                    onDismiss = {
                        PromoBannerManager.dismiss()
                    }
                )
            }

            // 3. Domain Verification Setup Card (hidden when fully active with 0 conflicts)
            if (statusDisplay.showSetupCard) {
                SetupCard(
                    domainStatus = domainStatus,
                    linksActive = linksActive,
                    diagnosisSummary = diagnosisSummary,
                    onOpenSetupGuide = {
                        de.goork.songflip.core.analytics.AptabaseClient.shared.trackDomainSetupClicked()
                        showAppLinksSetupBottomSheet = true
                    }
                )
            }

            // 4. Preferred Target Music Player Card
            TargetSelectorCard(
                targetServices = targetServices,
                selectedTargetKey = selectedTargetKey,
                onOpenPlayerPicker = { key -> playerPickerPlatformKey = key },
                onTargetSelected = { key ->
                    if (key != selectedTargetKey) {
                        viewModel.setTargetPlatform(key)
                        de.goork.songflip.core.analytics.AptabaseClient.shared.trackTargetPlatformChanged(key)
                    }
                }
            )

            // 4.5 Recent Flips with Cover Artwork
            RecentFlipsSection(
                items = recentHistory,
                targetServices = targetServices,
                onItemClick = { item ->
                    if (item.platform.contains("_playlist")) {
                        val cleanPlatform = item.targetPlatformKey.ifBlank { item.platform }.substringBefore("_")
                        showPlaylistTargetKey = cleanPlatform
                        showPlaylistConvertSheet = item.canonicalUrl
                        viewModel.startPlaylistConversion(item.canonicalUrl, cleanPlatform, proState.isPro, force = false)
                    } else {
                        PackageUtils.launchTargetOrFallback(context, item.targetUrl, item.targetPlatformKey)
                    }
                },
                onShowAllClick = {
                    showHistoryBottomSheet = true
                }
            )

            // 5. App Footer Section
            FooterSection()
        }
        }
    }
}
