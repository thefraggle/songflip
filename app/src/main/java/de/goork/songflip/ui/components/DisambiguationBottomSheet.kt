package de.goork.songflip.ui.components

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import de.goork.songflip.R
import de.goork.songflip.core.engine.DisambiguationCandidate
import de.goork.songflip.core.engine.DisambiguationEngine
import de.goork.songflip.core.engine.SongLinkEngine
import de.goork.songflip.core.util.UrlUtils
import de.goork.songflip.data.PackageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun formatTrackDuration(durationMs: Long?): String? {
    if (durationMs == null || durationMs <= 0L) return null
    val totalSeconds = durationMs / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

internal fun formatCandidateMeta(album: String?, durationMs: Long?): String? {
    val cleanAlbum = album?.trim()?.takeIf { it.isNotEmpty() }
    val cleanDuration = formatTrackDuration(durationMs)
    return listOfNotNull(cleanAlbum, cleanDuration).joinToString(" · ").takeIf { it.isNotEmpty() }
}

private class DisambiguationPreviewController(
    private val context: Context,
    private val onStateChanged: (playingId: String?, preparingId: String?) -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var mediaPlayer: MediaPlayer? = null
    private var activeId: String? = null
    private var focusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            stop()
        }
    }

    fun toggle(candidateId: String, previewUrl: String) {
        if (activeId == candidateId) {
            stop()
            return
        }
        stop()
        if (!UrlUtils.isSafeTargetUrl(previewUrl)) return

        activeId = candidateId
        onStateChanged(null, candidateId)
        requestFocus()

        val player = MediaPlayer()
        mediaPlayer = player
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            player.setDataSource(previewUrl)
            player.setOnPreparedListener { mp ->
                if (activeId == candidateId) {
                    mp.start()
                    onStateChanged(candidateId, null)
                } else {
                    mp.release()
                }
            }
            player.setOnCompletionListener {
                stop()
            }
            player.setOnErrorListener { _, _, _ ->
                stop()
                true
            }
            player.prepareAsync()
        } catch (_: Exception) {
            stop()
        }
    }

    fun stop() {
        activeId = null
        onStateChanged(null, null)
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }
        abandonFocus()
    }

    private fun requestFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            focusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            )
        }
    }

    private fun abandonFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(focusChangeListener)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisambiguationBottomSheet(
    cacheKey: String? = null,
    title: String,
    artist: String,
    targetPlatformKey: String,
    currentMatchedUrl: String,
    onDismissRequest: () -> Unit,
    launchTargetOnSelect: Boolean = true,
    onCandidateSelected: ((DisambiguationCandidate) -> Unit)? = null,
    onMatchUpdated: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    var candidates by remember { mutableStateOf<List<DisambiguationCandidate>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var applyingCandidateId by remember { mutableStateOf<String?>(null) }
    var playingCandidateId by remember { mutableStateOf<String?>(null) }
    var preparingCandidateId by remember { mutableStateOf<String?>(null) }

    val previewController = remember(context) {
        DisambiguationPreviewController(context) { playingId, preparingId ->
            playingCandidateId = playingId
            preparingCandidateId = preparingId
        }
    }

    DisposableEffect(previewController) {
        onDispose { previewController.stop() }
    }

    val targetDisplayName = remember(targetPlatformKey) {
        PackageUtils.getPlatformDisplayName(targetPlatformKey)
    }

    LaunchedEffect(title, artist, targetPlatformKey) {
        isLoading = true
        errorMessage = null
        val res = withContext(Dispatchers.IO) {
            DisambiguationEngine.shared.getCandidates(
                title = title,
                artist = artist,
                targetPlatformKey = targetPlatformKey,
                currentMatchedUrl = currentMatchedUrl,
                limit = 8
            )
        }
        isLoading = false
        res.onSuccess { list ->
            candidates = list
            if (list.isEmpty()) {
                errorMessage = context.getString(R.string.disambiguate_empty)
            }
        }.onFailure { err ->
            errorMessage = err.message ?: context.getString(R.string.disambiguate_error)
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
                .fillMaxHeight(0.85f)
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
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.disambiguate_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.disambiguate_subtitle, targetDisplayName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(onClick = onDismissRequest) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.pause_cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else if (!errorMessage.isNullOrBlank() && candidates.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(candidates, key = { it.id }) { candidate ->
                        val isApplying = applyingCandidateId == candidate.id
                        val isCurrent = candidate.isCurrentMatch

                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrent)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                else
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            border = if (isCurrent) androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isApplying) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    applyingCandidateId = candidate.id
                                    coroutineScope.launch {
                                        val success = if (cacheKey.isNullOrBlank()) {
                                            true
                                        } else {
                                            withContext(Dispatchers.IO) {
                                                SongLinkEngine.shared.cache.updateTargetUrl(
                                                    cacheKey = cacheKey,
                                                    newTargetUrl = candidate.targetUrl,
                                                    newNativeAppUri = candidate.nativeAppUri
                                                )
                                            }
                                        }
                                        applyingCandidateId = null
                                        if (success) {
                                            de.goork.songflip.core.analytics.AptabaseClient.shared.trackEvent(
                                                "match_disambiguated",
                                                mapOf(
                                                    "target" to targetPlatformKey,
                                                    "title" to candidate.title,
                                                    "artist" to candidate.artist
                                                )
                                            )
                                            onCandidateSelected?.invoke(candidate)
                                            onMatchUpdated(candidate.targetUrl)
                                            Toast.makeText(context, context.getString(R.string.disambiguate_success), Toast.LENGTH_SHORT).show()
                                            if (launchTargetOnSelect) {
                                                PackageUtils.launchTargetOrFallback(
                                                    context,
                                                    candidate.targetUrl,
                                                    targetPlatformKey,
                                                    candidate.nativeAppUri
                                                )
                                            }
                                            onDismissRequest()
                                        } else {
                                            Toast.makeText(context, context.getString(R.string.redirect_error_toast), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Cover
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!candidate.coverUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(candidate.coverUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = candidate.title,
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

                                    if (isApplying) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.5f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.dp,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                // Details
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = candidate.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = candidate.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val metaText = formatCandidateMeta(candidate.album, candidate.durationMs)
                                    if (metaText != null) {
                                        Text(
                                            text = metaText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                val previewUrl = candidate.previewUrl?.takeIf { UrlUtils.isSafeTargetUrl(it) }
                                if (previewUrl != null) {
                                    val isPlaying = playingCandidateId == candidate.id
                                    val isPreparing = preparingCandidateId == candidate.id
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            previewController.toggle(candidate.id, previewUrl)
                                        },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        if (isPreparing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                contentDescription = if (isPlaying) "Pause preview" else "Play 30s preview",
                                                tint = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                if (isCurrent) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.disambiguate_current),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
}
