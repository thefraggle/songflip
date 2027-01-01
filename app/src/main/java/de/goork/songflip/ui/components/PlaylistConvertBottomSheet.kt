package de.goork.songflip.ui.components

import de.goork.songflip.ui.components.playlist.*
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import de.goork.songflip.core.engine.PlaylistImportParser
import de.goork.songflip.core.engine.ParsedImportTrack
import de.goork.songflip.core.engine.PlaylistExporter
import de.goork.songflip.core.util.SongFlipLogger
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.goork.songflip.BuildConfig
import de.goork.songflip.R
import de.goork.songflip.core.engine.PlaylistConverterEngine
import de.goork.songflip.core.engine.oauth.LibraryWriteError
import de.goork.songflip.core.engine.oauth.PlaylistLibraryWriter
import de.goork.songflip.core.model.MusicPlatform
import de.goork.songflip.core.model.PlaylistConversionResult
import de.goork.songflip.core.model.PlaylistConversionState
import de.goork.songflip.core.model.isPermanentFailure
import de.goork.songflip.data.LibrarySaveUiOutcome
import de.goork.songflip.data.OAuthFlowCoordinator
import de.goork.songflip.data.PackageUtils
import de.goork.songflip.core.model.PlaylistTrackItem
import de.goork.songflip.data.ProManager
import java.util.Locale
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun shouldAutoStartSheetConversion(
    hasImportedTracks: Boolean,
    isSamePlatform: Boolean,
    isExternallyManaged: Boolean,
    hasExternalState: Boolean,
    isPro: Boolean,
    isCurrentlyLimited: Boolean
): Boolean {
    if (hasImportedTracks || isSamePlatform) return false
    if (isExternallyManaged) return false
    return !hasExternalState || (isPro && isCurrentlyLimited)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistConvertBottomSheet(
    playlistUrl: String,
    targetPlatformKey: String,
    onDismiss: () -> Unit,
    onOpenPaywall: () -> Unit,
    externalConversionState: PlaylistConversionState? = null,
    onRetryConversion: (() -> Unit)? = null,
    importedTracks: List<ParsedImportTrack>? = null,
    importedPlaylistTitle: String? = null,
    onOpenFileImport: (() -> Unit)? = null,
    canRequestReview: Boolean = true
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val proState by ProManager.proState.collectAsState()
    val isPro = proState.isPro

    val isFileImport = remember(playlistUrl, importedTracks) {
        importedTracks != null || playlistUrl.contains("file-import") || playlistUrl.startsWith("file://")
    }

    val sourcePlatform = remember(playlistUrl) {
        de.goork.songflip.core.util.UrlUtils.detectPlatform(playlistUrl) ?: MusicPlatform.YOUTUBE_MUSIC
    }
    val targetPlatform = remember(targetPlatformKey) {
        MusicPlatform.fromKey(targetPlatformKey)
    }

    val isSamePlatform = remember(sourcePlatform, targetPlatformKey, isFileImport) {
        !isFileImport && sourcePlatform.key == targetPlatformKey
    }

    var internalConversionState by remember(playlistUrl, targetPlatformKey) {
        mutableStateOf<PlaylistConversionState>(
            if (isSamePlatform) PlaylistConversionState.SamePlatform
            else externalConversionState ?: PlaylistConversionState.Loading()
        )
    }
    val conversionState = externalConversionState ?: internalConversionState
    var conversionProgressStep by remember { mutableIntStateOf(0) }
    var retryCooldownSeconds by remember { mutableIntStateOf(0) }
    var reviewRequestedForConversion by remember(playlistUrl, targetPlatformKey) { mutableStateOf(false) }

    LaunchedEffect(retryCooldownSeconds) {
        if (retryCooldownSeconds > 0) {
            kotlinx.coroutines.delay(1000L)
            retryCooldownSeconds -= 1
        }
    }

    fun handleImportedTracks(tracks: List<ParsedImportTrack>, playlistName: String) {
        if (tracks.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.playlist_import_empty_error), Toast.LENGTH_SHORT).show()
            return
        }
        internalConversionState = PlaylistConversionState.Loading()
        conversionProgressStep = 0
        val maxTracksToConvert = if (isPro) {
            de.goork.songflip.core.engine.ProLimits.MAX_PRO_PLAYLIST_TRACKS
        } else {
            de.goork.songflip.core.engine.ProLimits.MAX_FREE_PLAYLIST_TRACKS
        }
        de.goork.songflip.core.analytics.AptabaseClient.shared.trackPlaylistConversionStarted(
            sourcePlatform = "file",
            targetPlatform = targetPlatformKey,
            trackCount = maxTracksToConvert
        )
        coroutineScope.launch {
            val result = withContext(Dispatchers.IO) {
                PlaylistConverterEngine.shared.convertImportedTracks(
                    tracks = tracks,
                    targetPlatformKey = targetPlatformKey,
                    isPro = isPro,
                    playlistTitle = playlistName,
                    authToken = ProManager.getAuthToken()
                )
            }
            if (result.isSuccess) {
                val data = result.getOrThrow()
                internalConversionState = PlaylistConversionState.Success(data)
                val targetUrl = data.zeroOAuthUrl ?: data.webShareUrl ?: playlistUrl
                val displayTotal = maxOf(data.totalTracks, data.originalTotalTracks)
                de.goork.songflip.core.engine.SongLinkEngine.shared.cache.put(
                    canonicalUrl = "https://songflip.link/file-import/${data.playlistId}",
                    targetPlatformKey = targetPlatformKey,
                    result = de.goork.songflip.core.model.ResolutionResult.Success(
                        targetUrl = targetUrl,
                        platform = "${targetPlatformKey}_playlist",
                        title = data.title.ifBlank { "Playlist" },
                        artist = context.getString(R.string.history_playlist_tracks_summary, data.matchedCount, displayTotal),
                        isAlbum = false,
                        thumbnailUrl = data.thumbnailUrl
                    ),
                    isHistory = true
                )
                if (data.matchedCount > 0) {
                    de.goork.songflip.data.SettingsRepository(context).incrementSuccessfulFlips()
                }
                de.goork.songflip.core.analytics.AptabaseClient.shared.trackPlaylistConversionCompleted(
                    sourcePlatform = "file",
                    targetPlatform = targetPlatformKey,
                    totalTracks = data.totalTracks,
                    resolvedTracks = data.matchedCount,
                    failedTracks = (data.totalTracks - data.matchedCount).coerceAtLeast(0),
                    isBatch = data.totalTracks > 50
                )
                de.goork.songflip.core.analytics.AptabaseClient.shared.trackLinkFlipped(
                    target = targetPlatformKey,
                    isAlbum = false,
                    isSearch = false,
                    source = "file"
                )
            } else {
                val exception = result.exceptionOrNull()
                val playlistEx = exception as? de.goork.songflip.core.model.PlaylistConversionException
                val errorCode = playlistEx?.errorCode ?: de.goork.songflip.core.model.PlaylistErrorCode.UNKNOWN_ERROR
                val reason = playlistEx?.reason ?: errorCode.name.lowercase()
                val errorMsg = playlistEx?.message ?: exception?.message ?: "Unknown error"
                internalConversionState = PlaylistConversionState.Error(
                    message = errorMsg,
                    errorCode = errorCode,
                    reason = reason
                )
                de.goork.songflip.core.analytics.AptabaseClient.shared.trackPlaylistConversionFailed(
                    sourcePlatform = "file",
                    targetPlatform = targetPlatformKey,
                    reason = reason,
                    errorCode = errorCode.name.lowercase()
                )
            }
        }
    }

    fun runConversion(forceRefresh: Boolean = false) {
        if (importedTracks != null) {
            handleImportedTracks(
                importedTracks,
                importedPlaylistTitle ?: context.getString(R.string.playlist_import_default_title)
            )
            return
        }
        if (onRetryConversion != null) {
            onRetryConversion()
            return
        }
        val sourceTelemetryKey = de.goork.songflip.ui.viewmodel.resolvePlaylistSourceTelemetryKey(playlistUrl)
        internalConversionState = PlaylistConversionState.Loading()
        conversionProgressStep = 0
        val maxTracksToConvert = if (isPro) {
            de.goork.songflip.core.engine.ProLimits.MAX_PRO_PLAYLIST_TRACKS
        } else {
            de.goork.songflip.core.engine.ProLimits.MAX_FREE_PLAYLIST_TRACKS
        }
        de.goork.songflip.core.analytics.AptabaseClient.shared.trackPlaylistConversionStarted(
            sourcePlatform = sourceTelemetryKey,
            targetPlatform = targetPlatformKey,
            trackCount = maxTracksToConvert
        )
        coroutineScope.launch {
            val result = withContext(Dispatchers.IO) {
                PlaylistConverterEngine.shared.convertPlaylist(
                    url = playlistUrl,
                    targetPlatformKey = targetPlatformKey,
                    isPro = isPro,
                    maxTracks = maxTracksToConvert,
                    authToken = ProManager.getAuthToken(),
                    forceRefresh = forceRefresh
                )
            }
            if (result.isSuccess) {
                val data = result.getOrThrow()
                internalConversionState = PlaylistConversionState.Success(data)

                // Save playlist entry into local history
                val targetUrl = data.zeroOAuthUrl ?: data.webShareUrl ?: playlistUrl
                val displayTotal = maxOf(data.totalTracks, data.originalTotalTracks)
                de.goork.songflip.core.engine.SongLinkEngine.shared.cache.put(
                    canonicalUrl = playlistUrl,
                    targetPlatformKey = targetPlatformKey,
                    result = de.goork.songflip.core.model.ResolutionResult.Success(
                        targetUrl = targetUrl,
                        platform = "${targetPlatformKey}_playlist",
                        title = data.title.ifBlank { "Playlist" },
                        artist = context.getString(R.string.history_playlist_tracks_summary, data.matchedCount, displayTotal),
                        isAlbum = false,
                        thumbnailUrl = data.thumbnailUrl
                    ),
                    isHistory = true
                )

                de.goork.songflip.core.analytics.AptabaseClient.shared.trackPlaylistConversionCompleted(
                    sourcePlatform = sourceTelemetryKey,
                    targetPlatform = targetPlatformKey,
                    totalTracks = data.totalTracks,
                    resolvedTracks = data.matchedCount,
                    failedTracks = (data.totalTracks - data.matchedCount).coerceAtLeast(0),
                    isBatch = data.totalTracks > 50
                )

                if (data.matchedCount > 0) {
                    de.goork.songflip.data.SettingsRepository(context).incrementSuccessfulFlips()
                }
                de.goork.songflip.core.analytics.AptabaseClient.shared.trackLinkFlipped(
                    target = targetPlatformKey,
                    isAlbum = false,
                    isSearch = false,
                    source = sourceTelemetryKey
                )
            } else {
                val exception = result.exceptionOrNull()
                val playlistEx = exception as? de.goork.songflip.core.model.PlaylistConversionException
                val errorCode = playlistEx?.errorCode ?: de.goork.songflip.core.model.PlaylistErrorCode.UNKNOWN_ERROR
                val reason = playlistEx?.reason ?: errorCode.name.lowercase()
                val errorMsg = playlistEx?.message ?: exception?.message ?: "Unknown error"

                internalConversionState = PlaylistConversionState.Error(
                    message = errorMsg,
                    errorCode = errorCode,
                    reason = reason
                )
                de.goork.songflip.core.analytics.AptabaseClient.shared.trackPlaylistConversionFailed(
                    sourcePlatform = sourceTelemetryKey,
                    targetPlatform = targetPlatformKey,
                    reason = reason,
                    errorCode = errorCode.name.lowercase()
                )
            }
        }
    }

    LaunchedEffect(conversionState) {
        val successState = conversionState as? PlaylistConversionState.Success
        if (successState != null && successState.result.matchedCount > 0 && !reviewRequestedForConversion) {
            reviewRequestedForConversion = true
            if (canRequestReview) {
                context.findActivity()?.let { act ->
                    de.goork.songflip.data.ReviewHelper.maybeRequestReview(
                        activity = act,
                        settingsRepository = de.goork.songflip.data.SettingsRepository(context),
                        trigger = "playlist_success",
                        canRequestInSession = canRequestReview
                    )
                }
            }
        }
        if (conversionState is PlaylistConversionState.Loading || conversionState is PlaylistConversionState.Converting) {
            conversionProgressStep = 0
            while (true) {
                kotlinx.coroutines.delay(600)
                conversionProgressStep += 1
            }
        }
    }

    LaunchedEffect(playlistUrl, targetPlatformKey, isPro, externalConversionState, importedTracks) {
        if (importedTracks != null) {
            handleImportedTracks(importedTracks, importedPlaylistTitle ?: context.getString(R.string.playlist_import_default_title))
        } else if (isSamePlatform) {
            internalConversionState = PlaylistConversionState.SamePlatform
        } else {
            val isCurrentlyLimited = (conversionState is PlaylistConversionState.Success && (conversionState as PlaylistConversionState.Success).result.isLimited)
            if (shouldAutoStartSheetConversion(
                    hasImportedTracks = false,
                    isSamePlatform = false,
                    isExternallyManaged = onRetryConversion != null,
                    hasExternalState = externalConversionState != null,
                    isPro = isPro,
                    isCurrentlyLimited = isCurrentlyLimited
                )
            ) {
                runConversion(forceRefresh = isPro && isCurrentlyLimited)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .closeOnEsc(onDismiss)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header Row with Close Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = if (isFileImport) stringResource(R.string.playlist_import_source_chip) else sourcePlatform.displayName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = "➔",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = targetPlatform.displayName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.playlist_dialog_action_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            when (val state = conversionState) {
                is PlaylistConversionState.Loading, is PlaylistConversionState.Converting -> {
                    val progressRatio = when {
                        conversionProgressStep <= 1 -> 0.20f
                        conversionProgressStep <= 3 -> 0.45f
                        conversionProgressStep <= 6 -> 0.70f
                        conversionProgressStep <= 9 -> 0.88f
                        else -> 0.95f
                    }
                    val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = progressRatio,
                        animationSpec = androidx.compose.animation.core.tween(durationMillis = 400),
                        label = "progress"
                    )
                    val statusText = when {
                        conversionProgressStep <= 1 -> stringResource(R.string.playlist_converting)
                        conversionProgressStep <= 5 -> stringResource(R.string.playlist_searching_tracks, targetPlatform.displayName)
                        else -> stringResource(R.string.playlist_creating_queue)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp),
                                strokeWidth = 3.5.dp
                            )

                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )

                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Text(
                                    text = "${(animatedProgress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is PlaylistConversionState.Error -> {
                    val isPermanentFailure = state.errorCode.isPermanentFailure

                    val (errorIcon, titleRes, descRes) = when (state.errorCode) {
                        de.goork.songflip.core.model.PlaylistErrorCode.PRIVATE_OR_RESTRICTED -> Triple(
                            Icons.Outlined.Lock,
                            R.string.playlist_error_private_title,
                            R.string.playlist_error_private_desc
                        )
                        de.goork.songflip.core.model.PlaylistErrorCode.UNSUPPORTED_PLATFORM -> Triple(
                            Icons.Outlined.Info,
                            R.string.playlist_error_unsupported_title,
                            R.string.playlist_error_unsupported_desc
                        )
                        de.goork.songflip.core.model.PlaylistErrorCode.EMPTY_PLAYLIST -> Triple(
                            Icons.AutoMirrored.Outlined.QueueMusic,
                            R.string.playlist_error_empty_title,
                            R.string.playlist_error_empty_desc
                        )
                        de.goork.songflip.core.model.PlaylistErrorCode.NOT_FOUND -> Triple(
                            Icons.Outlined.SearchOff,
                            R.string.playlist_error_title,
                            R.string.playlist_error_desc
                        )
                        de.goork.songflip.core.model.PlaylistErrorCode.UPSTREAM_TIMEOUT,
                        de.goork.songflip.core.model.PlaylistErrorCode.RATE_LIMITED -> Triple(
                            Icons.Outlined.Timer,
                            R.string.playlist_error_timeout_title,
                            R.string.playlist_error_timeout_desc
                        )
                        else -> Triple(
                            Icons.Outlined.ErrorOutline,
                            R.string.playlist_error_title,
                            R.string.playlist_error_desc
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = errorIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (state.errorCode == de.goork.songflip.core.model.PlaylistErrorCode.PRIVATE_OR_RESTRICTED) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.playlist_error_private_title),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.playlist_error_private_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(titleRes),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = stringResource(descRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        if (state.errorCode == de.goork.songflip.core.model.PlaylistErrorCode.UNSUPPORTED_PLATFORM) {
                            Spacer(modifier = Modifier.height(12.dp))

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp).padding(top = 2.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.playlist_error_unsupported_import_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    if (isPermanentFailure) {
                        // For permanent errors (not found / private / unsupported / empty), primary action is opening original link.
                        // Strictly NO retry button rendered (Issue #187) to prevent repetitive failed API calls and user frustration.
                        Button(
                            onClick = {
                                PackageUtils.openWebFallback(context, playlistUrl)
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.playlist_btn_open_original))
                        }
                        if ((state.errorCode == de.goork.songflip.core.model.PlaylistErrorCode.UNSUPPORTED_PLATFORM ||
                                state.errorCode == de.goork.songflip.core.model.PlaylistErrorCode.PRIVATE_OR_RESTRICTED ||
                                state.errorCode == de.goork.songflip.core.model.PlaylistErrorCode.EMPTY_PLAYLIST) &&
                            onOpenFileImport != null
                        ) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onOpenFileImport()
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(stringResource(R.string.playlist_btn_import_file))
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.playlist_dialog_action_close))
                        }
                    } else {
                        // For transient errors (timeout / generic), primary action is retry with debounce/cooldown
                        Button(
                            onClick = {
                                if (retryCooldownSeconds <= 0) {
                                    retryCooldownSeconds = 4
                                    if (onRetryConversion != null) {
                                        onRetryConversion()
                                    } else {
                                        runConversion(forceRefresh = true)
                                    }
                                }
                            },
                            enabled = retryCooldownSeconds <= 0,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                if (retryCooldownSeconds > 0) "${stringResource(R.string.playlist_btn_retry)} (${retryCooldownSeconds}s)"
                                else stringResource(R.string.playlist_btn_retry)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = {
                                PackageUtils.openWebFallback(context, playlistUrl)
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.playlist_btn_open_original))
                        }
                    }
                }

                is PlaylistConversionState.Success -> {
                    var editedBaseResult by remember(state.result) { mutableStateOf(state.result) }
                    var hideGhostTracks by rememberSaveable(playlistUrl, targetPlatformKey) { mutableStateOf(false) }
                    var disambiguatingTrack by remember {
                        mutableStateOf<Pair<Int, de.goork.songflip.core.model.PlaylistTrackItem>?>(null)
                    }
                    val suspectedGhostCount = remember(editedBaseResult.tracks) {
                        editedBaseResult.suspectedGhostTrackCount
                    }
                    val res = remember(editedBaseResult, hideGhostTracks, targetPlatform.key) {
                        editedBaseResult.applyGhostFilter(hideGhostTracks, targetPlatform.key)
                    }
                    val title = res.title.ifBlank { stringResource(R.string.playlist_converter_title) }
                    val displayTotal = maxOf(res.totalTracks, res.originalTotalTracks)

                    if (!res.thumbnailUrl.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(res.thumbnailUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = stringResource(R.string.playlist_matched_count, res.matchedCount, displayTotal),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val chunks = remember(res.tracks, res.title, targetPlatform) {
                        if (res.parts.isNotEmpty()) res.parts else PlaylistExporter.calculateChunks(
                            tracks = res.tracks,
                            chunkSize = 50,
                            targetPlatform = targetPlatform.key,
                            playlistTitle = res.title
                        )
                    }
                    var selectedPartIndex by remember { mutableIntStateOf(0) }
                    val currentChunk = chunks.getOrNull(selectedPartIndex)
                    val displayedTracks = if (chunks.size > 1 && currentChunk != null) {
                        val fromIdx = (currentChunk.rangeStart - 1).coerceIn(0, res.tracks.size)
                        val toIdx = currentChunk.rangeEnd.coerceIn(fromIdx, res.tracks.size)
                        res.tracks.subList(fromIdx, toIdx)
                    } else {
                        res.tracks
                    }
                    val trackOffset = if (chunks.size > 1 && currentChunk != null) (currentChunk.rangeStart - 1).coerceAtLeast(0) else 0

                    if (chunks.size > 1) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                        ) {
                            itemsIndexed(chunks) { idx, chunk ->
                                FilterChip(
                                    selected = selectedPartIndex == idx,
                                    onClick = { selectedPartIndex = idx },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.playlist_part_chip, chunk.partIndex, chunk.rangeStart, chunk.rangeEnd),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }
                    }

                    // Primary CTA: Open & Save in Target Player or Web Share Link
                    val firstMatchedTrackUrl = remember(displayedTracks, res.tracks) {
                        (displayedTracks.firstOrNull { it.matched && !it.targetUrl.isNullOrBlank() }
                            ?: res.tracks.firstOrNull { it.matched && !it.targetUrl.isNullOrBlank() })?.targetUrl
                    }
                    val zeroOAuthUrl = (if (chunks.size > 1 && !currentChunk?.zeroOAuthUrl.isNullOrBlank()) {
                        currentChunk?.zeroOAuthUrl
                    } else {
                        res.zeroOAuthUrl?.takeIf { it.isNotBlank() }
                    }) ?: firstMatchedTrackUrl
                    val webShareUrl = run {
                        val base = res.webShareUrl ?: "https://songflip.link/p/${res.playlistId}"
                        if (chunks.size > 1 && currentChunk != null && currentChunk.partIndex > 1) {
                            if (base.contains("?")) "$base&part=${currentChunk.partIndex}" else "$base?part=${currentChunk.partIndex}"
                        } else {
                            base
                        }
                    }

                    fun openTrackOrQueueUrl(urlToOpen: String, dismissSheet: Boolean) {
                        val targetPkg = PackageUtils.getInstalledPackage(context, targetPlatform.key)
                        var launched = false
                        if (targetPkg != null) {
                            try {
                                val appIntent = if (
                                    targetPlatform.key == "appleMusic" &&
                                    urlToOpen.contains("/library/playlist/p.", ignoreCase = true)
                                ) {
                                    context.packageManager.getLaunchIntentForPackage(targetPkg)?.apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                    }
                                } else {
                                    Intent(Intent.ACTION_VIEW, Uri.parse(urlToOpen)).apply {
                                        setPackage(targetPkg)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                    }
                                }
                                if (appIntent != null) {
                                    context.startActivity(appIntent)
                                    launched = true
                                }
                            } catch (e: Exception) {
                                Log.w("PlaylistConvert", "Failed to launch target app intent: ${e.message}")
                            }
                        }

                        if (!launched) {
                            try {
                                val fallbackUrl = PackageUtils.toWebFallbackUrl(urlToOpen, targetPlatform.key)
                                PackageUtils.openWebFallback(context, fallbackUrl)
                                launched = true
                            } catch (e: Exception) {
                                Log.w("PlaylistConvert", "Failed to launch generic intent: ${e.message}")
                            }
                        }

                        if (!launched) {
                            try {
                                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webShareUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(webIntent)
                                launched = true
                            } catch (e: Exception) {
                                Log.w("PlaylistConvert", "Failed to launch web share intent: ${e.message}")
                            }
                        }
                        if (dismissSheet) {
                            onDismiss()
                        }
                    }

                    // Track list card
                    PlaylistTrackListCard(
                        displayedTracks = displayedTracks,
                        trackOffset = trackOffset,
                        onTrackClick = { track ->
                            track.targetUrl
                                ?.takeIf { de.goork.songflip.core.util.UrlUtils.isSafeTargetUrl(it) }
                                ?.let { openTrackOrQueueUrl(it, dismissSheet = false) }
                        },
                        onRefineTrack = { visibleGlobalIdx, clickedTrack ->
                            val baseIdx = if (!hideGhostTracks) {
                                visibleGlobalIdx
                            } else {
                                editedBaseResult.tracks.indices
                                    .filter { !editedBaseResult.tracks[it].isSuspectedGhost() }
                                    .getOrNull(visibleGlobalIdx) ?: visibleGlobalIdx
                            }
                            disambiguatingTrack = baseIdx to clickedTrack
                        }
                    )

                    // Notice Banners (Opt-in Ghost Filter, Large playlist, Spotify limit, Pro gate)
                    PlaylistNoticeBanners(
                        res = res,
                        sourcePlatform = sourcePlatform,
                        isPro = isPro,
                        onOpenPaywall = onOpenPaywall,
                        suspectedGhostCount = suspectedGhostCount,
                        hideGhostTracks = hideGhostTracks,
                        onToggleHideGhostTracks = { hide ->
                            hideGhostTracks = hide
                            selectedPartIndex = 0
                        }
                    )

                    disambiguatingTrack?.let { (baseIdx, trackItem) ->
                        DisambiguationBottomSheet(
                            cacheKey = null,
                            title = trackItem.title,
                            artist = trackItem.artist,
                            targetPlatformKey = targetPlatform.key,
                            currentMatchedUrl = trackItem.targetUrl.orEmpty(),
                            launchTargetOnSelect = false,
                            onDismissRequest = { disambiguatingTrack = null },
                            onCandidateSelected = { candidate ->
                                editedBaseResult = editedBaseResult.replaceTrackMatch(
                                    index = baseIdx,
                                    newTargetUrl = candidate.targetUrl,
                                    newTitle = candidate.title,
                                    newArtist = candidate.artist,
                                    newThumbnailUrl = candidate.coverUrl,
                                    targetPlatformOverride = targetPlatform.key
                                )
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val matchedLibraryIds = remember(res.tracks, targetPlatform.key) {
                        PlaylistLibraryWriter.shared.extractMatchedTrackIds(targetPlatform.key, res.tracks)
                    }
                    val supportsDirectLibrarySave = remember(matchedLibraryIds, targetPlatform.key) {
                        matchedLibraryIds.isNotEmpty() && (
                            (targetPlatform.key == "appleMusic" && BuildConfig.BACKEND_CACHE_URL.isNotBlank()) ||
                                (targetPlatform.key == "tidal" && BuildConfig.TIDAL_CLIENT_ID.isNotBlank())
                            )
                    }

                    var isSavingToLibrary by remember(res.playlistId, targetPlatform.key) { mutableStateOf(false) }
                    var savedLibraryOpenUrl by remember(res.playlistId, targetPlatform.key) { mutableStateOf<String?>(null) }
                    var savedLibraryTrackCount by remember(res.playlistId, targetPlatform.key) { mutableIntStateOf(0) }
                    var saveLibraryError by remember(res.playlistId, targetPlatform.key) { mutableStateOf<String?>(null) }

                    if (supportsDirectLibrarySave) {
                        val savedUrl = savedLibraryOpenUrl
                        if (!savedUrl.isNullOrBlank()) {
                            Button(
                                onClick = { openTrackOrQueueUrl(savedUrl, dismissSheet = true) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.playlist_open_saved_library, targetPlatform.displayName),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(
                                    R.string.playlist_save_to_library_success,
                                    savedLibraryTrackCount,
                                    targetPlatform.displayName
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            val appLang = remember { Locale.getDefault().language }
                            Button(
                                onClick = {
                                    if (!isPro) {
                                        de.goork.songflip.core.analytics.AptabaseClient.shared.trackEvent(
                                            eventName = "paywall_viewed",
                                            props = mapOf("source" to "playlist_library_save")
                                        )
                                        onOpenPaywall()
                                    } else if (!isSavingToLibrary) {
                                        isSavingToLibrary = true
                                        saveLibraryError = null
                                        coroutineScope.launch {
                                            when (val outcome = OAuthFlowCoordinator.savePlaylistToConnectedLibrary(
                                                context = context,
                                                targetPlatformKey = targetPlatform.key,
                                                title = title,
                                                tracks = res.tracks,
                                                appLangCode = appLang
                                            )) {
                                                is LibrarySaveUiOutcome.Saved -> {
                                                    savedLibraryOpenUrl = outcome.openUrl
                                                    savedLibraryTrackCount = outcome.addedTracks
                                                }
                                                LibrarySaveUiOutcome.Cancelled -> Unit
                                                is LibrarySaveUiOutcome.Failed -> {
                                                    saveLibraryError = when (outcome.error) {
                                                        LibraryWriteError.SUBSCRIPTION_REQUIRED ->
                                                            context.getString(R.string.playlist_save_error_subscription, targetPlatform.displayName)
                                                        else ->
                                                            context.getString(R.string.playlist_save_error_generic, targetPlatform.displayName)
                                                    }
                                                }
                                            }
                                            isSavingToLibrary = false
                                        }
                                    }
                                },
                                enabled = !isSavingToLibrary,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                if (isSavingToLibrary) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.playlist_save_to_library_saving, targetPlatform.displayName),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val baseLabel = stringResource(R.string.playlist_save_to_library_cta, targetPlatform.displayName)
                                    Text(
                                        text = baseLabel,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                    if (!isPro) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        ProCrownIcon(size = 15.dp, tint = LocalContentColor.current)
                                    }
                                }
                            }
                            if (!saveLibraryError.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = saveLibraryError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    val isBatchQueueSupported = remember(targetPlatform.key) {
                        de.goork.songflip.core.engine.PlaylistExporter.supportsBatchQueue(targetPlatform.key)
                    }

                    if (!isBatchQueueSupported && !(supportsDirectLibrarySave && isPro)) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .padding(top = 1.dp)
                                )
                                Text(
                                    text = stringResource(R.string.playlist_no_batch_queue_desc, targetPlatform.displayName),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = MaterialTheme.typography.bodySmall.lineHeight * 1.15f
                                )
                            }
                        }
                    }

                    val ctaText = if (!isBatchQueueSupported) {
                        stringResource(R.string.playlist_open_first_track, targetPlatform.displayName)
                    } else if (chunks.size > 1 && currentChunk != null) {
                        stringResource(R.string.playlist_open_import_part, currentChunk.partIndex, targetPlatform.displayName)
                    } else {
                        stringResource(R.string.playlist_open_import, targetPlatform.displayName)
                    }

                    if (!zeroOAuthUrl.isNullOrBlank()) {
                        // Queue Launch or First Track Playback
                        Button(
                            onClick = {
                                openTrackOrQueueUrl(zeroOAuthUrl, dismissSheet = true)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = ctaText,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // File Export Options (M3U8 & CSV) - Tonal style when batch queue not supported
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!isBatchQueueSupported) {
                                FilledTonalButton(
                                    onClick = {
                                        PlaylistShareHelper.shareM3u8(context, res.title, res.tracks)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FileDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.playlist_export_m3u8),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1
                                    )
                                }

                                FilledTonalButton(
                                    onClick = {
                                        PlaylistShareHelper.shareCsv(context, res.title, res.tracks)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.playlist_export_csv),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        PlaylistShareHelper.shareM3u8(context, res.title, res.tracks)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FileDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.playlist_export_m3u8),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        PlaylistShareHelper.shareCsv(context, res.title, res.tracks)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.playlist_export_csv),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clip = ClipData.newPlainText("SongFlip Playlist Link", webShareUrl)
                                clipboard?.setPrimaryClip(clip)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.playlist_share_copied),
                                    Toast.LENGTH_SHORT
                                ).show()

                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, webShareUrl)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                try {
                                    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.playlist_share_link)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    })
                                } catch (e: Exception) {
                                    SongFlipLogger.e("PlaylistConvert", "Failed to start share chooser", e)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.playlist_share_link),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    } else {
                        // Apple Music, Deezer, Tidal, Amazon: Primary Share & View Web-Playlist
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clip = ClipData.newPlainText("SongFlip Playlist Link", webShareUrl)
                                clipboard?.setPrimaryClip(clip)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.playlist_share_copied),
                                    Toast.LENGTH_SHORT
                                ).show()

                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, webShareUrl)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                try {
                                    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.playlist_share_link)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    })
                                } catch (e: Exception) {
                                    SongFlipLogger.e("PlaylistConvert", "Failed to start share chooser", e)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.playlist_share_link),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // File Export Options (M3U8 & CSV)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    PlaylistShareHelper.shareM3u8(context, res.title, res.tracks)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FileDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.playlist_export_m3u8),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    PlaylistShareHelper.shareCsv(context, res.title, res.tracks)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.playlist_export_csv),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = {
                                try {
                                    val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webShareUrl)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(webIntent)
                                } catch (e: Exception) {
                                    Log.w("PlaylistConvert", "Failed to open web share in browser: ${e.message}")
                                }
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OpenInBrowser,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.playlist_open_in_browser),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                is PlaylistConversionState.SamePlatform -> {
                    val targetDisplayName = PackageUtils.getPlatformDisplayName(targetPlatformKey)
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = stringResource(R.string.playlist_same_platform_title, targetDisplayName),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = stringResource(R.string.playlist_same_platform_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            try {
                                val (installedPkg, effectiveUri) = PackageUtils.resolveEffectiveLaunchTarget(
                                    context,
                                    playlistUrl,
                                    targetPlatformKey
                                )
                                val targetUri = Uri.parse(effectiveUri)
                                val intent = Intent(Intent.ACTION_VIEW, targetUri).apply {
                                    if (installedPkg != null) {
                                        setPackage(installedPkg)
                                    }
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                try {
                                    val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse(playlistUrl)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(fallbackIntent)
                                } catch (fallbackError: Exception) {
                                    android.util.Log.e("PlaylistConvert", "Fallback intent launch failed: ${fallbackError.message}", fallbackError)
                                }
                            }
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.playlist_dialog_action_open, targetDisplayName))
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.playlist_dialog_action_close))
                    }
                }
                else -> {}
            }
            }
        }
    }
}

