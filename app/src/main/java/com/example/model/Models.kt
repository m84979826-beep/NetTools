package com.example.model

data class DnsProvider(
    val id: String,
    val name: String,
    val descriptionFa: String,
    val descriptionEn: String,
    val primaryIpv4: String,
    val secondaryIpv4: String,
    val primaryIpv6: String?,
    val secondaryIpv6: String?,
    val category: DnsCategory
) {
    fun description(isPersian: Boolean): String = if (isPersian) descriptionFa else descriptionEn
}

enum class DnsCategory {
    SPEED,
    PRIVACY,
    ADBLOCK,
    SECURITY
}

object DnsCatalog {
    val providers: List<DnsProvider> = listOf(
        DnsProvider(
            id = "cloudflare",
            name = "Cloudflare",
            descriptionFa = "سریع‌ترین DNS عمومی با تمرکز بر سرعت و حریم خصوصی.",
            descriptionEn = "Fast public DNS focused on low latency and privacy.",
            primaryIpv4 = "1.1.1.1",
            secondaryIpv4 = "1.0.0.1",
            primaryIpv6 = "2606:4700:4700::1111",
            secondaryIpv6 = "2606:4700:4700::1001",
            category = DnsCategory.SPEED
        ),
        DnsProvider(
            id = "google",
            name = "Google Public DNS",
            descriptionFa = "پایدارترین سرویس DNS جهانی با پوشش گسترده سرورها.",
            descriptionEn = "Highly reliable global DNS with wide anycast coverage.",
            primaryIpv4 = "8.8.8.8",
            secondaryIpv4 = "8.8.4.4",
            primaryIpv6 = "2001:4860:4860::8888",
            secondaryIpv6 = "2001:4860:4860::8844",
            category = DnsCategory.SPEED
        ),
        DnsProvider(
            id = "quad9",
            name = "Quad9",
            descriptionFa = "مسدودسازی دامنه‌های مخرب، فیشینگ و تهدیدهای امنیتی.",
            descriptionEn = "Blocks malicious domains, phishing, and known threats.",
            primaryIpv4 = "9.9.9.9",
            secondaryIpv4 = "149.112.112.112",
            primaryIpv6 = "2620:fe::fe",
            secondaryIpv6 = "2620:fe::9",
            category = DnsCategory.SECURITY
        ),
        DnsProvider(
            id = "adguard",
            name = "AdGuard DNS",
            descriptionFa = "فیلتر تبلیغات مزاحم و ردیاب‌ها در سطح DNS.",
            descriptionEn = "Filters intrusive ads and trackers at the DNS level.",
            primaryIpv4 = "94.140.14.14",
            secondaryIpv4 = "94.140.15.15",
            primaryIpv6 = "2a10:50c0::ad1:ff",
            secondaryIpv6 = "2a10:50c0::ad2:ff",
            category = DnsCategory.ADBLOCK
        ),
        DnsProvider(
            id = "opendns",
            name = "OpenDNS",
            descriptionFa = "DNS معتبر سیسکو با محافظت در برابر فیشینگ.",
            descriptionEn = "Cisco-backed DNS with reliable phishing protection.",
            primaryIpv4 = "208.67.222.222",
            secondaryIpv4 = "208.67.220.220",
            primaryIpv6 = "2620:119:35::35",
            secondaryIpv6 = "2620:119:53::53",
            category = DnsCategory.SECURITY
        ),
        DnsProvider(
            id = "controld",
            name = "Control D",
            descriptionFa = "DNS مدرن با تمرکز بر حریم خصوصی و عبور ایمن درخواست‌ها.",
            descriptionEn = "Modern privacy-first DNS resolver with low overhead.",
            primaryIpv4 = "76.76.2.0",
            secondaryIpv4 = "76.76.10.0",
            primaryIpv6 = "2606:1a40::",
            secondaryIpv6 = "2606:1a40:1::",
            category = DnsCategory.PRIVACY
        )
    )

    fun findById(id: String?): DnsProvider? = providers.firstOrNull { it.id == id }
}

enum class AppLanguage(val code: String, val isRtl: Boolean) {
    PERSIAN("fa", true),
    ENGLISH("en", false)
}

enum class ThemeMode(val key: String) {
    DARK("dark"),
    LIGHT("light")
}

sealed class ConnectionStatus {
    data object Checking : ConnectionStatus()
    data class Connected(val transport: NetworkTransport, val latencyMs: Long?) : ConnectionStatus()
    data object Disconnected : ConnectionStatus()
    data object CaptivePortal : ConnectionStatus()
    data object NoInternet : ConnectionStatus()
}

enum class NetworkTransport {
    WIFI,
    CELLULAR,
    ETHERNET,
    OTHER,
    NONE
}

sealed class VpnState {
    data object Disconnected : VpnState()
    data class Connecting(val providerId: String) : VpnState()
    data class Connected(
        val providerId: String,
        val primaryIpv4: String,
        val primaryIpv6: String?,
        val queriesForwarded: Long = 0L,
        val connectedAtMillis: Long = System.currentTimeMillis()
    ) : VpnState()
    data class Error(val messageFa: String, val messageEn: String) : VpnState()
}

data class PingResult(
    val host: String,
    val samplesMs: List<Long>,
    val sent: Int,
    val received: Int,
    val minMs: Long?,
    val avgMs: Long?,
    val maxMs: Long?,
    val jitterMs: Long?,
    val packetLossPercent: Int
)

data class SpeedTestState(
    val isRunning: Boolean = false,
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val currentSpeedMbps: Double = 0.0,
    val progress: Float = 0f,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val pingMs: Long? = null,
    val error: String? = null
)

enum class SpeedTestPhase {
    IDLE,
    PING,
    DOWNLOAD,
    UPLOAD,
    DONE,
    ERROR
}

data class IpInfo(
    val publicIpv4: String? = null,
    val publicIpv4Error: String? = null,
    val publicIpv6: String? = null,
    val publicIpv6Unavailable: Boolean = false,
    val localAddresses: List<LocalInterfaceAddress> = emptyList(),
    val isLoading: Boolean = false
)

data class LocalInterfaceAddress(
    val interfaceName: String,
    val address: String,
    val isIpv6: Boolean
)

data class WifiInfoState(
    val isWifiConnected: Boolean = false,
    val ssid: String? = null,
    val ssidRedactedBySystem: Boolean = false,
    val linkSpeedMbps: Int? = null,
    val frequencyMhz: Int? = null,
    val rssiDbm: Int? = null,
    val signalLevel: Int = 0,
    val localIpv4: String? = null,
    val gatewayIpv4: String? = null,
    val dnsServers: List<String> = emptyList()
)

data class DnsCheckResult(
    val domain: String,
    val resolverName: String,
    val resolverIp: String,
    val addresses: List<String>,
    val responseTimeMs: Long,
    val error: String? = null
)
