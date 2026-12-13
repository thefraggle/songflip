package de.goork.songflip.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import de.goork.songflip.R
import de.goork.songflip.core.cache.LinkHistoryItem
import de.goork.songflip.data.PackageUtils
import de.goork.songflip.ui.ServiceInfo

@Composable
fun RecentFlipsSection(
    items: List<LinkHistoryItem>,
    targetServices: List<ServiceInfo>,
    onItemClick: (LinkHistoryItem) -> Unit,
    onShowAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val unknownSourceLabel = stringResource(R.string.platform_label_unknown)
    val unknownSongLabel = stringResource(R.string.unknown_track)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.recent_songs),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onShowAllClick()
                },
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.show_all),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        items.take(3).forEach { item ->
            val cleanTargetKey = remember(item.targetPlatformKey, item.platform) {
                item.targetPlatformKey.ifBlank { item.platform }.substringBefore("_")
            }
            val sourceKey = remember(item.canonicalUrl) {
                PackageUtils.detectPlatformFromUrl(item.canonicalUrl)
            }
            val sourceName = remember(sourceKey, unknownSourceLabel) {
                if (sourceKey.isNotEmpty()) PackageUtils.getPlatformDisplayName(sourceKey) else unknownSourceLabel
            }
            val targetName = remember(cleanTargetKey) {
                PackageUtils.getPlatformDisplayName(cleanTargetKey)
            }
            val serviceIconRes = remember(cleanTargetKey, targetServices) {
                targetServices.firstOrNull { it.key == cleanTargetKey }?.iconResId
            }
            val thumbUrl = item.thumbnailUrl
            val isArtist = item.platform.contains("_artist")
            val isPlaylist = item.platform.contains("_playlist")
            val displayTitle = item.title.orEmpty().ifBlank { unknownSongLabel }
            val artistStr = item.artist.orEmpty()
            val subline = if (artistStr.isNotBlank()) {
                "$sourceName ➔ $targetName • $artistStr"
            } else {
                "$sourceName ➔ $targetName"
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onItemClick(item)
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!thumbUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(thumbUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = displayTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val fallbackIcon = when {
                                isArtist -> Icons.Outlined.Person
                                isPlaylist -> Icons.AutoMirrored.Outlined.QueueMusic
                                item.isAlbum -> Icons.Outlined.Album
                                else -> Icons.Outlined.MusicNote
                            }
                            Icon(
                                imageVector = fallbackIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (serviceIconRes != null) {
                        Icon(
                            painter = painterResource(serviceIconRes),
                            contentDescription = targetName,
                            tint = androidx.compose.ui.graphics.Color.Unspecified,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
