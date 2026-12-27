package com.example.ui

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.ads.RewardedAdResult
import com.example.data.DnsProviderMetaEntity
import com.example.data.TestHistoryEntity
import com.example.model.AppLanguage
import com.example.model.ConnectionStatus
import com.example.model.DnsCatalog
import com.example.model.DnsCheckResult
import com.example.model.DnsProvider
import com.example.model.IpInfo
import com.example.model.PingResult
import com.example.model.SpeedTestPhase
import com.example.model.SpeedTestState
import com.example.model.ThemeMode
import com.example.model.VpnState
import com.example.model.WifiInfoState
import com.example.vpn.DnsVpnService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

enum class UiMessageType {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

data class UiBannerMessage(
    val textFa: String,
    val textEn: String,
    val type: UiMessageType = UiMessageType.INFO
)

class NetToolsViewModel(
    private val container: AppContainer
) : ViewModel() {

    val connectionStatus: StateFlow<ConnectionStatus> = container.connectivityMonitor.status
    val vpnState: StateFlow<VpnState> = DnsVpnService.state

    val language: StateFlow<AppLanguage> = container.preferences.languageFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppLanguage.PERSIAN)

    val themeMode: StateFlow<ThemeMode> = container.preferences.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.DARK)

    val history: StateFlow<List<TestHistoryEntity>> = container.repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dnsMetaMap: StateFlow<Map<String, DnsProviderMetaEntity>> = container.repository.dnsMeta
        .map { list -> list.associateBy { it.providerId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val isRewardedLoaded: StateFlow<Boolean> = container.adiveryManager.isRewardedLoaded
    val isRewardedLoading: StateFlow<Boolean> = container.adiveryManager.isRewardedLoading

    private val _selectedDnsId = MutableStateFlow(DnsCatalog.providers.first().id)
    val selectedDnsId: StateFlow<String> = _selectedDnsId.asStateFlow()

    private val _dnsLatencies = MutableStateFlow<Map<String, Long>>(emptyMap())
    val dnsLatencies: StateFlow<Map<String, Long>> = _dnsLatencies.asStateFlow()

    private val _isBenchmarkingDns = MutableStateFlow(false)
    val isBenchmarkingDns: StateFlow<Boolean> = _isBenchmarkingDns.asStateFlow()

    private val _dnsActionBusy = MutableStateFlow(false)
    val dnsActionBusy: StateFlow<Boolean> = _dnsActionBusy.asStateFlow()

    private val _speedTestState = MutableStateFlow(SpeedTestState())
    val speedTestState: StateFlow<SpeedTestState> = _speedTestState.asStateFlow()

    private val _pingResult = MutableStateFlow<PingResult?>(null)
    val pingResult: StateFlow<PingResult?> = _pingResult.asStateFlow()

    private val _isPinging = MutableStateFlow(false)
    val isPinging: StateFlow<Boolean> = _isPinging.asStateFlow()

    private val _ipInfo = MutableStateFlow(IpInfo())
    val ipInfo: StateFlow<IpInfo> = _ipInfo.asStateFlow()

    private val _wifiInfo = MutableStateFlow(WifiInfoState())
    val wifiInfo: StateFlow<WifiInfoState> = _wifiInfo.asStateFlow()

    private val _dnsCheckResults = MutableStateFlow<List<DnsCheckResult>>(emptyList())
    val dnsCheckResults: StateFlow<List<DnsCheckResult>> = _dnsCheckResults.asStateFlow()

    private val _isCheckingDns = MutableStateFlow(false)
    val isCheckingDns: StateFlow<Boolean> = _isCheckingDns.asStateFlow()

    private val _events = MutableSharedFlow<UiBannerMessage>(extraBufferCapacity = 8)
    val events: SharedFlow<UiBannerMessage> = _events.asSharedFlow()

    // Pending provider authorized ONLY after rewarded ad completion
    private var authorizedDnsProviderId: String? = null

    private var speedJob: Job? = null
    private var pingJob: Job? = null
    private var ipJob: Job? = null
    private var dnsBenchJob: Job? = null
    private var dnsCheckJob: Job? = null

    init {
        container.connectivityMonitor.startMonitoring()

        // Safely cancel network-dependent operations whenever connectivity drops.
        viewModelScope.launch {
            connectionStatus.collect { status ->
                when (status) {
                    is ConnectionStatus.Connected -> {
                        if (_ipInfo.value.publicIpv4 == null && !_ipInfo.value.isLoading) {
                            refreshIpAndWifi()
                        }
                        if (_dnsLatencies.value.isEmpty() && !_isBenchmarkingDns.value) {
                            benchmarkAllDnsProviders(silent = true)
                        }
                    }
                    ConnectionStatus.Disconnected,
                    ConnectionStatus.NoInternet,
                    ConnectionStatus.CaptivePortal -> {
                        cancelAllNetworkJobs()
                    }
                    ConnectionStatus.Checking -> Unit
                }
            }
        }
    }

    private fun cancelAllNetworkJobs() {
        speedJob?.cancel()
        speedJob = null
        if (_speedTestState.value.isRunning) {
            _speedTestState.value = _speedTestState.value.copy(
                isRunning = false,
                phase = SpeedTestPhase.IDLE
            )
        }
        pingJob?.cancel()
        pingJob = null
        _isPinging.value = false
        ipJob?.cancel()
        ipJob = null
        _ipInfo.value = _ipInfo.value.copy(isLoading = false)
        dnsBenchJob?.cancel()
        dnsBenchJob = null
        _isBenchmarkingDns.value = false
        dnsCheckJob?.cancel()
        dnsCheckJob = null
        _isCheckingDns.value = false
    }

    fun retryConnection() {
        container.connectivityMonitor.retryNow()
        container.adiveryManager.preloadRewardedAd()
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            container.preferences.setLanguage(lang)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            container.preferences.setThemeMode(mode)
        }
    }

    fun selectDnsProvider(providerId: String) {
        _selectedDnsId.value = providerId
    }

    fun toggleFavoriteDns(providerId: String) {
        viewModelScope.launch {
            container.repository.toggleFavoriteDns(providerId)
        }
    }

    fun preloadRewardedAd() {
        container.adiveryManager.preloadRewardedAd()
    }

    /**
     * Strict rewarded-ad gate:
     * 1. Prevents duplicate requests via _dnsActionBusy
     * 2. Shows ONE full-screen rewarded ad via Adivery SDK
     * 3. ONLY if official callback returns RewardEarned, calls [onAuthorizedToPrepareVpn]
     *    which checks VpnService.prepare() and starts DnsVpnService.
     */
    fun requestDnsActivationWithAd(
        activity: Activity?,
        provider: DnsProvider,
        onAuthorizedToPrepareVpn: (providerId: String) -> Unit
    ) {
        if (_dnsActionBusy.value) return
        if (connectionStatus.value !is ConnectionStatus.Connected) {
            emitMessage(
                "اتصال اینترنت برقرار نیست.",
                "Internet connection is required.",
                UiMessageType.ERROR
            )
            return
        }

        _selectedDnsId.value = provider.id
        _dnsActionBusy.value = true

        container.adiveryManager.showRewardedAdForDns(activity) { result ->
            _dnsActionBusy.value = false
            when (result) {
                RewardedAdResult.RewardEarned -> {
                    authorizedDnsProviderId = provider.id
                    onAuthorizedToPrepareVpn(provider.id)
                }
                RewardedAdResult.ClosedWithoutReward -> {
                    authorizedDnsProviderId = null
                    emitMessage(
                        "تبلیغ جایزه‌دار تکمیل نشد؛ DNS فعال یا تغییر داده نشد.",
                        "Rewarded ad was not completed. DNS was not activated.",
                        UiMessageType.WARNING
                    )
                }
                is RewardedAdResult.Failed -> {
                    authorizedDnsProviderId = null
                    val fa = if (result.reason == "AD_NOT_READY") {
                        "تبلیغ جایزه‌دار هنوز آماده نیست. چند لحظه بعد دوباره تلاش کنید."
                    } else {
                        "نمایش تبلیغ جایزه‌دار ناموفق بود؛ DNS فعال نشد."
                    }
                    val en = if (result.reason == "AD_NOT_READY") {
                        "Rewarded ad is not ready yet. Please try again shortly."
                    } else {
                        "Rewarded ad failed to display. DNS was not activated."
                    }
                    emitMessage(fa, en, UiMessageType.ERROR)
                }
            }
        }
    }

    fun startAuthorizedDnsVpn(context: Context, providerId: String) {
        // Double-check strict authorization token
        if (authorizedDnsProviderId != providerId) return
        authorizedDnsProviderId = null
        DnsVpnService.start(context, providerId)
        viewModelScope.launch {
            container.repository.markDnsUsed(providerId)
        }
    }

    fun onVpnPermissionDenied() {
        authorizedDnsProviderId = null
        emitMessage(
            "مجوز VPN توسط کاربر رد شد. امکان فعال‌سازی DNS وجود ندارد.",
            "VPN permission was denied. DNS cannot be activated.",
            UiMessageType.ERROR
        )
    }

    fun stopDnsVpn(context: Context) {
        DnsVpnService.stop(context)
    }

    fun refreshIpAndWifi() {
        _wifiInfo.value = container.networkEngine.readWifiInfo()
        ipJob?.cancel()
        ipJob = viewModelScope.launch {
            _ipInfo.value = _ipInfo.value.copy(isLoading = true)
            try {
                val info = container.networkEngine.lookupIpInfo()
                _ipInfo.value = info
                _wifiInfo.value = container.networkEngine.readWifiInfo()
                if (info.publicIpv4 != null) {
                    container.repository.addHistory(
                        type = "IP",
                        title = info.publicIpv4,
                        summary = if (info.publicIpv6 != null) "IPv4 + IPv6" else "IPv4",
                        details = buildString {
                            append("IPv4: ${info.publicIpv4}\n")
                            append("IPv6: ${info.publicIpv6 ?: "Unavailable"}")
                        }
                    )
                }
            } catch (_: CancellationException) {
                _ipInfo.value = _ipInfo.value.copy(isLoading = false)
            } catch (_: Throwable) {
                _ipInfo.value = _ipInfo.value.copy(isLoading = false, publicIpv4Error = "ERROR")
            }
        }
    }

    fun startSpeedTest() {
        if (_speedTestState.value.isRunning) return
        if (connectionStatus.value !is ConnectionStatus.Connected) {
            emitMessage("اتصال اینترنت برقرار نیست.", "No internet connection.", UiMessageType.ERROR)
            return
        }
        speedJob?.cancel()
        speedJob = viewModelScope.launch {
            _speedTestState.value = SpeedTestState(
                isRunning = true,
                phase = SpeedTestPhase.PING
            )
            try {
                val ping = container.networkEngine.measurePing("1.1.1.1", count = 4)
                _speedTestState.value = _speedTestState.value.copy(
                    pingMs = ping.avgMs,
                    phase = SpeedTestPhase.DOWNLOAD,
                    progress = 0.05f
                )

                val downMbps = container.networkEngine.measureDownloadSpeed { prog, live ->
                    _speedTestState.value = _speedTestState.value.copy(
                        progress = prog,
                        currentSpeedMbps = live,
                        downloadMbps = live
                    )
                }

                _speedTestState.value = _speedTestState.value.copy(
                    downloadMbps = downMbps,
                    phase = SpeedTestPhase.UPLOAD,
                    progress = 0f,
                    currentSpeedMbps = 0.0
                )

                val upMbps = container.networkEngine.measureUploadSpeed { prog, live ->
                    _speedTestState.value = _speedTestState.value.copy(
                        progress = prog,
                        currentSpeedMbps = live,
                        uploadMbps = live
                    )
                }

                _speedTestState.value = SpeedTestState(
                    isRunning = false,
                    phase = SpeedTestPhase.DONE,
                    progress = 1f,
                    currentSpeedMbps = downMbps,
                    downloadMbps = downMbps,
                    uploadMbps = upMbps,
                    pingMs = ping.avgMs
                )

                val summary = String.format(
                    Locale.US,
                    "↓ %.1f Mbps  •  ↑ %.1f Mbps  •  %s ms",
                    downMbps,
                    upMbps,
                    ping.avgMs?.toString() ?: "—"
                )
                container.repository.addHistory(
                    type = "SPEED",
                    title = "Speed Test",
                    summary = summary,
                    details = "Download: ${String.format(Locale.US, "%.2f", downMbps)} Mbps\n" +
                        "Upload: ${String.format(Locale.US, "%.2f", upMbps)} Mbps\n" +
                        "Ping: ${ping.avgMs?.let { "$it ms" } ?: "N/A"}"
                )
            } catch (_: CancellationException) {
                _speedTestState.value = SpeedTestState()
            } catch (t: Throwable) {
                _speedTestState.value = SpeedTestState(
                    isRunning = false,
                    phase = SpeedTestPhase.ERROR,
                    error = t.message ?: "Speed test failed"
                )
            }
        }
    }

    fun stopSpeedTest() {
        speedJob?.cancel()
        speedJob = null
        _speedTestState.value = SpeedTestState()
    }

    fun runPingTest(host: String) {
        if (_isPinging.value) return
        pingJob?.cancel()
        pingJob = viewModelScope.launch {
            _isPinging.value = true
            try {
                val result = container.networkEngine.measurePing(host, count = 6)
                _pingResult.value = result
                val avgText = result.avgMs?.let { "$it ms" } ?: "Timeout"
                container.repository.addHistory(
                    type = "PING",
                    title = "Ping: ${result.host}",
                    summary = "Avg: $avgText • Loss: ${result.packetLossPercent}%",
                    details = "Host: ${result.host}\nMin: ${result.minMs ?: "—"} ms\n" +
                        "Avg: ${result.avgMs ?: "—"} ms\nMax: ${result.maxMs ?: "—"} ms\n" +
                        "Jitter: ${result.jitterMs ?: "—"} ms\nLoss: ${result.packetLossPercent}%"
                )
            } catch (_: CancellationException) {
            } finally {
                _isPinging.value = false
            }
        }
    }

    fun benchmarkAllDnsProviders(silent: Boolean = false) {
        if (_isBenchmarkingDns.value) return
        dnsBenchJob?.cancel()
        dnsBenchJob = viewModelScope.launch {
            _isBenchmarkingDns.value = true
            try {
                val map = _dnsLatencies.value.toMutableMap()
                for (provider in DnsCatalog.providers) {
                    val res = container.networkEngine.testDnsProvider(provider, domain = "example.com")
                    map[provider.id] = res.responseTimeMs
                    _dnsLatencies.value = map.toMap()
                    if (res.responseTimeMs > 0) {
                        container.repository.saveDnsLatency(provider.id, res.responseTimeMs)
                    }
                }
                if (!silent) {
                    emitMessage(
                        "زمان پاسخ تمام سرورهای DNS بروزرسانی شد.",
                        "All DNS response times updated.",
                        UiMessageType.SUCCESS
                    )
                }
            } catch (_: CancellationException) {
            } finally {
                _isBenchmarkingDns.value = false
            }
        }
    }

    fun checkDomainWithSystemDns(domain: String) {
        dnsCheckJob?.cancel()
        dnsCheckJob = viewModelScope.launch {
            _isCheckingDns.value = true
            try {
                val result = container.networkEngine.resolveWithSystemDns(domain)
                _dnsCheckResults.value = listOf(result)
                saveDnsHistory(result)
            } catch (_: CancellationException) {
            } finally {
                _isCheckingDns.value = false
            }
        }
    }

    fun checkDomainAcrossAllProviders(domain: String) {
        dnsCheckJob?.cancel()
        dnsCheckJob = viewModelScope.launch {
            _isCheckingDns.value = true
            val results = mutableListOf<DnsCheckResult>()
            _dnsCheckResults.value = emptyList()
            try {
                for (provider in DnsCatalog.providers) {
                    val r = container.networkEngine.testDnsProvider(provider, domain = domain)
                    results.add(r)
                    _dnsCheckResults.value = results.toList()
                }
                results.firstOrNull { it.error == null }?.let { saveDnsHistory(it) }
            } catch (_: CancellationException) {
            } finally {
                _isCheckingDns.value = false
            }
        }
    }

    private suspend fun saveDnsHistory(result: DnsCheckResult) {
        val summary = if (result.error == null) {
            "${result.resolverName} • ${result.responseTimeMs} ms"
        } else {
            "${result.resolverName} • Failed"
        }
        container.repository.addHistory(
            type = "DNS_CHECK",
            title = "DNS: ${result.domain}",
            summary = summary,
            details = "Resolver: ${result.resolverName} (${result.resolverIp})\n" +
                "Time: ${if (result.responseTimeMs >= 0) "${result.responseTimeMs} ms" else "Timeout"}\n" +
                "Records: ${result.addresses.ifEmpty { listOf("None") }.joinToString(", ")}"
        )
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            container.repository.deleteHistoryItem(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            container.repository.clearHistory()
        }
    }

    private fun emitMessage(fa: String, en: String, type: UiMessageType) {
        _events.tryEmit(UiBannerMessage(fa, en, type))
    }

    override fun onCleared() {
        container.connectivityMonitor.stopMonitoring()
        container.adiveryManager.cancelPendingIfStale()
        super.onCleared()
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NetToolsViewModel(container) as T
        }
    }
}
