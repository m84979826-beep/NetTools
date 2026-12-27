package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionStatus
import com.example.model.DnsCatalog
import com.example.model.IpInfo
import com.example.model.NetworkTransport
import com.example.model.VpnState
import com.example.model.WifiInfoState
import com.example.ui.components.DeveloperContactButton
import com.example.ui.components.MonoText
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalStatusColors
import com.example.utils.SystemHelpers

@Composable
fun HomeScreen(
    connectionStatus: ConnectionStatus,
    vpnState: VpnState,
    ipInfo: IpInfo,
    wifiInfo: WifiInfoState,
    onRefreshNetwork: () -> Unit,
    onNavigateToDns: () -> Unit,
    onOpenTool: (ToolRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current
    val context = LocalContext.current

    val connected = connectionStatus as? ConnectionStatus.Connected
    val transportLabel = when (connected?.transport) {
        NetworkTransport.WIFI -> strings.transportWifi
        NetworkTransport.CELLULAR -> strings.transportCellular
        NetworkTransport.ETHERNET -> strings.transportEthernet
        else -> strings.transportOther
    }
    val transportIcon = when (connected?.transport) {
        NetworkTransport.WIFI -> Icons.Rounded.Wifi
        NetworkTransport.CELLULAR -> Icons.Rounded.CellTower
        NetworkTransport.ETHERNET -> Icons.Rounded.SettingsEthernet
        else -> Icons.Rounded.Public
    }

    val activeDnsProvider = when (vpnState) {
        is VpnState.Connected -> DnsCatalog.findById(vpnState.providerId)
        else -> null
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Live Network Status Card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    )
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                StatusPill(
                                    label = strings.statusConnected,
                                    color = statusColors.success,
                                    containerColor = statusColors.successContainer,
                                    pulsing = true
                                )
                                IconButton(
                                    onClick = onRefreshNetwork,
                                    modifier = Modifier.testTag("home_refresh_network_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = strings.refresh,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = transportIcon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = transportLabel,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val probeText = connected?.latencyMs?.let { "${strings.probeLatency}: $it ms" }
                                        ?: strings.networkMonitorTitle
                                    Text(
                                        text = probeText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // IP & DNS Snapshot Strip
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = ipInfo.publicIpv4 != null) {
                                            ipInfo.publicIpv4?.let { ip ->
                                                SystemHelpers.copyToClipboard(
                                                    context,
                                                    "Public IPv4",
                                                    ip,
                                                    strings.copied
                                                )
                                            }
                                        },
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = strings.publicIpv4,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (ipInfo.publicIpv4 != null) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ContentCopy,
                                                    contentDescription = strings.copy,
                                                    modifier = Modifier.size(12.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        MonoText(
                                            text = when {
                                                ipInfo.isLoading -> "..."
                                                ipInfo.publicIpv4 != null -> ipInfo.publicIpv4
                                                else -> strings.unavailable
                                            },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onNavigateToDns() },
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (activeDnsProvider != null) statusColors.success.copy(alpha = 0.5f)
                                        else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = strings.activeDnsLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = activeDnsProvider?.name ?: strings.dnsInactive,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (activeDnsProvider != null) statusColors.success
                                            else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Prominent Developer Contact Button (Rubika)
            item {
                DeveloperContactButton()
            }

            // Active DNS Shield Quick Action
            item {
                Card(
                    onClick = onNavigateToDns,
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(
                        1.dp,
                        if (activeDnsProvider != null) statusColors.success.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_dns_shortcut_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (activeDnsProvider != null) statusColors.successContainer
                                    else MaterialTheme.colorScheme.primaryContainer
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (activeDnsProvider != null) statusColors.success
                                else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeDnsProvider != null) strings.dnsShieldActive else strings.dnsShieldInactive,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (activeDnsProvider != null) {
                                    "${activeDnsProvider.name} (${activeDnsProvider.primaryIpv4})"
                                } else {
                                    strings.dnsTitle
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Quick Tools Section
            item {
                Text(
                    text = strings.quickTools,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickToolTile(
                            title = strings.toolSpeedTest,
                            subtitle = strings.speedDownload,
                            icon = Icons.Rounded.Speed,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { onOpenTool(ToolRoute.SPEED_TEST) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_tool_speed")
                        )
                        QuickToolTile(
                            title = strings.toolPing,
                            subtitle = strings.pingJitter,
                            icon = Icons.Rounded.NetworkCheck,
                            accent = statusColors.success,
                            onClick = { onOpenTool(ToolRoute.PING) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_tool_ping")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickToolTile(
                            title = strings.toolIpWifi,
                            subtitle = "IPv4 / IPv6",
                            icon = Icons.Rounded.Language,
                            accent = MaterialTheme.colorScheme.secondary,
                            onClick = { onOpenTool(ToolRoute.IP_WIFI) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_tool_ip")
                        )
                        QuickToolTile(
                            title = strings.toolDnsChecker,
                            subtitle = "UDP / 53",
                            icon = Icons.Rounded.Dns,
                            accent = statusColors.warning,
                            onClick = { onOpenTool(ToolRoute.DNS_CHECKER) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_tool_dns_check")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickToolTile(
                            title = strings.toolPassword,
                            subtitle = "SecureRandom",
                            icon = Icons.Rounded.Password,
                            accent = MaterialTheme.colorScheme.primary,
                            onClick = { onOpenTool(ToolRoute.PASSWORD) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_tool_password")
                        )
                        QuickToolTile(
                            title = strings.wifiInfoTitle,
                            subtitle = wifiInfo.linkSpeedMbps?.let { "$it Mbps" } ?: strings.networkMonitorTitle,
                            icon = Icons.Rounded.Router,
                            accent = statusColors.success,
                            onClick = { onOpenTool(ToolRoute.IP_WIFI) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_tool_wifi")
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(4.dp)) }
        }
    }
}

@Composable
private fun QuickToolTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
