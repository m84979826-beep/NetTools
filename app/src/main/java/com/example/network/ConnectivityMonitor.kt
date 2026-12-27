package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.SystemClock
import com.example.model.ConnectionStatus
import com.example.model.NetworkTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class ConnectivityMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var checkJob: Job? = null
    private var pollingJob: Job? = null
    private var isRegistered = false

    private val _status = MutableStateFlow<ConnectionStatus>(ConnectionStatus.Checking)
    val status: StateFlow<ConnectionStatus> = _status.asStateFlow()

    private val _activeTransport = MutableStateFlow(NetworkTransport.NONE)
    val activeTransport: StateFlow<NetworkTransport> = _activeTransport.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            triggerCheck(immediate = true)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val transport = resolveTransport(networkCapabilities)
            _activeTransport.value = transport
            if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) {
                _status.value = ConnectionStatus.CaptivePortal
            } else {
                triggerCheck(immediate = true)
            }
        }

        override fun onLost(network: Network) {
            triggerCheck(immediate = true)
        }
    }

    fun startMonitoring() {
        if (!isRegistered) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    connectivityManager.registerDefaultNetworkCallback(networkCallback)
                } else {
                    val request = NetworkRequest.Builder()
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        .build()
                    connectivityManager.registerNetworkCallback(request, networkCallback)
                }
                isRegistered = true
            } catch (_: Throwable) {
                isRegistered = false
            }
        }
        triggerCheck(immediate = true)

        if (pollingJob == null || pollingJob?.isActive != true) {
            pollingJob = scope.launch {
                while (true) {
                    delay(15_000L)
                    performRealReachabilityCheck(showChecking = false)
                }
            }
        }
    }

    fun stopMonitoring() {
        pollingJob?.cancel()
        pollingJob = null
        checkJob?.cancel()
        checkJob = null
        if (isRegistered) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback)
            } catch (_: Throwable) {
            }
            isRegistered = false
        }
    }

    fun retryNow() {
        triggerCheck(immediate = true, showChecking = true)
    }

    private fun triggerCheck(immediate: Boolean, showChecking: Boolean = false) {
        checkJob?.cancel()
        checkJob = scope.launch {
            if (!immediate) delay(400L)
            performRealReachabilityCheck(showChecking = showChecking)
        }
    }

    private suspend fun performRealReachabilityCheck(showChecking: Boolean) {
        if (showChecking) {
            _status.value = ConnectionStatus.Checking
        }

        val activeNet = connectivityManager.activeNetwork
        val caps = activeNet?.let { connectivityManager.getNetworkCapabilities(it) }
        val transport = resolveTransport(caps)
        _activeTransport.value = transport

        if (activeNet == null || caps == null) {
            _status.value = ConnectionStatus.Disconnected
            return
        }

        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            _status.value = ConnectionStatus.NoInternet
            return
        }

        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) {
            _status.value = ConnectionStatus.CaptivePortal
            return
        }

        // Perform actual HTTP reachability verification to catch captive portals & fake Wi-Fi.
        val probe = probeInternetEndpoints()
        _status.value = when (probe) {
            is ProbeResult.Ok -> ConnectionStatus.Connected(transport, probe.latencyMs)
            ProbeResult.CaptivePortal -> ConnectionStatus.CaptivePortal
            ProbeResult.Failed -> ConnectionStatus.NoInternet
        }
    }

    private suspend fun probeInternetEndpoints(): ProbeResult = withContext(Dispatchers.IO) {
        val endpoints = listOf(
            "https://connectivitycheck.gstatic.com/generate_204",
            "https://cp.cloudflare.com/generate_204",
            "https://clients3.google.com/generate_204"
        )
        for (url in endpoints) {
            val result = probeSingle(url)
            if (result is ProbeResult.Ok || result is ProbeResult.CaptivePortal) {
                return@withContext result
            }
        }
        ProbeResult.Failed
    }

    private fun probeSingle(endpoint: String): ProbeResult {
        var connection: HttpURLConnection? = null
        return try {
            val start = SystemClock.elapsedRealtime()
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 4_000
                readTimeout = 4_000
                requestMethod = "GET"
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Connection", "close")
            }
            val code = connection.responseCode
            val elapsed = SystemClock.elapsedRealtime() - start
            when {
                code == 204 -> ProbeResult.Ok(elapsed)
                code == 200 -> {
                    val contentLength = connection.contentLength
                    if (contentLength <= 0) ProbeResult.Ok(elapsed)
                    else ProbeResult.CaptivePortal
                }
                code in 300..399 -> ProbeResult.CaptivePortal
                else -> ProbeResult.Failed
            }
        } catch (_: Throwable) {
            ProbeResult.Failed
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    private fun resolveTransport(caps: NetworkCapabilities?): NetworkTransport {
        if (caps == null) return NetworkTransport.NONE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            else -> NetworkTransport.OTHER
        }
    }

    private sealed class ProbeResult {
        data class Ok(val latencyMs: Long) : ProbeResult()
        data object CaptivePortal : ProbeResult()
        data object Failed : ProbeResult()
    }
}
