package de.goork.songflip.ui.components.history

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.goork.songflip.R
import de.goork.songflip.core.cache.LinkHistoryItem
import de.goork.songflip.core.engine.HistoryBundleScope
import de.goork.songflip.core.engine.HistoryPlaylistBundler
import de.goork.songflip.core.engine.PlaylistConverterEngine
import de.goork.songflip.core.engine.PlaylistExporter
import de.goork.songflip.data.ProManager
import de.goork.songflip.ui.components.PlaylistShareHelper
import kotlinx.coroutines.launch

/**
 * Compact 1-tap Playlist Bundle bar shown inside History's Identified / Favorites filters (#308).
 */
@Composable
fun HistoryPlaylistBundleCard(
    items: List<LinkHistoryItem>,
    isFavorites: Boolean,
    targetPlatformKey: String,
    isPro: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val allEligible = remember(items) { HistoryPlaylistBundler.filterEligibleTracks(items) }
    val sessionEligible = remember(items) {
        HistoryPlaylistBundler.selectScopeItems(items, HistoryBundleScope.LAST_SESSION)
    }
    if (allEligible.size < 2) return

    val showSessionToggle = !isFavorites && sessionEligible.size >= 2 && sessionEligible.size < allEligible.size
    var bundleScope by remember(isFavorites, allEligible.size) {
        mutableStateOf(
            if (showSessionToggle) HistoryBundleScope.LAST_SESSION else HistoryBundleScope.ALL
        )
    }
    val activeItems = if (bundleScope == HistoryBundleScope.LAST_SESSION && sessionEligible.size >= 2) {
        sessionEligible
    } else {
        allEligible
    }

    val newestTs = activeItems.firstOrNull()?.timestamp ?: System.currentTimeMillis()
    val bundleTitle = remember(isFavorites, newestTs) {
        HistoryPlaylistBundler.defaultBundleTitle(isFavorites = isFavorites, epochMs = newestTs)
    }
    val bundledTracks = remember(activeItems, targetPlatformKey) {
        HistoryPlaylistBundler.toPlaylistTrackItems(activeItems, targetPlatformKey)
    }
    val supportsQueue = remember(targetPlatformKey) {
        PlaylistExporter.supportsBatchQueue(targetPlatformKey)
    }

    var isResolvingQueue by remember { mutableStateOf(false) }
    var isResolvingShare by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }
    var cachedShareKey by remember { mutableStateOf("") }
    var cachedShareUrl by remember { mutableStateOf<String?>(null) }

    val currentCacheKey = "${bundleScope.name}|${activeItems.size}|$newestTs|$targetPlatformKey"

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.history_bundle_title, activeItems.size),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (showSessionToggle) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = bundleScope == HistoryBundleScope.LAST_SESSION,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            bundleScope = HistoryBundleScope.LAST_SESSION
                        },
                        label = {
                            Text(stringResource(R.string.history_bundle_scope_session, sessionEligible.size))
                        }
                    )
                    FilterChip(
                        selected = bundleScope == HistoryBundleScope.ALL,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            bundleScope = HistoryBundleScope.ALL
                        },
                        label = {
                            Text(stringResource(R.string.history_bundle_scope_all, allEligible.size))
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (supportsQueue) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val directUrl = if (HistoryPlaylistBundler.hasDirectBatchQueueIds(bundledTracks, targetPlatformKey)) {
                                PlaylistExporter.calculateChunks(
                                    tracks = bundledTracks,
                                    chunkSize = PlaylistExporter.DEFAULT_CHUNK_SIZE,
                                    targetPlatform = targetPlatformKey,
                                    playlistTitle = bundleTitle
                                ).firstOrNull()?.zeroOAuthUrl
                            } else null

                            if (!directUrl.isNullOrBlank()) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(directUrl)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                                return@Button
                            }

                            isResolvingQueue = true
                            scope.launch {
                                val importTracks = HistoryPlaylistBundler.toParsedImportTracks(activeItems)
                                val result = PlaylistConverterEngine.shared.convertImportedTracks(
                                    tracks = importTracks,
                                    targetPlatformKey = targetPlatformKey,
                                    isPro = isPro,
                                    playlistTitle = bundleTitle,
                                    authToken = ProManager.getAuthToken()
                                )
                                isResolvingQueue = false
                                result.onSuccess { converted ->
                                    val launchUrl = converted.zeroOAuthUrl ?: converted.webShareUrl
                                    if (!launchUrl.isNullOrBlank()) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(launchUrl)).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                            )
                                        }
                                    } else {
                                        Toast.makeText(context, context.getString(R.string.playlist_error_desc), Toast.LENGTH_SHORT).show()
                                    }
                                }.onFailure {
                                    Toast.makeText(context, context.getString(R.string.playlist_error_desc), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isResolvingQueue && !isResolvingShare,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isResolvingQueue) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.history_bundle_queue_play),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val cached = if (cachedShareKey == currentCacheKey) cachedShareUrl else null
                        if (!cached.isNullOrBlank()) {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, bundleTitle)
                                putExtra(Intent.EXTRA_TEXT, cached)
                            }
                            context.startActivity(
                                Intent.createChooser(shareIntent, context.getString(R.string.history_bundle_share_link)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                            return@OutlinedButton
                        }

                        isResolvingShare = true
                        scope.launch {
                            val importTracks = HistoryPlaylistBundler.toParsedImportTracks(activeItems)
                            val result = PlaylistConverterEngine.shared.convertImportedTracks(
                                tracks = importTracks,
                                targetPlatformKey = targetPlatformKey,
                                isPro = isPro,
                                playlistTitle = bundleTitle,
                                authToken = ProManager.getAuthToken()
                            )
                            isResolvingShare = false
                            result.onSuccess { converted ->
                                val shareUrl = converted.webShareUrl ?: "https://songflip.link/p/${converted.playlistId}"
                                cachedShareKey = currentCacheKey
                                cachedShareUrl = shareUrl
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, bundleTitle)
                                    putExtra(Intent.EXTRA_TEXT, shareUrl)
                                }
                                context.startActivity(
                                    Intent.createChooser(shareIntent, context.getString(R.string.history_bundle_share_link)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }.onFailure {
                                Toast.makeText(context, context.getString(R.string.playlist_error_desc), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !isResolvingQueue && !isResolvingShare,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = if (supportsQueue) Modifier.weight(1f) else Modifier.weight(1.4f)
                ) {
                    if (isResolvingShare) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.history_bundle_share_link),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    OutlinedButton(
                        onClick = { showExportMenu = true },
                        enabled = !isResolvingQueue && !isResolvingShare,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = stringResource(R.string.history_bundle_export),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showExportMenu,
                        onDismissRequest = { showExportMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlist_export_m3u8)) },
                            onClick = {
                                showExportMenu = false
                                PlaylistShareHelper.shareM3u8(context, bundleTitle, bundledTracks)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlist_export_csv)) },
                            onClick = {
                                showExportMenu = false
                                PlaylistShareHelper.shareCsv(context, bundleTitle, bundledTracks)
                            }
                        )
                    }
                }
            }
        }
    }
}
