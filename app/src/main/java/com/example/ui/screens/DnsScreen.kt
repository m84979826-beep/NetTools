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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DnsProviderMetaEntity
import com.example.model.DnsCatalog
import com.example.model.DnsProvider
import com.example.model.VpnState
import com.example.ui.components.MonoText
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalStatusColors

private enum class DnsFilter {
    ALL, FAVORITES, RECENT
}

@Composable
fun DnsScreen(
    vpnState: VpnState,
    selectedProviderId: String,
    dnsMetaMap: Map<String, DnsProviderMetaEntity>,
    dnsLatencies: Map<String, Long>,
    isBenchmarking: Boolean,
    isActionBusy: Boolean,
    isRewardedLoaded: Boolean,
    isRewardedLoading: Boolean,
    onSelectProvider: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onActivateProviderWithAd: (DnsProvider) -> Unit,
    onStopVpn: () -> Unit,
    onBenchmarkAll: () -> Unit,
    onPreloadAd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current
    var filter by remember { mutableStateOf(DnsFilter.ALL) }

    val activeProviderId = (vpnState as? VpnState.Connected)?.providerId
    val activeProvider = DnsCatalog.findById(activeProviderId)
    val selectedProvider = DnsCatalog.findById(selectedProviderId) ?: DnsCatalog.providers.first()
    val isSameAsActive = activeProviderId == selectedProvider.id

    val displayedProviders = remember(filter, dnsMetaMap) {
        when (filter) {
            DnsFilter.ALL -> DnsCatalog.providers
            DnsFilter.FAVORITES -> DnsCatalog.providers.filter { dnsMetaMap[it.id]?.isFavorite == true }
            DnsFilter.RECENT -> DnsCatalog.providers
                .filter { (dnsMetaMap[it.id]?.lastUsedAtMillis ?: 0L) > 0L }
                .sortedByDescending { dnsMetaMap[it.id]?.lastUsedAtMillis ?: 0L }
        }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Active DNS Shield Status & Primary Rewarded-Ad Action Card
            item {
                val shieldColor = when (vpnState) {
                    is VpnState.Connected -> statusColors.success
                    is VpnState.Connecting -> statusColors.warning
                    is VpnState.Error -> statusColors.error
                    VpnState.Disconnected -> MaterialTheme.colorScheme.primary
                }
                val shieldBg = when (vpnState) {
                    is VpnState.Connected -> statusColors.successContainer
                    is VpnState.Connecting -> statusColors.warningContainer
                    is VpnState.Error -> statusColors.errorContainer
                    VpnState.Disconnected -> MaterialTheme.colorScheme.primaryContainer
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, shieldColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        shieldBg.copy(alpha = 0.55f),
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    )
                                )
                            )
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(shieldColor.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = shieldColor,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when (vpnState) {
                                        is VpnState.Connected -> strings.dnsShieldActive
                                        is VpnState.Connecting -> strings.dnsConnecting
                                        is VpnState.Error -> if (strings.isPersian) vpnState.messageFa else vpnState.messageEn
                                        VpnState.Disconnected -> strings.dnsShieldInactive
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                if (vpnState is VpnState.Connected && activeProvider != null) {
                                    Text(
                                        text = "${activeProvider.name} • ${strings.dnsQueriesForwarded}: ${vpnState.queriesForwarded}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = shieldColor
                                    )
                                } else {
                                    Text(
                                        text = "${strings.dnsSelectedBadge}: ${selectedProvider.name} (${selectedProvider.primaryIpv4})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Rewarded Ad Notice Pill
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VideoLibrary,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = strings.dnsRewardNotice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Action Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (activeProviderId != null && isSameAsActive) {
                                Button(
                                    onClick = onStopVpn,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("dns_stop_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = statusColors.error,
                                        contentColor = Color.White
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PowerSettingsNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.dnsDeactivate, style = MaterialTheme.typography.labelLarge)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        if (!isRewardedLoaded && !isRewardedLoading) {
                                            onPreloadAd()
                                        }
                                        onActivateProviderWithAd(selectedProvider)
                                    },
                                    enabled = !isActionBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("dns_activate_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    if (isActionBusy || (isRewardedLoading && !isRewardedLoaded)) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (isActionBusy) strings.loading else strings.dnsAdLoadingBtn,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (activeProviderId != null) strings.dnsSwitch else strings.dnsActivate,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }

                                if (activeProviderId != null) {
                                    OutlinedButton(
                                        onClick = onStopVpn,
                                        modifier = Modifier
                                            .height(50.dp)
                                            .testTag("dns_secondary_stop_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, statusColors.error.copy(alpha = 0.6f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PowerSettingsNew,
                                            contentDescription = strings.dnsDeactivate,
                                            tint = statusColors.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Scope disclosure
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(14.dp)
                            )
                            Text(
                                text = strings.dnsVpnScopeNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Filter Chips + Benchmark Button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = filter == DnsFilter.ALL,
                            onClick = { filter = DnsFilter.ALL },
                            label = { Text(strings.dnsFilterAll, maxLines = 1) },
                            modifier = Modifier.testTag("dns_filter_all")
                        )
                        FilterChip(
                            selected = filter == DnsFilter.FAVORITES,
                            onClick = { filter = DnsFilter.FAVORITES },
                            label = { Text(strings.dnsFilterFavorites, maxLines = 1) },
                            modifier = Modifier.testTag("dns_filter_favorites")
                        )
                        FilterChip(
                            selected = filter == DnsFilter.RECENT,
                            onClick = { filter = DnsFilter.RECENT },
                            label = { Text(strings.dnsFilterRecent, maxLines = 1) },
                            modifier = Modifier.testTag("dns_filter_recent")
                        )
                    }

                    IconButton(
                        onClick = onBenchmarkAll,
                        enabled = !isBenchmarking,
                        modifier = Modifier.testTag("dns_benchmark_button")
                    ) {
                        if (isBenchmarking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = strings.dnsTestSpeeds,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Empty State for Favorites / Recent
            if (displayedProviders.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (filter == DnsFilter.FAVORITES) Icons.Outlined.StarBorder else Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = if (filter == DnsFilter.FAVORITES) strings.dnsNoFavorites else strings.dnsNoRecent,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(displayedProviders, key = { it.id }) { provider ->
                    val meta = dnsMetaMap[provider.id]
                    val isFav = meta?.isFavorite == true
                    val latencyMs = dnsLatencies[provider.id] ?: meta?.lastLatencyMs?.takeIf { it > 0 }
                    val isSelected = selectedProvider.id == provider.id
                    val isActive = activeProviderId == provider.id

                    DnsProviderCard(
                        provider = provider,
                        latencyMs = latencyMs,
                        isFavorite = isFav,
                        isSelected = isSelected,
                        isActive = isActive,
                        onSelect = { onSelectProvider(provider.id) },
                        onToggleFavorite = { onToggleFavorite(provider.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(6.dp)) }
        }
    }
}

@Composable
private fun DnsProviderCard(
    provider: DnsProvider,
    latencyMs: Long?,
    isFavorite: Boolean,
    isSelected: Boolean,
    isActive: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current

    val borderColor = when {
        isActive -> statusColors.success
        isSelected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val latencyColor = when {
        latencyMs == null -> MaterialTheme.colorScheme.onSurfaceVariant
        latencyMs < 0 -> statusColors.error
        latencyMs < 80 -> statusColors.success
        latencyMs < 180 -> statusColors.warning
        else -> statusColors.error
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onSelect() }
            .testTag("dns_provider_${provider.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected || isActive) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = BorderStroke(if (isSelected || isActive) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isActive || isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (isActive) statusColors.success else if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = provider.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isActive) {
                            StatusPill(
                                label = strings.dnsActiveBadge,
                                color = statusColors.success,
                                containerColor = statusColors.successContainer,
                                pulsing = true
                            )
                        }
                    }
                    Text(
                        text = provider.description(strings.isPersian),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("dns_fav_${provider.id}")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                        contentDescription = strings.dnsFilterFavorites,
                        tint = if (isFavorite) statusColors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    MonoText(
                        text = "IPv4: ${provider.primaryIpv4}  /  ${provider.secondaryIpv4}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!provider.primaryIpv6.isNullOrBlank()) {
                        MonoText(
                            text = "IPv6: ${provider.primaryIpv6}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, latencyColor.copy(alpha = 0.35f))
                ) {
                    MonoText(
                        text = when {
                            latencyMs == null -> "—"
                            latencyMs < 0 -> strings.dnsTimeout
                            else -> "$latencyMs ms"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = latencyColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
