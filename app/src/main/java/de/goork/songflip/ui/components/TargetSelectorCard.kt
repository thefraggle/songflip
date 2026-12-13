package de.goork.songflip.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.goork.songflip.R
import de.goork.songflip.data.PackageUtils
import de.goork.songflip.ui.ServiceInfo
import de.goork.songflip.ui.theme.*

data class TargetServicePartition(
    val visible: List<ServiceInfo>,
    val hiddenCount: Int
)

fun partitionTargetServices(
    services: List<ServiceInfo>,
    installedKeys: Set<String>,
    selectedKey: String,
    isExpanded: Boolean,
    minCollapsedCount: Int = 4
): TargetServicePartition {
    val prioritized = services.sortedByDescending { installedKeys.contains(it.key) }
    if (isExpanded || prioritized.size <= minCollapsedCount) {
        return TargetServicePartition(visible = prioritized, hiddenCount = 0)
    }

    val visibleList = mutableListOf<ServiceInfo>()
    val seenKeys = mutableSetOf<String>()

    fun addService(service: ServiceInfo) {
        if (seenKeys.add(service.key)) {
            visibleList.add(service)
        }
    }

    // 1. Always show all installed apps
    prioritized.filter { installedKeys.contains(it.key) }.forEach(::addService)

    // 2. Always keep the currently selected service visible
    prioritized.firstOrNull { it.key == selectedKey }?.let(::addService)

    // 3. Fill up to minCollapsedCount with remaining top services
    for (service in prioritized) {
        if (visibleList.size >= minCollapsedCount) break
        addService(service)
    }

    val hiddenCount = (prioritized.size - visibleList.size).coerceAtLeast(0)
    return TargetServicePartition(visible = visibleList, hiddenCount = hiddenCount)
}

@Composable
fun TargetSelectorCard(
    targetServices: List<ServiceInfo>,
    selectedTargetKey: String,
    onTargetSelected: (String) -> Unit,
    onOpenPlayerPicker: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val settingsRepository = remember { de.goork.songflip.data.SettingsRepository(context) }
    var isExpanded by rememberSaveable { mutableStateOf(false) }

    val installedKeys = remember(context, targetServices) {
        targetServices.filter { PackageUtils.isAppInstalled(context, it.key) }.map { it.key }.toSet()
    }
    val partition = remember(targetServices, installedKeys, selectedTargetKey, isExpanded) {
        partitionTargetServices(
            services = targetServices,
            installedKeys = installedKeys,
            selectedKey = selectedTargetKey,
            isExpanded = isExpanded,
            minCollapsedCount = 4
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.target_service_label),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = stringResource(R.string.target_service_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        partition.visible.forEach { service ->
            val isSelected = selectedTargetKey == service.key
            val isInstalled = installedKeys.contains(service.key)

            val backgroundColor = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surface
            }
            val borderColor = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
            val borderWidth = if (isSelected) 1.5.dp else 1.dp

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(backgroundColor)
                    .border(borderWidth, borderColor, RoundedCornerShape(14.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTargetSelected(service.key)
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        painter = painterResource(service.iconResId),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(service.nameResId),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isInstalled) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.status_installed),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Language,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.status_browser),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (onOpenPlayerPicker != null) {
                                val players = remember(context, service.key) {
                                    PackageUtils.getInstalledPlayersForPlatform(context, service.key)
                                }
                                if (players.size > 1) {
                                    val preferredPkg = settingsRepository.getPreferredPlayerPackage(service.key)
                                    val currentLabel = if (preferredPkg == null) {
                                        stringResource(R.string.settings_preferred_player_auto)
                                    } else {
                                        players.find { it.packageName == preferredPkg }?.appName
                                            ?: stringResource(R.string.settings_preferred_player_auto)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                        modifier = Modifier.clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onOpenPlayerPicker(service.key)
                                        }
                                    ) {
                                        Text(
                                            text = stringResource(R.string.target_player_chip, currentLabel) + " ▾",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isSelected) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        if (partition.hiddenCount > 0 || isExpanded) {
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    isExpanded = !isExpanded
                },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (isExpanded) {
                            stringResource(R.string.action_more_options)
                        } else {
                            "${stringResource(R.string.action_more_options)} (+${partition.hiddenCount})"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (selectedTargetKey == "soundcloud") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BrandSoundCloud.copy(alpha = 0.10f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.soundcloud_target_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}
