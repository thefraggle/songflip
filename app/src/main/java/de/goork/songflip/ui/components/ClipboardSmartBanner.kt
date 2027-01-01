package de.goork.songflip.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.sp
import de.goork.songflip.R
import de.goork.songflip.core.util.UrlUtils

@Composable
fun ClipboardSmartBanner(
    musicUrl: String,
    targetPlatformName: String,
    onOpenInTarget: (String) -> Unit,
    onShareUniversalLink: (String) -> Unit,
    onDismiss: () -> Unit,
    isPro: Boolean = false,
    isPlaylist: Boolean = false,
    isPodcastOrAudiobook: Boolean = false,
    isAudiobook: Boolean = false,
    onOpenPlaylist: ((String) -> Unit)? = null,
    onOpenPodcast: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val platformName = detectSourcePlatformName(
        url = musicUrl,
        universalLabel = stringResource(R.string.platform_label_universal),
        unknownLabel = stringResource(R.string.platform_label_unknown)
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isPlaylist -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                isPodcastOrAudiobook -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            }
        ),
        border = BorderStroke(
            1.dp,
            when {
                isPlaylist -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                isPodcastOrAudiobook -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            }
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: Icon + Title + Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val headerIcon = when {
                        isPlaylist -> Icons.AutoMirrored.Outlined.QueueMusic
                        isAudiobook -> Icons.Outlined.AutoStories
                        isPodcastOrAudiobook -> Icons.Outlined.Mic
                        else -> Icons.Outlined.ContentPaste
                    }
                    val headerTint = when {
                        isPlaylist -> MaterialTheme.colorScheme.tertiary
                        isPodcastOrAudiobook -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.primary
                    }
                    val headerTitleRes = when {
                        isPlaylist -> R.string.playlist_dialog_title
                        isAudiobook -> R.string.audiobook_dialog_title
                        isPodcastOrAudiobook -> R.string.podcast_dialog_title
                        else -> R.string.clipboard_banner_title
                    }

                    Icon(
                        imageVector = headerIcon,
                        contentDescription = null,
                        tint = headerTint,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(headerTitleRes),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(android.R.string.cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // URL Snippet with Platform Badge and optional Playlist/Podcast Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = platformName,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                if (isPlaylist) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = stringResource(R.string.playlist_badge),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else if (isPodcastOrAudiobook) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = stringResource(if (isAudiobook) R.string.audiobook_badge else R.string.podcast_badge),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = musicUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (isPlaylist) {
                Text(
                    text = "💡 " + stringResource(R.string.playlist_banner_public_notice),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isPlaylist) {
                    val isSamePlaylistPlatform = platformName.equals(targetPlatformName, ignoreCase = true)
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenPlaylist?.invoke(musicUrl) ?: onOpenInTarget(musicUrl)
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = if (isSamePlaylistPlatform) Icons.AutoMirrored.Outlined.OpenInNew else Icons.AutoMirrored.Outlined.QueueMusic,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSamePlaylistPlatform) {
                                stringResource(R.string.playlist_banner_action_open, platformName)
                            } else {
                                stringResource(R.string.clipboard_banner_action_open, targetPlatformName)
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (isAudiobook) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenPodcast?.invoke(musicUrl) ?: onOpenInTarget(musicUrl)
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.playlist_banner_action_open, platformName),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenInTarget(musicUrl)
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(if (isPro) 1.3f else 1.0f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.clipboard_banner_action_open, targetPlatformName),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onShareUniversalLink(musicUrl)
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1.0f)
                    ) {
                        if (!isPro) {
                            Text(
                                text = "💎",
                                fontSize = 12.sp,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = stringResource(R.string.clipboard_banner_action_share),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (!isPro) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** Brand names stay as-is; only the generic fallbacks are localized and passed in by the caller. */
fun detectSourcePlatformName(url: String, universalLabel: String, unknownLabel: String): String {
    val lower = url.lowercase()
    return when {
        lower.contains("spotify.com") || lower.contains("spotify.link") || lower.contains("spotify.app.link") || lower.contains("spoti.fi") -> "Spotify"
        lower.contains("apple.com") || lower.contains("apple.co") || lower.contains("itun.es") -> "Apple Music"
        lower.contains("youtube.com") || lower.contains("youtu.be") -> "YouTube Music"
        lower.contains("deezer.com") || lower.contains("deezer.page.link") || lower.contains("link.deezer.com") -> "Deezer"
        lower.contains("tidal.com") || lower.contains("tidal.link") -> "Tidal"
        lower.contains("amazon.") || lower.contains("amzn.to") || lower.contains("amzn.eu") || lower.contains("amzn.asia") || lower.contains("a.co") -> "Amazon Music"
        lower.contains("soundcloud.com") || lower.contains("on.soundcloud.com") -> "SoundCloud"
        lower.contains("bandcamp.com") -> "Bandcamp"
        lower.contains("qobuz.com") -> "Qobuz"
        lower.contains("beatport.com") -> "Beatport"
        lower.contains("audiomack.com") -> "Audiomack"
        lower.contains("idagio.com") -> "Idagio"
        lower.contains("anghami.com") -> "Anghami"
        lower.contains("shazam.com") -> "Shazam"
        lower.contains("song.link") || lower.contains("album.link") || lower.contains("odesli.co") ||
        lower.contains("pods.link") || lower.contains("artist.link") || lower.contains("lnk.to") ||
        lower.contains("ffm.to") || lower.contains("orcd.co") || lower.contains("bfan.link") ||
        lower.contains("hyperfollow.com") -> universalLabel
        else -> unknownLabel
    }
}

fun isSupportedMusicUrl(text: String): Boolean {
    val clean = UrlUtils.extractCleanUrl(text) ?: text.trim()
    if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
        return false
    }
    if (UrlUtils.isSongFlipUrl(clean)) {
        return false
    }
    val lower = clean.lowercase()
    return lower.contains("spotify.com") ||
           lower.contains("spotify.link") ||
           lower.contains("spotify.app.link") ||
           lower.contains("spoti.fi") ||
           lower.contains("music.apple.com") ||
           lower.contains("apple.co/") ||
           lower.contains("://apple.co") ||
           lower.contains("itun.es") ||
           lower.contains("music.youtube.com") ||
           lower.contains("youtube.com/watch") ||
           lower.contains("youtu.be/") ||
           lower.contains("deezer.com") ||
           lower.contains("deezer.page.link") ||
           lower.contains("link.deezer.com") ||
           lower.contains("tidal.com") ||
           lower.contains("tidal.link") ||
           lower.contains("amazon.") ||
           lower.contains("amzn.to") ||
           lower.contains("amzn.eu") ||
           lower.contains("amzn.asia") ||
           lower.contains("a.co/") ||
           lower.contains("://a.co") ||
           lower.contains("soundcloud.com") ||
           lower.contains("on.soundcloud.com") ||
           lower.contains("bandcamp.com") ||
           lower.contains("qobuz.com") ||
           lower.contains("beatport.com") ||
           lower.contains("audiomack.com") ||
           lower.contains("idagio.com") ||
           lower.contains("anghami.com") ||
           lower.contains("shazam.com") ||
           lower.contains("song.link") ||
           lower.contains("album.link") ||
           lower.contains("odesli.co") ||
           lower.contains("pods.link") ||
           lower.contains("artist.link") ||
           lower.contains("lnk.to") ||
           lower.contains("ffm.to") ||
           lower.contains("orcd.co") ||
           lower.contains("bfan.link") ||
           lower.contains("hyperfollow.com")
}
