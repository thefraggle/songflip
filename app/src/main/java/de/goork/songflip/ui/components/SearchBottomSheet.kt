package de.goork.songflip.ui.components

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import de.goork.songflip.R
import de.goork.songflip.core.analytics.AptabaseClient
import de.goork.songflip.core.engine.CatalogSearchEngine
import de.goork.songflip.core.engine.SearchTrackResult
import de.goork.songflip.core.engine.SongLinkEngine
import de.goork.songflip.core.model.ResolutionResult
import de.goork.songflip.core.util.UrlUtils
import de.goork.songflip.data.PackageUtils
import de.goork.songflip.data.ProManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchBottomSheet(
    targetPlatformKey: String,
    onDismissRequest: () -> Unit,
    onOpenProPaywall: () -> Unit = {},
    onImportPlaylistFile: () -> Unit = {},
    onOpenPlaylistConversion: ((String) -> Unit)? = null,
    canRequestReview: Boolean = true
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val proState by ProManager.proState.collectAsState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val settingsRepository = remember(context) { de.goork.songflip.data.SettingsRepository(context) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SearchTrackResult>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var isResolvingUrl by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSearchError by remember { mutableStateOf(false) }
    var retryNonce by remember { mutableStateOf(0) }
    var resolvingTrackId by remember { mutableStateOf<String?>(null) }
    var clipboardMusicUrl by remember { mutableStateOf<String?>(null) }

    var qrCodeTrack by remember { mutableStateOf<SearchTrackResult?>(null) }
    var pickerTrack by remember { mutableStateOf<SearchTrackResult?>(null) }

    val listState = rememberLazyListState()

    // Read clipboard for supported music URL only when autoClipboardDetect is enabled
    DisposableEffect(Unit) {
        if (de.goork.songflip.data.SettingsRepository(context).autoClipboardDetect) {
            try {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                val clip = clipboard?.primaryClip
                val clipText = if (clip != null && clip.itemCount > 0) clip.getItemAt(0)?.text?.toString()?.trim() else null
                if (!clipText.isNullOrBlank() && UrlUtils.isSupportedMusicOrAggregatorUrl(clipText)) {
                    clipboardMusicUrl = clipText
                }
            } catch (t: Throwable) {
                de.goork.songflip.core.util.SongFlipLogger.w("SearchBottomSheet", "Clipboard read skipped", t)
            }
        }
        onDispose { }
    }

    // Dismiss keyboard automatically when user scrolls the results list
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            keyboardController?.hide()
        }
    }

    val trimmedQuery = searchQuery.trim()
    val isDirectMusicUrl = remember(trimmedQuery) {
        trimmedQuery.isNotBlank() && (
            trimmedQuery.startsWith("http://", ignoreCase = true) ||
            trimmedQuery.startsWith("https://", ignoreCase = true) ||
            UrlUtils.isSupportedMusicOrAggregatorUrl(trimmedQuery)
        )
    }

    // Debounced search trigger
    LaunchedEffect(searchQuery, retryNonce) {
        val trimmed = searchQuery.trim()
        if (isDirectMusicUrl || trimmed.length < 2) {
            searchResults = emptyList()
            isLoading = false
            errorMessage = null
            isSearchError = false
            return@LaunchedEffect
        }
        delay(350L)
        isLoading = true
        errorMessage = null
        isSearchError = false
        val result = withContext(Dispatchers.IO) {
            CatalogSearchEngine.shared.search(trimmed, limit = 35)
        }
        isLoading = false
        result.onSuccess { list ->
            searchResults = list
            if (list.isEmpty()) {
                errorMessage = context.getString(R.string.search_empty)
            }
        }.onFailure { err ->
            isSearchError = true
            errorMessage = err.message?.takeIf { it.isNotBlank() } ?: context.getString(R.string.search_error)
        }
    }

    val targetDisplayName = remember(targetPlatformKey) {
        PackageUtils.getPlatformDisplayName(targetPlatformKey)
    }

    fun launchTargetPlayer(targetUrl: String, nativeAppUri: String?, platformKey: String) {
        val success = PackageUtils.launchTargetOrFallback(context, targetUrl, platformKey, nativeAppUri)
        if (success) {
            onDismissRequest()
        } else {
            Toast.makeText(context, context.getString(R.string.redirect_error_toast), Toast.LENGTH_SHORT).show()
        }
    }

    fun flipTrack(track: SearchTrackResult) {
        val sourceUrl = track.sourceUrl
        if (sourceUrl.isNullOrBlank() || resolvingTrackId != null) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        resolvingTrackId = track.id
        coroutineScope.launch {
            val res = withContext(Dispatchers.IO) {
                withTimeoutOrNull(12_000L) {
                    SongLinkEngine.shared.resolveTargetUrl(
                        inputUrl = sourceUrl,
                        targetPlatformKey = targetPlatformKey,
                        isPro = proState.isPro,
                        authToken = de.goork.songflip.data.ProManager.getAuthToken(),
                        audiophileMode = proState.isPro && settingsRepository.audiophileMode
                    )
                }
            }
            resolvingTrackId = null
            when (res) {
                is ResolutionResult.Success -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    SongLinkEngine.shared.cache.markAsHistory(sourceUrl, targetPlatformKey)
                    settingsRepository.incrementSuccessfulFlips()
                    if (canRequestReview) {
                        // Defer to next ON_RESUME so Play Core does not race external player trampoline (#142)
                        de.goork.songflip.data.ReviewHelper.deferReviewUntilNextResume(
                            settingsRepository = settingsRepository,
                            trigger = "search_flip_success"
                        )
                    }
                    AptabaseClient.shared.trackLinkFlipped(
                        target = targetPlatformKey,
                        isAlbum = res.isAlbum,
                        isSearch = res.isSearchFallback,
                        source = "in_app_search"
                    )
                    if (res.isSearchFallback) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.redirect_search_fallback_toast, targetDisplayName),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    launchTargetPlayer(res.targetUrl, res.nativeAppUri, targetPlatformKey)
                }
                else -> {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    Toast.makeText(context, context.getString(R.string.redirect_error_toast), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .closeOnEsc(onDismissRequest)
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = stringResource(R.string.search_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = onDismissRequest,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.pause_cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Search input field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.search_hint_unified)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (clipboardMusicUrl != null) {
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            searchQuery = clipboardMusicUrl!!
                        }) {
                            Icon(
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = stringResource(R.string.search_paste_clipboard_action),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            )

            // Clipboard Paste Chip
            if (searchQuery.isBlank() && clipboardMusicUrl != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    SuggestionChip(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            searchQuery = clipboardMusicUrl!!
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.search_paste_clipboard_action),
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            }

            // Direct Music URL Card
            if (isDirectMusicUrl) {
                val isPlaylistUrl = remember(trimmedQuery) { UrlUtils.isPlaylistUrl(trimmedQuery) }
                val detectedPlatform = remember(trimmedQuery) { UrlUtils.detectPlatform(trimmedQuery) }
                val detectedPlatformName = detectedPlatform?.let { PackageUtils.getPlatformDisplayName(it.key) } ?: "Music"

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.search_link_detected_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = detectedPlatformName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Text(
                            text = trimmedQuery,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isPlaylistUrl) {
                                    onOpenPlaylistConversion?.invoke(trimmedQuery)
                                    onDismissRequest()
                                } else {
                                    isResolvingUrl = true
                                    coroutineScope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            withTimeoutOrNull(12_000L) {
                                                SongLinkEngine.shared.resolveTargetUrl(
                                                    inputUrl = trimmedQuery,
                                                    targetPlatformKey = targetPlatformKey,
                                                    isPro = proState.isPro,
                                                    authToken = de.goork.songflip.data.ProManager.getAuthToken(),
                                                    audiophileMode = proState.isPro && settingsRepository.audiophileMode
                                                )
                                            }
                                        }
                                        isResolvingUrl = false
                                        when (res) {
                                            is ResolutionResult.Success -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                SongLinkEngine.shared.cache.markAsHistory(trimmedQuery, targetPlatformKey)
                                                settingsRepository.incrementSuccessfulFlips()
                                                if (canRequestReview) {
                                                    // Defer to next ON_RESUME so Play Core does not race external player trampoline (#142)
                                                    de.goork.songflip.data.ReviewHelper.deferReviewUntilNextResume(
                                                        settingsRepository = settingsRepository,
                                                        trigger = "search_flip_success"
                                                    )
                                                }
                                                AptabaseClient.shared.trackLinkFlipped(
                                                    target = targetPlatformKey,
                                                    isAlbum = res.isAlbum,
                                                    isSearch = res.isSearchFallback,
                                                    source = "in_app_search_url"
                                                )
                                                if (res.isSearchFallback) {
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(R.string.redirect_search_fallback_toast, targetDisplayName),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                                launchTargetPlayer(res.targetUrl, res.nativeAppUri, targetPlatformKey)
                                            }
                                            else -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                Toast.makeText(context, context.getString(R.string.redirect_error_toast), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            },
                            enabled = !isResolvingUrl,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            if (isResolvingUrl) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaylistUrl) Icons.AutoMirrored.Outlined.QueueMusic else Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isPlaylistUrl) {
                                        stringResource(R.string.search_flip_playlist_action)
                                    } else {
                                        stringResource(R.string.search_flip_track_action, targetDisplayName)
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isResolvingUrl || resolvingTrackId != null) {
                ResolvingSignalBanner(
                    statusText = stringResource(R.string.listen_status_resolving),
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else if (!errorMessage.isNullOrBlank() && searchResults.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (isSearchError) {
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                retryNonce++
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
            } else if (searchResults.isEmpty() && searchQuery.isBlank()) {
                val sampleTracks = remember {
                    listOf(
                        "Queen – Bohemian Rhapsody" to "Queen Bohemian Rhapsody",
                        "Daft Punk – Instant Crush" to "Daft Punk Instant Crush",
                        "Billie Eilish – Birds of a Feather" to "Billie Eilish Birds of a Feather"
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.search_initial_prompt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        sampleTracks.forEach { (label, query) ->
                            SuggestionChip(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    searchQuery = query
                                },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onImportPlaylistFile()
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FileOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.playlist_import_file_btn))
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(searchResults, key = { it.id }) { track ->
                        val isResolving = resolvingTrackId == track.id
                        var showMenu by remember { mutableStateOf(false) }

                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isResolving) {
                                    flipTrack(track)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Cover Art mit Play-Overlay
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp))
                                        .clickable(enabled = !isResolving) {
                                            flipTrack(track)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!track.coverUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(track.coverUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = track.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.MusicNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    // Subtle Play Indicator Badge (unten rechts auf dem Cover)
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(2.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = stringResource(R.string.action_open),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }

                                    if (isResolving) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.5f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.dp,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                // Metadata
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val albumOrPlatform = track.album?.takeIf { it.isNotBlank() } ?: targetDisplayName
                                    Text(
                                        text = albumOrPlatform,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Option A: Aufgeräumtes 3-Punkte-Aktionsmenü (⋮)
                                Box {
                                    IconButton(
                                        onClick = { showMenu = true },
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = stringResource(R.string.action_more_options),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false }
                                    ) {
                                        // 1. Teilen / FlipPage (mit PRO-Krone bei Free)
                                        DropdownMenuItem(
                                            text = {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(stringResource(R.string.share_universal_link))
                                                    if (!proState.isPro) {
                                                        ProCrownIcon(size = 14.dp)
                                                    }
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.Share,
                                                    contentDescription = null,
                                                    tint = if (proState.isPro) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showMenu = false
                                                val sUrl = track.sourceUrl
                                                if (sUrl.isNullOrBlank()) return@DropdownMenuItem
                                                if (proState.isPro) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    val shareUrl = ProManager.getUniversalWebShareUrl(sUrl)
                                                    ProManager.warmupUniversalShare(sUrl)
                                                    AptabaseClient.shared.trackSharePageGenerated(target = "search")
                                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, shareUrl)
                                                        putExtra(Intent.EXTRA_TITLE, track.title)
                                                    }
                                                    try {
                                                        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share_universal_link)))
                                                    } catch (e: Exception) {
                                                        de.goork.songflip.core.util.SongFlipLogger.w("SearchBottomSheet", "Failed to launch share chooser: ${e.message}", e)
                                                        Toast.makeText(context, context.getString(R.string.redirect_error_toast), Toast.LENGTH_SHORT).show()
                                                    }
                                                } else {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onOpenProPaywall()
                                                }
                                            }
                                        )

                                        // 2. QR-Code zur FlipPage (NUR bei Pro sichtbar!)
                                        if (proState.isPro) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.history_qr_action)) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Outlined.QrCode,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    showMenu = false
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    qrCodeTrack = track
                                                }
                                            )
                                        }

                                        // 3. In anderem Player öffnen
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.quick_picker_title)) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.Tune,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showMenu = false
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pickerTrack = track
                                            }
                                        )

                                        // 4. Link kopieren
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_copy)) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.ContentCopy,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showMenu = false
                                                val sUrl = track.sourceUrl
                                                if (!sUrl.isNullOrBlank()) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    clipboard.setPrimaryClip(ClipData.newPlainText("SongFlip Link", sUrl))
                                                    Toast.makeText(context, context.getString(R.string.link_copied), Toast.LENGTH_SHORT).show()
                                                    if (canRequestReview) {
                                                        (context as? android.app.Activity)?.let { act ->
                                                            de.goork.songflip.data.ReviewHelper.maybeRequestReview(
                                                                activity = act,
                                                                settingsRepository = settingsRepository,
                                                                trigger = "search_action_success",
                                                                canRequestInSession = canRequestReview
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // QR-Code Dialog (nur Pro)
    qrCodeTrack?.let { tr ->
        val sUrl = tr.sourceUrl
        if (!sUrl.isNullOrBlank()) {
            val shareUrl = ProManager.getUniversalWebShareUrl(sUrl)
            LaunchedEffect(sUrl) {
                ProManager.warmupUniversalShare(sUrl)
            }
            QRCodeDialog(
                url = shareUrl,
                title = tr.title,
                artist = tr.artist,
                onDismissRequest = {
                    qrCodeTrack = null
                    if (canRequestReview) {
                        (context as? android.app.Activity)?.let { act ->
                            de.goork.songflip.data.ReviewHelper.maybeRequestReview(
                                activity = act,
                                settingsRepository = settingsRepository,
                                trigger = "search_action_success",
                                canRequestInSession = canRequestReview
                            )
                        }
                    }
                }
            )
        }
    }

    // Quick Target Picker Sheet
    pickerTrack?.let { tr ->
        val sUrl = tr.sourceUrl
        QuickTargetPickerBottomSheet(
            trackTitle = tr.title,
            artistName = tr.artist,
            isResolving = resolvingTrackId == tr.id,
            selectedPlatformKey = targetPlatformKey,
            onDismissRequest = { pickerTrack = null },
            onPlatformSelected = { pickedTarget ->
                pickerTrack = null
                if (!sUrl.isNullOrBlank()) {
                    resolvingTrackId = tr.id
                    coroutineScope.launch {
                        val res = withContext(Dispatchers.IO) {
                            withTimeoutOrNull(12_000L) {
                                SongLinkEngine.shared.resolveTargetUrl(
                                    inputUrl = sUrl,
                                    targetPlatformKey = pickedTarget,
                                    isPro = proState.isPro,
                                    authToken = de.goork.songflip.data.ProManager.getAuthToken(),
                                    audiophileMode = proState.isPro && settingsRepository.audiophileMode
                                )
                            }
                        }
                        resolvingTrackId = null
                        if (res is ResolutionResult.Success) {
                            SongLinkEngine.shared.cache.markAsHistory(sUrl, pickedTarget)
                            settingsRepository.incrementSuccessfulFlips()
                            if (canRequestReview) {
                                // Defer to next ON_RESUME so Play Core does not race external player trampoline (#142)
                                de.goork.songflip.data.ReviewHelper.deferReviewUntilNextResume(
                                    settingsRepository = settingsRepository,
                                    trigger = "search_flip_success"
                                )
                            }
                            AptabaseClient.shared.trackLinkFlipped(
                                target = pickedTarget,
                                isAlbum = res.isAlbum,
                                isSearch = res.isSearchFallback,
                                source = "in_app_search"
                            )
                            launchTargetPlayer(res.targetUrl, res.nativeAppUri, pickedTarget)
                        } else {
                            Toast.makeText(context, context.getString(R.string.redirect_error_toast), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )
    }
}

/**
 * Compact, high-contrast status indicator shown while a track or link is being resolved.
 * Respects system reduced-motion settings by falling back to static signal bars.
 */
@Composable
private fun ResolvingSignalBanner(
    statusText: String,
    modifier: Modifier = Modifier
) {
    val animatorsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
    val barHeights: List<Float> = if (animatorsEnabled) {
        val transition = rememberInfiniteTransition(label = "resolving_signal")
        val bar1 by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 420, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar1"
        )
        val bar2 by transition.animateFloat(
            initialValue = 0.9f,
            targetValue = 0.3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 360, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar2"
        )
        val bar3 by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 480, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar3"
        )
        listOf(bar1, bar2, bar3)
    } else {
        listOf(0.55f, 1.0f, 0.7f)
    }

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.height(14.dp)
            ) {
                barHeights.forEach { fraction ->
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight(fraction)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
