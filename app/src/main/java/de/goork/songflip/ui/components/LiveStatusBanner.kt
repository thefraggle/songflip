package de.goork.songflip.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.goork.songflip.R
import de.goork.songflip.data.DomainStatusInfo
import de.goork.songflip.ui.theme.*

data class HomeStatusDisplay(
    val showLiveStatusBanner: Boolean,
    val showSetupCard: Boolean,
    val showDomainCountInLiveBanner: Boolean
)

fun resolveHomeStatusDisplay(
    isCurrentlyPaused: Boolean,
    enabledHosts: Int?,
    linksActive: Boolean?,
    blockedCount: Int
): HomeStatusDisplay {
    val isConfigured = enabledHosts?.let { it > 0 } ?: (linksActive == true)
    if (!isCurrentlyPaused && !isConfigured) {
        return HomeStatusDisplay(
            showLiveStatusBanner = false,
            showSetupCard = true,
            showDomainCountInLiveBanner = false
        )
    }
    val hasConflicts = blockedCount > 0
    return HomeStatusDisplay(
        showLiveStatusBanner = true,
        showSetupCard = isCurrentlyPaused || !isConfigured || hasConflicts,
        showDomainCountInLiveBanner = !isCurrentlyPaused && isConfigured && !hasConflicts
    )
}

@Composable
fun LiveStatusBanner(
    isCurrentlyPaused: Boolean,
    pausedUntilTimestamp: Long,
    isSetupRequired: Boolean = false,
    domainStatus: DomainStatusInfo? = null,
    onResumeClick: () -> Unit,
    onPauseClick: () -> Unit,
    onSetupClick: () -> Unit = {},
    onManageDomainsClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val activeColor = if (isDarkTheme) StateActiveGreen else StateActiveGreenLight
    val pausedColor = if (isDarkTheme) StatePausedAmber else StatePausedAmberLight
    val setupColor = if (isDarkTheme) StateSetupCyan else StateSetupCyanLight

    val (bannerBgColor, bannerBorderColor) = when {
        isCurrentlyPaused -> pausedColor.copy(alpha = 0.12f) to pausedColor.copy(alpha = 0.4f)
        isSetupRequired -> setupColor.copy(alpha = 0.12f) to setupColor.copy(alpha = 0.4f)
        else -> activeColor.copy(alpha = 0.12f) to activeColor.copy(alpha = 0.4f)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bannerBgColor),
        border = BorderStroke(1.dp, bannerBorderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val statusRowModifier = if (!isCurrentlyPaused && !isSetupRequired && onManageDomainsClick != null) {
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onManageDomainsClick()
                    }
                    .padding(end = 8.dp)
            } else {
                Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = statusRowModifier
            ) {
                when {
                    isCurrentlyPaused -> {
                        Icon(
                            imageVector = Icons.Outlined.PauseCircle,
                            contentDescription = null,
                            tint = pausedColor,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.status_paused),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = pausedColor
                            )
                            if (pausedUntilTimestamp > 0L) {
                                val timeStr = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(pausedUntilTimestamp))
                                Text(
                                    text = stringResource(R.string.status_paused_until, timeStr),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    isSetupRequired -> {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = setupColor,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = stringResource(R.string.status_setup_required),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = setupColor
                        )
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(activeColor)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.status_active),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = activeColor
                            )
                            if (domainStatus != null && domainStatus.enabledHosts > 0) {
                                val subtitle = if (domainStatus.isFullyEnabled) {
                                    stringResource(R.string.status_all_active, domainStatus.totalHosts)
                                } else {
                                    stringResource(R.string.status_partial_active, domainStatus.enabledHosts, domainStatus.totalHosts)
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            when {
                isCurrentlyPaused -> {
                    FilledTonalButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onResumeClick()
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_resume), style = MaterialTheme.typography.labelMedium)
                    }
                }
                isSetupRequired -> {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSetupClick()
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = setupColor,
                            contentColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.btn_setup),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
                else -> {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPauseClick()
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PauseCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_pause), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
