package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DnsCheckResult
import com.example.model.IpInfo
import com.example.model.PingResult
import com.example.model.SpeedTestPhase
import com.example.model.SpeedTestState
import com.example.model.WifiInfoState
import com.example.ui.components.MonoText
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalStatusColors
import com.example.utils.SystemHelpers
import java.util.Locale
import kotlin.math.max

enum class ToolRoute {
    HUB,
    SPEED_TEST,
    PING,
    IP_WIFI,
    DNS_CHECKER,
    PASSWORD,
    CONVERTER
}

@Composable
fun ToolsScreen(
    activeTool: ToolRoute,
    onSelectTool: (ToolRoute) -> Unit,
    speedTestState: SpeedTestState,
    onStartSpeedTest: () -> Unit,
    onStopSpeedTest: () -> Unit,
    pingResult: PingResult?,
    isPinging: Boolean,
    onRunPing: (String) -> Unit,
    ipInfo: IpInfo,
    wifiInfo: WifiInfoState,
    onRefreshIpWifi: () -> Unit,
    dnsCheckResults: List<DnsCheckResult>,
    isCheckingDns: Boolean,
    onCheckSystemDns: (String) -> Unit,
    onCheckAllDns: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current

    if (activeTool != ToolRoute.HUB) {
        BackHandler { onSelectTool(ToolRoute.HUB) }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            if (activeTool != ToolRoute.HUB) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onSelectTool(ToolRoute.HUB) },
                        modifier = Modifier.testTag("tool_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.back,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = when (activeTool) {
                            ToolRoute.SPEED_TEST -> strings.toolSpeedTest
                            ToolRoute.PING -> strings.toolPing
                            ToolRoute.IP_WIFI -> strings.toolIpWifi
                            ToolRoute.DNS_CHECKER -> strings.toolDnsChecker
                            ToolRoute.PASSWORD -> strings.toolPassword
                            ToolRoute.CONVERTER -> strings.toolConverter
                            ToolRoute.HUB -> strings.toolsTitle
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            when (activeTool) {
                ToolRoute.HUB -> ToolsHubList(onSelectTool = onSelectTool)
                ToolRoute.SPEED_TEST -> SpeedTestToolView(
                    state = speedTestState,
                    onStart = onStartSpeedTest,
                    onStop = onStopSpeedTest
                )
                ToolRoute.PING -> PingToolView(
                    result = pingResult,
                    isRunning = isPinging,
                    onRun = onRunPing
                )
                ToolRoute.IP_WIFI -> IpWifiToolView(
                    ipInfo = ipInfo,
                    wifiInfo = wifiInfo,
                    onRefresh = onRefreshIpWifi
                )
                ToolRoute.DNS_CHECKER -> DnsCheckerToolView(
                    results = dnsCheckResults,
                    isRunning = isCheckingDns,
                    onCheckSystem = onCheckSystemDns,
                    onCheckAll = onCheckAllDns
                )
                ToolRoute.PASSWORD -> PasswordGeneratorView()
                ToolRoute.CONVERTER -> DataConverterView()
            }
        }
    }
}

@Composable
private fun ToolsHubList(onSelectTool: (ToolRoute) -> Unit) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current

    val items = listOf(
        Triple(ToolRoute.SPEED_TEST, Icons.Rounded.Speed, MaterialTheme.colorScheme.primary) to (strings.toolSpeedTest to strings.toolSpeedTestDesc),
        Triple(ToolRoute.PING, Icons.Rounded.NetworkCheck, statusColors.success) to (strings.toolPing to strings.toolPingDesc),
        Triple(ToolRoute.IP_WIFI, Icons.Rounded.Language, MaterialTheme.colorScheme.secondary) to (strings.toolIpWifi to strings.toolIpWifiDesc),
        Triple(ToolRoute.DNS_CHECKER, Icons.Rounded.Dns, statusColors.warning) to (strings.toolDnsChecker to strings.toolDnsCheckerDesc),
        Triple(ToolRoute.PASSWORD, Icons.Rounded.Password, MaterialTheme.colorScheme.primary) to (strings.toolPassword to strings.toolPasswordDesc),
        Triple(ToolRoute.CONVERTER, Icons.Rounded.DataUsage, statusColors.success) to (strings.toolConverter to strings.toolConverterDesc)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.forEach { (meta, copy) ->
            val (route, icon, accent) = meta
            val (title, desc) = copy
            item(key = route.name) {
                ToolHubRow(
                    title = title,
                    subtitle = desc,
                    icon = icon,
                    accent = accent,
                    onClick = { onSelectTool(route) },
                    testTag = "tools_item_${route.name.lowercase()}"
                )
            }
        }
    }
}

@Composable
private fun ToolHubRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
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
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SpeedTestToolView(
    state: SpeedTestState,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current
    val context = LocalContext.current

    val normalizedTarget = (state.currentSpeedMbps / 150.0).toFloat().coerceIn(0f, 1f)
    val animatedSweep by animateFloatAsState(
        targetValue = normalizedTarget,
        animationSpec = tween(durationMillis = 350),
        label = "gaugeSweep"
    )
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val uploadColor = statusColors.success

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier.size(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 18.dp.toPx()
                            val inset = strokeWidth / 2f + 6.dp.toPx()
                            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                            drawArc(
                                color = trackColor,
                                startAngle = 140f,
                                sweepAngle = 260f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.sweepGradient(
                                    colors = if (state.phase == SpeedTestPhase.UPLOAD) {
                                        listOf(uploadColor.copy(alpha = 0.7f), uploadColor)
                                    } else {
                                        listOf(primaryColor.copy(alpha = 0.65f), primaryColor)
                                    }
                                ),
                                startAngle = 140f,
                                sweepAngle = 260f * animatedSweep,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            MonoText(
                                text = String.format(Locale.US, "%.1f", state.currentSpeedMbps),
                                style = MaterialTheme.typography.displayLarge.copy(fontSize = 38.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Mbps",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = when (state.phase) {
                                    SpeedTestPhase.PING -> strings.speedPhasePing
                                    SpeedTestPhase.DOWNLOAD -> strings.speedPhaseDownload
                                    SpeedTestPhase.UPLOAD -> strings.speedPhaseUpload
                                    SpeedTestPhase.DONE -> strings.speedPhaseDone
                                    SpeedTestPhase.ERROR -> strings.speedError
                                    SpeedTestPhase.IDLE -> ""
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.phase == SpeedTestPhase.ERROR) statusColors.error
                                else MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (state.isRunning) {
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricBox(
                            label = strings.speedPing,
                            value = state.pingMs?.let { "$it ms" } ?: "—",
                            accent = statusColors.warning,
                            modifier = Modifier.weight(1f)
                        )
                        MetricBox(
                            label = strings.speedDownload,
                            value = state.downloadMbps?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        MetricBox(
                            label = strings.speedUpload,
                            value = state.uploadMbps?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                            accent = statusColors.success,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { if (state.isRunning) onStop() else onStart() },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("speed_test_action_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isRunning) statusColors.error else MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = if (state.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.isRunning) strings.stop else strings.speedStartBtn)
                        }

                        if (state.downloadMbps != null && !state.isRunning) {
                            OutlinedButton(
                                onClick = {
                                    val shareBody = "NetTools Speed Test\n" +
                                        "Ping: ${state.pingMs ?: "—"} ms\n" +
                                        "Download: ${String.format(Locale.US, "%.2f", state.downloadMbps)} Mbps\n" +
                                        "Upload: ${state.uploadMbps?.let { String.format(Locale.US, "%.2f", it) } ?: "—"} Mbps"
                                    SystemHelpers.shareText(context, "NetTools Speed Test", shareBody)
                                },
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("speed_test_share_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = strings.share)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PingToolView(
    result: PingResult?,
    isRunning: Boolean,
    onRun: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current
    val context = LocalContext.current
    var host by remember { mutableStateOf("1.1.1.1") }
    val presets = listOf("1.1.1.1", "8.8.8.8", "9.9.9.9", "google.com")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text(strings.pingHostHint) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ping_host_input")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { preset ->
                            FilterChip(
                                selected = host == preset,
                                onClick = { host = preset },
                                label = { MonoText(preset, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Button(
                        onClick = { onRun(host) },
                        enabled = !isRunning && host.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ping_run_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.loading)
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.pingRunBtn)
                        }
                    }
                }
            }
        }

        if (result != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MonoText(
                                text = result.host,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            IconButton(
                                onClick = {
                                    val txt = "NetTools Ping (${result.host})\n" +
                                        "Min: ${result.minMs ?: "—"} ms\n" +
                                        "Avg: ${result.avgMs ?: "—"} ms\n" +
                                        "Max: ${result.maxMs ?: "—"} ms\n" +
                                        "Jitter: ${result.jitterMs ?: "—"} ms\n" +
                                        "Loss: ${result.packetLossPercent}%"
                                    SystemHelpers.shareText(context, "NetTools Ping", txt)
                                }
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = strings.share)
                            }
                        }

                        if (result.samplesMs.isEmpty()) {
                            Text(
                                text = strings.pingFailedHost,
                                style = MaterialTheme.typography.bodyMedium,
                                color = statusColors.error
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetricBox(strings.pingMin, "${result.minMs} ms", statusColors.success, Modifier.weight(1f))
                                MetricBox(strings.pingAvg, "${result.avgMs} ms", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                                MetricBox(strings.pingMax, "${result.maxMs} ms", statusColors.warning, Modifier.weight(1f))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetricBox(strings.pingJitter, "${result.jitterMs ?: 0} ms", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                                MetricBox(
                                    strings.pingLoss,
                                    "${result.packetLossPercent}%",
                                    if (result.packetLossPercent > 0) statusColors.error else statusColors.success,
                                    Modifier.weight(1f)
                                )
                            }

                            Text(
                                text = strings.pingSamplesTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val maxVal = max(result.samplesMs.maxOrNull() ?: 1L, 1L).toFloat()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(92.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                result.samplesMs.forEach { sample ->
                                    val ratio = (sample.toFloat() / maxVal).coerceIn(0.18f, 1f)
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom
                                    ) {
                                        MonoText(
                                            text = "$sample",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height((60 * ratio).dp)
                                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                                .background(MaterialTheme.colorScheme.primary)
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

@Composable
private fun IpWifiToolView(
    ipInfo: IpInfo,
    wifiInfo: WifiInfoState,
    onRefresh: () -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !ipInfo.isLoading,
                    modifier = Modifier.testTag("ip_refresh_button")
                ) {
                    if (ipInfo.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.refresh)
                }
            }
        }

        // Public IPv4 & IPv6
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(strings.ipLookupTitle, style = MaterialTheme.typography.titleMedium)

                    CopyableInfoRow(
                        label = strings.publicIpv4,
                        value = when {
                            ipInfo.isLoading -> "..."
                            ipInfo.publicIpv4 != null -> ipInfo.publicIpv4
                            else -> strings.unavailable
                        },
                        canCopy = ipInfo.publicIpv4 != null,
                        onCopy = {
                            ipInfo.publicIpv4?.let {
                                SystemHelpers.copyToClipboard(context, "IPv4", it, strings.copied)
                            }
                        }
                    )

                    CopyableInfoRow(
                        label = strings.publicIpv6,
                        value = when {
                            ipInfo.isLoading -> "..."
                            ipInfo.publicIpv6 != null -> ipInfo.publicIpv6
                            else -> strings.ipv6NotSupported
                        },
                        canCopy = ipInfo.publicIpv6 != null,
                        onCopy = {
                            ipInfo.publicIpv6?.let {
                                SystemHelpers.copyToClipboard(context, "IPv6", it, strings.copied)
                            }
                        }
                    )
                }
            }
        }

        // Wi-Fi Info
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (wifiInfo.isWifiConnected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = if (wifiInfo.isWifiConnected) statusColors.success else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(strings.wifiInfoTitle, style = MaterialTheme.typography.titleMedium)
                    }

                    if (!wifiInfo.isWifiConnected) {
                        Text(
                            text = strings.wifiNotConnected,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        SimpleInfoRow(
                            label = strings.wifiSsid,
                            value = wifiInfo.ssid ?: strings.wifiSsidRedacted
                        )
                        SimpleInfoRow(
                            label = strings.wifiLinkSpeed,
                            value = wifiInfo.linkSpeedMbps?.let { "$it Mbps" } ?: strings.unavailable
                        )
                        SimpleInfoRow(
                            label = strings.wifiFrequency,
                            value = wifiInfo.frequencyMhz?.let { "$it MHz" } ?: strings.unavailable
                        )
                        SimpleInfoRow(
                            label = strings.wifiSignal,
                            value = wifiInfo.rssiDbm?.let { "$it dBm (${wifiInfo.signalLevel + 1}/5)" } ?: strings.unavailable
                        )
                        CopyableInfoRow(
                            label = "IPv4 (LAN)",
                            value = wifiInfo.localIpv4 ?: strings.unavailable,
                            canCopy = wifiInfo.localIpv4 != null,
                            onCopy = {
                                wifiInfo.localIpv4?.let {
                                    SystemHelpers.copyToClipboard(context, "LAN IP", it, strings.copied)
                                }
                            }
                        )
                        CopyableInfoRow(
                            label = strings.wifiGateway,
                            value = wifiInfo.gatewayIpv4 ?: strings.unavailable,
                            canCopy = wifiInfo.gatewayIpv4 != null,
                            onCopy = {
                                wifiInfo.gatewayIpv4?.let {
                                    SystemHelpers.copyToClipboard(context, "Gateway", it, strings.copied)
                                }
                            }
                        )
                    }

                    if (wifiInfo.dnsServers.isNotEmpty()) {
                        SimpleInfoRow(
                            label = strings.wifiSystemDns,
                            value = wifiInfo.dnsServers.joinToString(", "),
                            mono = true
                        )
                    }
                }
            }
        }

        // Local Interfaces
        if (ipInfo.localAddresses.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(strings.localInterfacesTitle, style = MaterialTheme.typography.titleMedium)
                        ipInfo.localAddresses.forEach { entry ->
                            CopyableInfoRow(
                                label = "${entry.interfaceName} (${if (entry.isIpv6) "IPv6" else "IPv4"})",
                                value = entry.address,
                                canCopy = true,
                                onCopy = {
                                    SystemHelpers.copyToClipboard(context, entry.interfaceName, entry.address, strings.copied)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            MonoText(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
private fun SimpleInfoRow(
    label: String,
    value: String,
    mono: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (mono) {
            MonoText(text = value, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CopyableInfoRow(
    label: String,
    value: String,
    canCopy: Boolean,
    onCopy: () -> Unit
) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MonoText(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 2
            )
        }
        if (canCopy) {
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = strings.copy,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
