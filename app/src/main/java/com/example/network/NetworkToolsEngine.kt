package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import com.example.model.DnsCheckResult
import com.example.model.DnsProvider
import com.example.model.IpInfo
import com.example.model.LocalInterfaceAddress
import com.example.model.PingResult
import com.example.model.WifiInfoState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Executes real network measurements and utilities.
 * Never fabricates or mocks measurements; failed probes return explicit errors/nulls.
 */
class NetworkToolsEngine(context: Context) {

    private val appContext = context.applicationContext

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val shortHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    suspend fun lookupIpInfo(): IpInfo = withContext(Dispatchers.IO) {
        val local = readLocalInterfaceAddresses()

        var ipv4: String? = null
        var ipv4Error: String? = null
        val ipv4Endpoints = listOf(
            "https://api4.ipify.org",
            "https://ipv4.icanhazip.com"
        )
        for (url in ipv4Endpoints) {
            val result = fetchPlainText(url)
            if (result != null && isValidIp(result, expectV6 = false)) {
                ipv4 = result
                break
            }
        }
        if (ipv4 == null) {
            ipv4Error = "UNAVAILABLE"
        }

        var ipv6: String? = null
        val ipv6Endpoints = listOf(
            "https://api6.ipify.org",
            "https://ipv6.icanhazip.com"
        )
        for (url in ipv6Endpoints) {
            val result = fetchPlainText(url)
            if (result != null && isValidIp(result, expectV6 = true)) {
                ipv6 = result
                break
            }
        }

        IpInfo(
            publicIpv4 = ipv4,
            publicIpv4Error = ipv4Error,
            publicIpv6 = ipv6,
            publicIpv6Unavailable = ipv6 == null,
            localAddresses = local,
            isLoading = false
        )
    }

    private fun fetchPlainText(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Cache-Control", "no-cache")
                .build()
            shortHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                res.body?.string()?.trim()?.takeIf { it.isNotBlank() }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun isValidIp(value: String, expectV6: Boolean): Boolean {
        return try {
            val addr = InetAddress.getByName(value)
            if (expectV6) addr is Inet6Address else addr is Inet4Address
        } catch (_: Throwable) {
            false
        }
    }

    fun readLocalInterfaceAddresses(): List<LocalInterfaceAddress> {
        val list = mutableListOf<LocalInterfaceAddress>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses) {
                    if (addr.isLoopbackAddress) continue
                    val raw = addr.hostAddress ?: continue
                    val cleaned = raw.substringBefore('%')
                    list.add(
                        LocalInterfaceAddress(
                            interfaceName = iface.name,
                            address = cleaned,
                            isIpv6 = addr is Inet6Address
                        )
                    )
                }
            }
        } catch (_: Throwable) {
        }
        return list.sortedBy { it.isIpv6 }
    }

    @Suppress("DEPRECATION")
    fun readWifiInfo(): WifiInfoState {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val wm = appContext.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val activeNetwork = cm.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val linkProps: LinkProperties? = activeNetwork?.let { cm.getLinkProperties(it) }

        val dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress } ?: emptyList()

        if (!isWifi || wm == null) {
            return WifiInfoState(
                isWifiConnected = false,
                dnsServers = dnsServers
            )
        }

        val info = try {
            wm.connectionInfo
        } catch (_: Throwable) {
            null
        }

        val rawSsid = info?.ssid?.trim('"')
        val redacted = rawSsid.isNullOrBlank() || rawSsid.equals("<unknown ssid>", ignoreCase = true)
        val rssi = info?.rssi?.takeIf { it in -127..-1 }
        val signalLevel = if (rssi != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    wm.calculateSignalLevel(rssi)
                } catch (_: Throwable) {
                    WifiManager.calculateSignalLevel(rssi, 5)
                }
            } else {
                WifiManager.calculateSignalLevel(rssi, 5)
            }
        } else 0

        val ipv4 = linkProps?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address }
            ?.address?.hostAddress
            ?: info?.ipAddress?.takeIf { it != 0 }?.let { formatIpv4Int(it) }

        val gateway = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress

        return WifiInfoState(
            isWifiConnected = true,
            ssid = if (redacted) null else rawSsid,
            ssidRedactedBySystem = redacted,
            linkSpeedMbps = info?.linkSpeed?.takeIf { it > 0 },
            frequencyMhz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                info?.frequency?.takeIf { it > 0 }
            } else null,
            rssiDbm = rssi,
            signalLevel = signalLevel.coerceIn(0, 4),
            localIpv4 = ipv4,
            gatewayIpv4 = gateway,
            dnsServers = dnsServers
        )
    }

    private fun formatIpv4Int(ip: Int): String {
        return "${ip and 0xFF}.${ip shr 8 and 0xFF}.${ip shr 16 and 0xFF}.${ip shr 24 and 0xFF}"
    }

    /**
     * Real multi-sample TCP RTT ping measurement (no root/ICMP required on Android).
     */
    suspend fun measurePing(
        rawHost: String,
        port: Int = 443,
        count: Int = 6
    ): PingResult = withContext(Dispatchers.IO) {
        val cleanHost = rawHost.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore(':')
            .ifBlank { "1.1.1.1" }

        val samples = mutableListOf<Long>()
        val targetAddress = try {
            InetAddress.getByName(cleanHost)
        } catch (_: Throwable) {
            return@withContext PingResult(
                host = cleanHost,
                samplesMs = emptyList(),
                sent = count,
                received = 0,
                minMs = null,
                avgMs = null,
                maxMs = null,
                jitterMs = null,
                packetLossPercent = 100
            )
        }

        repeat(count) {
            currentCoroutineContext().ensureActive()
            val sample = measureTcpConnectMs(targetAddress, port, timeoutMs = 3_000)
                ?: measureTcpConnectMs(targetAddress, 80, timeoutMs = 2_500)
            if (sample != null) {
                samples.add(sample)
            }
        }

        val received = samples.size
        val loss = (((count - received).toDouble() / count.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        val jitter = if (samples.size >= 2) {
            var diffSum = 0L
            for (i in 1 until samples.size) {
                diffSum += abs(samples[i] - samples[i - 1])
            }
            diffSum / (samples.size - 1)
        } else null

        PingResult(
            host = cleanHost,
            samplesMs = samples,
            sent = count,
            received = received,
            minMs = samples.minOrNull(),
            avgMs = if (samples.isNotEmpty()) samples.sum() / samples.size else null,
            maxMs = samples.maxOrNull(),
            jitterMs = jitter,
            packetLossPercent = loss
        )
    }

    private fun measureTcpConnectMs(address: InetAddress, port: Int, timeoutMs: Int): Long? {
        val socket = Socket()
        return try {
            val start = SystemClock.elapsedRealtime()
            socket.connect(InetSocketAddress(address, port), timeoutMs)
            (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
        } catch (_: Throwable) {
            null
        } finally {
            try { socket.close() } catch (_: Throwable) {}
        }
    }

    /**
     * Real HTTP download throughput test using Cloudflare speed test endpoint.
     */
    suspend fun measureDownloadSpeed(
        onProgress: (progress: Float, liveMbps: Double) -> Unit
    ): Double = withContext(Dispatchers.IO) {
        val bytesTarget = 12_000_000L // 12 MB real download chunk
        val urls = listOf(
            "https://speed.cloudflare.com/__down?bytes=$bytesTarget",
            "https://proof.ovh.net/files/10Mb.dat"
        )
        var lastError: Throwable? = null

        for (url in urls) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-cache")
                    .header("Accept-Encoding", "identity")
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("Empty body")
                    val contentLength = if (body.contentLength() > 0) body.contentLength() else bytesTarget
                    val source = body.source()
                    val buffer = ByteArray(16 * 1024)
                    var totalBytesRead = 0L
                    val startNs = System.nanoTime()
                    var lastReportMs = 0L

                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = source.read(buffer)
                        if (read == -1) break
                        totalBytesRead += read
                        val elapsedSec = max((System.nanoTime() - startNs) / 1_000_000_000.0, 0.001)
                        val elapsedMs = (elapsedSec * 1000).toLong()

                        if (elapsedMs - lastReportMs >= 100L) {
                            val mbps = (totalBytesRead * 8.0) / (elapsedSec * 1_000_000.0)
                            val prog = (totalBytesRead.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                            onProgress(prog, mbps)
                            lastReportMs = elapsedMs
                        }

                        // Stop gracefully after 12 seconds so mobile connections don't burn excessive data
                        if (elapsedSec >= 12.0 && totalBytesRead > 256 * 1024) break
                    }

                    val totalSec = max((System.nanoTime() - startNs) / 1_000_000_000.0, 0.05)
                    if (totalBytesRead < 32 * 1024) {
                        throw IOException("Insufficient data received")
                    }
                    val finalMbps = (totalBytesRead * 8.0) / (totalSec * 1_000_000.0)
                    onProgress(1f, finalMbps)
                    return@withContext finalMbps
                }
            } catch (t: Throwable) {
                currentCoroutineContext().ensureActive()
                lastError = t
            }
        }
        throw lastError ?: IOException("Download test failed")
    }

    /**
     * Real HTTP upload throughput test streaming payload bytes to Cloudflare speed test endpoint.
     */
    suspend fun measureUploadSpeed(
        onProgress: (progress: Float, liveMbps: Double) -> Unit
    ): Double = withContext(Dispatchers.IO) {
        val totalToSend = 4_000_000L // 4 MB upload payload
        val chunk = ByteArray(16 * 1024)
        Random.nextBytes(chunk)
        val startNs = System.nanoTime()
        var totalSent = 0L
        var lastReportMs = 0L
        val coroutineCtx = currentCoroutineContext()

        val body = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = totalToSend

            override fun writeTo(sink: BufferedSink) {
                var remaining = totalToSend
                while (remaining > 0L) {
                    if (!coroutineCtx.isActive) {
                        throw IOException("Cancelled")
                    }
                    val toWrite = min(remaining, chunk.size.toLong()).toInt()
                    sink.write(chunk, 0, toWrite)
                    remaining -= toWrite
                    totalSent += toWrite

                    val elapsedSec = max((System.nanoTime() - startNs) / 1_000_000_000.0, 0.001)
                    val elapsedMs = (elapsedSec * 1000).toLong()
                    if (elapsedMs - lastReportMs >= 100L) {
                        val mbps = (totalSent * 8.0) / (elapsedSec * 1_000_000.0)
                        val prog = (totalSent.toFloat() / totalToSend.toFloat()).coerceIn(0f, 1f)
                        onProgress(prog, mbps)
                        lastReportMs = elapsedMs
                    }
                }
                sink.flush()
            }
        }

        val request = Request.Builder()
            .url("https://speed.cloudflare.com/__up")
            .post(body)
            .header("Cache-Control", "no-cache")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Upload HTTP ${response.code}")
            }
            val totalSec = max((System.nanoTime() - startNs) / 1_000_000_000.0, 0.05)
            val finalMbps = (totalSent * 8.0) / (totalSec * 1_000_000.0)
            onProgress(1f, finalMbps)
            finalMbps
        }
    }

    /**
     * Real UDP/53 DNS query & response-time measurement against a specific resolver IP.
     */
    suspend fun testDnsProvider(
        provider: DnsProvider,
        domain: String = "example.com",
        timeoutMs: Int = 3_000
    ): DnsCheckResult = withContext(Dispatchers.IO) {
        queryDnsOverUdp(
            resolverName = provider.name,
            resolverIp = provider.primaryIpv4,
            domain = domain,
            timeoutMs = timeoutMs
        )
    }

    suspend fun queryDnsOverUdp(
        resolverName: String,
        resolverIp: String,
        domain: String,
        timeoutMs: Int = 3_500
    ): DnsCheckResult = withContext(Dispatchers.IO) {
        val cleanDomain = domain.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .ifBlank { "example.com" }

        var socket: DatagramSocket? = null
        return@withContext try {
            val txId = Random.nextInt(1, 65000)
            val queryPacket = DnsPacketCodec.buildDnsQuery(cleanDomain, txId, queryType = 1)
            val address = InetAddress.getByName(resolverIp)

            socket = DatagramSocket()
            socket.soTimeout = timeoutMs

            val start = SystemClock.elapsedRealtime()
            socket.send(DatagramPacket(queryPacket, queryPacket.size, address, 53))

            val rx = ByteArray(2048)
            val inPacket = DatagramPacket(rx, rx.size)
            socket.receive(inPacket)
            val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)

            val answers = DnsPacketCodec.parseDnsAnswerIps(rx, inPacket.length)
            DnsCheckResult(
                domain = cleanDomain,
                resolverName = resolverName,
                resolverIp = resolverIp,
                addresses = answers,
                responseTimeMs = elapsed,
                error = if (answers.isEmpty()) "NO_RECORDS" else null
            )
        } catch (t: Throwable) {
            DnsCheckResult(
                domain = cleanDomain,
                resolverName = resolverName,
                resolverIp = resolverIp,
                addresses = emptyList(),
                responseTimeMs = -1L,
                error = t.message ?: "TIMEOUT"
            )
        } finally {
            try { socket?.close() } catch (_: Throwable) {}
        }
    }

    suspend fun resolveWithSystemDns(domain: String): DnsCheckResult = withContext(Dispatchers.IO) {
        val cleanDomain = domain.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .ifBlank { "example.com" }
        try {
            val start = SystemClock.elapsedRealtime()
            val addresses = InetAddress.getAllByName(cleanDomain).mapNotNull { it.hostAddress }.distinct()
            val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            DnsCheckResult(
                domain = cleanDomain,
                resolverName = "System DNS",
                resolverIp = "auto",
                addresses = addresses,
                responseTimeMs = elapsed
            )
        } catch (t: Throwable) {
            DnsCheckResult(
                domain = cleanDomain,
                resolverName = "System DNS",
                resolverIp = "auto",
                addresses = emptyList(),
                responseTimeMs = -1L,
                error = t.message ?: "RESOLUTION_FAILED"
            )
        }
    }

    companion object {
        private val secureRandom = SecureRandom()

        fun generateSecurePassword(
            length: Int,
            includeUpper: Boolean,
            includeLower: Boolean,
            includeDigits: Boolean,
            includeSymbols: Boolean,
            excludeAmbiguous: Boolean
        ): Pair<String, Double> {
            val upper = if (excludeAmbiguous) "ABCDEFGHJKLMNPQRSTUVWXYZ" else "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
            val lower = if (excludeAmbiguous) "abcdefghijkmnopqrstuvwxyz" else "abcdefghijklmnopqrstuvwxyz"
            val digits = if (excludeAmbiguous) "23456789" else "0123456789"
            val symbols = "!@#\$%^&*()-_=+[]{}?"

            val poolBuilder = StringBuilder()
            val guaranteed = mutableListOf<Char>()

            if (includeUpper) {
                poolBuilder.append(upper)
                guaranteed.add(upper[secureRandom.nextInt(upper.length)])
            }
            if (includeLower) {
                poolBuilder.append(lower)
                guaranteed.add(lower[secureRandom.nextInt(lower.length)])
            }
            if (includeDigits) {
                poolBuilder.append(digits)
                guaranteed.add(digits[secureRandom.nextInt(digits.length)])
            }
            if (includeSymbols) {
                poolBuilder.append(symbols)
                guaranteed.add(symbols[secureRandom.nextInt(symbols.length)])
            }

            if (poolBuilder.isEmpty()) {
                poolBuilder.append(lower)
                guaranteed.add(lower[secureRandom.nextInt(lower.length)])
            }

            val pool = poolBuilder.toString()
            val safeLen = length.coerceIn(6, 64)
            val chars = MutableList(safeLen) { pool[secureRandom.nextInt(pool.length)] }

            // Ensure at least one character from each enabled class
            guaranteed.take(safeLen).forEachIndexed { idx, c ->
                chars[idx] = c
            }

            // Fisher-Yates shuffle with SecureRandom
            for (i in chars.lastIndex downTo 1) {
                val j = secureRandom.nextInt(i + 1)
                val tmp = chars[i]
                chars[i] = chars[j]
                chars[j] = tmp
            }

            val entropyBits = safeLen * log2(pool.length.toDouble().coerceAtLeast(2.0))
            return chars.joinToString("") to entropyBits
        }

        enum class DataUnit(val label: String, val siFactor: Double, val iecFactor: Double) {
            KB("KB", 1_000.0, 1_024.0),
            MB("MB", 1_000_000.0, 1_048_576.0),
            GB("GB", 1_000_000_000.0, 1_073_741_824.0),
            TB("TB", 1_000_000_000_000.0, 1_099_511_627_776.0)
        }

        fun convertDataSize(
            value: Double,
            from: DataUnit,
            useBinary: Boolean
        ): Map<DataUnit, Double> {
            val bytes = value * (if (useBinary) from.iecFactor else from.siFactor)
            return DataUnit.entries.associateWith { unit ->
                bytes / (if (useBinary) unit.iecFactor else unit.siFactor)
            }
        }
    }
}
