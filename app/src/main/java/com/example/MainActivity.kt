package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ConnectionStatus
import com.example.model.ThemeMode
import com.example.model.VpnState
import com.example.ui.NetToolsViewModel
import com.example.ui.UiMessageType
import com.example.ui.components.AdiveryBannerBar
import com.example.ui.components.ConnectionGateScreen
import com.example.ui.screens.DnsScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsSheetContent
import com.example.ui.screens.ToolRoute
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.NetToolsTheme

enum class MainTab {
    HOME,
    DNS,
    TOOLS,
    HISTORY
}

class MainActivity : ComponentActivity() {

    private val viewModel: NetToolsViewModel by viewModels {
        NetToolsViewModel.Factory((application as NetToolsApp).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val language by viewModel.language.collectAsStateWithLifecycle()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()

            NetToolsTheme(
                darkTheme = themeMode == ThemeMode.DARK,
                language = language
            ) {
                NetToolsRoot(
                    activity = this,
                    viewModel = viewModel
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetToolsRoot(
    activity: Activity,
    viewModel: NetToolsViewModel
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current

    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val selectedDnsId by viewModel.selectedDnsId.collectAsStateWithLifecycle()
    val dnsMetaMap by viewModel.dnsMetaMap.collectAsStateWithLifecycle()
    val dnsLatencies by viewModel.dnsLatencies.collectAsStateWithLifecycle()
    val isBenchmarkingDns by viewModel.isBenchmarkingDns.collectAsStateWithLifecycle()
    val isDnsActionBusy by viewModel.dnsActionBusy.collectAsStateWithLifecycle()
    val isRewardedLoaded by viewModel.isRewardedLoaded.collectAsStateWithLifecycle()
    val isRewardedLoading by viewModel.isRewardedLoading.collectAsStateWithLifecycle()
    val speedTestState by viewModel.speedTestState.collectAsStateWithLifecycle()
    val pingResult by viewModel.pingResult.collectAsStateWithLifecycle()
    val isPinging by viewModel.isPinging.collectAsStateWithLifecycle()
    val ipInfo by viewModel.ipInfo.collectAsStateWithLifecycle()
    val wifiInfo by viewModel.wifiInfo.collectAsStateWithLifecycle()
    val dnsCheckResults by viewModel.dnsCheckResults.collectAsStateWithLifecycle()
    val isCheckingDns by viewModel.isCheckingDns.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var activeTool by rememberSaveable { mutableStateOf(ToolRoute.HUB) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var pendingVpnProviderId by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Granted or denied handled gracefully; VPN still functions */ }

    val vpnPrepareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val providerId = pendingVpnProviderId
        pendingVpnProviderId = null
        if (result.resultCode == Activity.RESULT_OK && providerId != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            viewModel.startAuthorizedDnsVpn(context, providerId)
        } else {
            viewModel.onVpnPermissionDenied()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            val msg = if (strings.isPersian) event.textFa else event.textEn
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Long
            )
        }
    }

    if (currentTab != MainTab.HOME && activeTool == ToolRoute.HUB) {
        BackHandler { currentTab = MainTab.HOME }
    }

    val isConnected = connectionStatus is ConnectionStatus.Connected

    // Mandatory internet connectivity gate blocks entry when internet is unavailable or captive portal detected
    if (!isConnected) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            color = MaterialTheme.colorScheme.background
        ) {
            ConnectionGateScreen(
                status = connectionStatus,
                onRetry = { viewModel.retryConnection() }
            )
        }
        return
    }

    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                SettingsSheetContent(
                    currentLanguage = language,
                    currentTheme = themeMode,
                    onLanguageChange = { viewModel.setLanguage(it) },
                    onThemeChange = { viewModel.setThemeMode(it) }
                )
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = strings.appName,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = strings.appName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when (currentTab) {
                                    MainTab.HOME -> strings.navHome
                                    MainTab.DNS -> strings.dnsTitle
                                    MainTab.TOOLS -> strings.toolsTitle
                                    MainTab.HISTORY -> strings.historyTitle
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (vpnState is VpnState.Connected) statusColors.success
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier.testTag("open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = strings.settings,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        bottomBar = {
            // Stack NavigationBar and persistent Adivery Banner cleanly above system gesture/nav bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
            ) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets(0, 0, 0, 0)
                ) {
                    val navItems = listOf(
                        NavItemData(MainTab.HOME, strings.navHome, Icons.Rounded.Home, Icons.Outlined.Home),
                        NavItemData(MainTab.DNS, strings.navDns, Icons.Rounded.Dns, Icons.Outlined.Dns),
                        NavItemData(MainTab.TOOLS, strings.navTools, Icons.Rounded.Widgets, Icons.Outlined.Widgets),
                        NavItemData(MainTab.HISTORY, strings.navHistory, Icons.Rounded.History, Icons.Outlined.History)
                    )
                    navItems.forEach { item ->
                        val selected = currentTab == item.tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (item.tab == MainTab.TOOLS && currentTab != MainTab.TOOLS) {
                                    activeTool = ToolRoute.HUB
                                }
                                currentTab = item.tab
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = { Text(item.label, maxLines = 1) },
                            modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}")
                        )
                    }
                }

                // Permanent Adivery Banner Ad (retained outside Crossfade so it is NEVER recreated on navigation)
                AdiveryBannerBar()
            }
        }
    ) { innerPadding ->
        Crossfade(
            targetState = currentTab,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            label = "mainTabCrossfade"
        ) { tab ->
            when (tab) {
                MainTab.HOME -> HomeScreen(
                    connectionStatus = connectionStatus,
                    vpnState = vpnState,
                    ipInfo = ipInfo,
                    wifiInfo = wifiInfo,
                    onRefreshNetwork = { viewModel.refreshIpAndWifi() },
                    onNavigateToDns = { currentTab = MainTab.DNS },
                    onOpenTool = { tool ->
                        activeTool = tool
                        currentTab = MainTab.TOOLS
                    }
                )

                MainTab.DNS -> DnsScreen(
                    vpnState = vpnState,
                    selectedProviderId = selectedDnsId,
                    dnsMetaMap = dnsMetaMap,
                    dnsLatencies = dnsLatencies,
                    isBenchmarking = isBenchmarkingDns,
                    isActionBusy = isDnsActionBusy,
                    isRewardedLoaded = isRewardedLoaded,
                    isRewardedLoading = isRewardedLoading,
                    onSelectProvider = { viewModel.selectDnsProvider(it) },
                    onToggleFavorite = { viewModel.toggleFavoriteDns(it) },
                    onActivateProviderWithAd = { provider ->
                        viewModel.requestDnsActivationWithAd(activity, provider) { authorizedProviderId ->
                            val prepareIntent = VpnService.prepare(context)
                            if (prepareIntent != null) {
                                pendingVpnProviderId = authorizedProviderId
                                vpnPrepareLauncher.launch(prepareIntent)
                            } else {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (!granted) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                viewModel.startAuthorizedDnsVpn(context, authorizedProviderId)
                            }
                        }
                    },
                    onStopVpn = { viewModel.stopDnsVpn(context) },
                    onBenchmarkAll = { viewModel.benchmarkAllDnsProviders() },
                    onPreloadAd = { viewModel.preloadRewardedAd() }
                )

                MainTab.TOOLS -> ToolsScreen(
                    activeTool = activeTool,
                    onSelectTool = { activeTool = it },
                    speedTestState = speedTestState,
                    onStartSpeedTest = { viewModel.startSpeedTest() },
                    onStopSpeedTest = { viewModel.stopSpeedTest() },
                    pingResult = pingResult,
                    isPinging = isPinging,
                    onRunPing = { viewModel.runPingTest(it) },
                    ipInfo = ipInfo,
                    wifiInfo = wifiInfo,
                    onRefreshIpWifi = { viewModel.refreshIpAndWifi() },
                    dnsCheckResults = dnsCheckResults,
                    isCheckingDns = isCheckingDns,
                    onCheckSystemDns = { viewModel.checkDomainWithSystemDns(it) },
                    onCheckAllDns = { viewModel.checkDomainAcrossAllProviders(it) }
                )

                MainTab.HISTORY -> HistoryScreen(
                    history = history,
                    onDeleteItem = { viewModel.deleteHistoryItem(it) },
                    onClearAll = { viewModel.clearHistory() }
                )
            }
        }
    }
}

private data class NavItemData(
    val tab: MainTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)
