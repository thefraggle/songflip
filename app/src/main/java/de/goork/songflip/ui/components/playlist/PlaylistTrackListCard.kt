package de.goork.songflip.ui.components.playlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.goork.songflip.R
import de.goork.songflip.core.model.PlaylistTrackItem
import de.goork.songflip.core.model.TrackMatchConfidence
import de.goork.songflip.core.model.resolvedMatchConfidence

/**
 * Scrollable card displaying the list of converted tracks (#241, #302).
 */
@Composable
fun PlaylistTrackListCard(
    displayedTracks: List<PlaylistTrackItem>,
    trackOffset: Int = 0,
    onTrackClick: ((PlaylistTrackItem) -> Unit)? = null,
    onRefineTrack: ((globalIndex: Int, track: PlaylistTrackItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 204.dp)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            itemsIndexed(displayedTracks) { index, track ->
                val globalIdx = trackOffset + index
                TrackRowItem(
                    index = globalIdx + 1,
                    track = track,
                    onTrackClick = onTrackClick,
                    onRefineClick = onRefineTrack?.let { refine -> { refine(globalIdx, track) } }
                )
            }
        }
    }
}

@Composable
fun TrackRowItem(
    index: Int,
    track: PlaylistTrackItem,
    onTrackClick: ((PlaylistTrackItem) -> Unit)? = null,
    onRefineClick: (() -> Unit)? = null
) {
    val canPlay = !track.targetUrl.isNullOrBlank() && onTrackClick != null
    val confidence = track.resolvedMatchConfidence()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = canPlay) { onTrackClick?.invoke(track) }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$index",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.width(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (track.artist.isNotBlank()) {
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                when (confidence) {
                    TrackMatchConfidence.ISRC -> {
                        Text(
                            text = stringResource(R.string.playlist_confidence_isrc),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFF10B981),
                            maxLines = 1
                        )
                    }
                    TrackMatchConfidence.TITLE -> {
                        Text(
                            text = stringResource(R.string.playlist_confidence_direct),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            maxLines = 1
                        )
                    }
                    TrackMatchConfidence.SEARCH_FALLBACK -> {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFFF59E0B).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = stringResource(R.string.playlist_confidence_fallback),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFFF59E0B),
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    TrackMatchConfidence.NONE -> Unit
                }
            }
        }
        if (canPlay) {
            Icon(
                imageVector = Icons.Outlined.PlayCircleOutline,
                contentDescription = track.title,
                tint = Color(0xFF10B981),
                modifier = Modifier.size(20.dp)
            )
        } else if (track.matched) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = Color(0xFF10B981),
                modifier = Modifier.size(16.dp)
            )
        } else {
            Text(
                text = "—",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }
        if (onRefineClick != null) {
            IconButton(
                onClick = onRefineClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = stringResource(R.string.disambiguate_action),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
