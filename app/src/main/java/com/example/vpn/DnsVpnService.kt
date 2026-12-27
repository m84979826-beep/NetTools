package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.model.DnsCatalog
import com.example.model.VpnState
import com.example.network.DnsPacketCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Real local DNS-only VPN service.
 *
 * Design:
 * - Routes ONLY virtual DNS addresses (10.233.233.2/32 and optionally fd00:233::2/128)
 *   through the TUN interface so unrelated device traffic bypasses the VPN cleanly.
 * - Forwards intercepted UDP/53 DNS queries over protected DatagramSockets to the user-selected
 *   public DNS provider (with automatic fallback to secondary resolver).
 * - Preserves battery and prevents loops by calling protect(socket) on every upstream socket.
 */
class DnsVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isRunning = AtomicBoolean(false)
    private val queriesForwarded = AtomicLong(0L)
    private var readerThread: Thread? = null
    private var networkCallbackRegistered = false

    @Volatile
    private var activeProviderId: String = ""
    @Volatile
    private var primaryIpv4: String = ""
    @Volatile
    private var secondaryIpv4: String = ""
    @Volatile
    private var primaryIpv6: String? = null
    @Volatile
    private var secondaryIpv6: String? = null

    private val connectivityManager by lazy {
        getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    private val networkChangeCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (isRunning.get() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
                try {
                    setUnderlyingNetworks(arrayOf(network))
                } catch (_: Throwable) {
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpnCleanly()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val providerId = intent.getStringExtra(EXTRA_PROVIDER_ID) ?: return START_NOT_STICKY
                val provider = DnsCatalog.findById(providerId) ?: return START_NOT_STICKY
                startVpnForProvider(
                    providerId = provider.id,
                    providerName = provider.name,
                    v4Primary = provider.primaryIpv4,
                    v4Secondary = provider.secondaryIpv4,
                    v6Primary = provider.primaryIpv6,
                    v6Secondary = provider.secondaryIpv6
                )
                return START_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun startVpnForProvider(
        providerId: String,
        providerName: String,
        v4Primary: String,
        v4Secondary: String,
        v6Primary: String?,
        v6Secondary: String?
    ) {
        stopTunnelOnly()

        activeProviderId = providerId
        primaryIpv4 = v4Primary
        secondaryIpv4 = v4Secondary
        primaryIpv6 = v6Primary
        secondaryIpv6 = v6Secondary
        queriesForwarded.set(0L)

        _state.value = VpnState.Connecting(providerId)
        startForegroundSafe(providerName, v4Primary)

        try {
            val builder = Builder()
                .setSession(getString(R.string.vpn_session_name))
                .setMtu(1500)
                .setBlocking(true)
                .addAddress(VIRTUAL_CLIENT_IPV4, 32)
                .addDnsServer(VIRTUAL_DNS_IPV4)
                .addRoute(VIRTUAL_DNS_IPV4, 32)

            if (!v6Primary.isNullOrBlank()) {
                try {
                    builder.addAddress(VIRTUAL_CLIENT_IPV6, 128)
                    builder.addDnsServer(VIRTUAL_DNS_IPV6)
                    builder.addRoute(VIRTUAL_DNS_IPV6, 128)
                } catch (t: Throwable) {
                    Log.w(TAG, "IPv6 virtual DNS not supported on this device/network", t)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            val pfd = builder.establish()
            if (pfd == null) {
                _state.value = VpnState.Error(
                    messageFa = "امکان ایجاد رابط VPN روی این دستگاه وجود ندارد.",
                    messageEn = "Unable to establish local VPN interface on this device."
                )
                stopVpnCleanly()
                return
            }

            vpnInterface = pfd
            isRunning.set(true)
            registerNetworkListener()

            _state.value = VpnState.Connected(
                providerId = providerId,
                primaryIpv4 = v4Primary,
                primaryIpv6 = v6Primary,
                queriesForwarded = 0L
            )

            readerThread = Thread({ runForwardLoop(pfd) }, "NetToolsDnsForwarder").apply {
                isDaemon = true
                start()
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start DNS VPN", t)
            _state.value = VpnState.Error(
                messageFa = "خطا در راه‌اندازی سرویس DNS: ${t.message ?: "نامشخص"}",
                messageEn = "Failed to start DNS service: ${t.message ?: "Unknown error"}"
            )
            stopVpnCleanly()
        }
    }

    private fun runForwardLoop(pfd: ParcelFileDescriptor) {
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val writeLock = Any()
        val packetBuffer = ByteArray(32767)

        try {
            while (isRunning.get()) {
                val readLen = input.read(packetBuffer)
                if (readLen <= 0) {
                    if (!isRunning.get()) break
                    continue
                }
                val parsed = DnsPacketCodec.parseUdpDnsPacket(packetBuffer, readLen) ?: continue

                serviceScope.launch {
                    val responseBytes = forwardDnsQuery(parsed)
                    if (responseBytes != null && isRunning.get()) {
                        try {
                            val responsePacket = DnsPacketCodec.buildUdpResponsePacket(parsed, responseBytes)
                            synchronized(writeLock) {
                                if (isRunning.get()) {
                                    output.write(responsePacket)
                                }
                            }
                            val count = queriesForwarded.incrementAndGet()
                            val current = _state.value
                            if (current is VpnState.Connected) {
                                _state.value = current.copy(queriesForwarded = count)
                            }
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            if (isRunning.get()) {
                Log.w(TAG, "VPN read loop interrupted", t)
            }
        } finally {
            try { input.close() } catch (_: Throwable) {}
            try { output.close() } catch (_: Throwable) {}
        }
    }

    private fun forwardDnsQuery(request: DnsPacketCodec.ParsedUdpDnsPacket): ByteArray? {
        val targets = if (request.ipVersion == 6 && !primaryIpv6.isNullOrBlank()) {
            listOfNotNull(primaryIpv6, secondaryIpv6, primaryIpv4, secondaryIpv4)
        } else {
            listOf(primaryIpv4, secondaryIpv4)
        }

        for (targetIp in targets) {
            if (!isRunning.get()) return null
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket()
                if (!protect(socket)) {
                    Log.w(TAG, "Socket protect() returned false for $targetIp")
                }
                socket.soTimeout = 3_500
                val address = InetAddress.getByName(targetIp)
                val outPacket = DatagramPacket(request.dnsPayload, request.dnsPayload.size, address, 53)
                socket.send(outPacket)

                val receiveBuffer = ByteArray(4096)
                val inPacket = DatagramPacket(receiveBuffer, receiveBuffer.size)
                socket.receive(inPacket)
                return receiveBuffer.copyOfRange(0, inPacket.length)
            } catch (_: Throwable) {
                // Try secondary resolver on timeout/unreachable
            } finally {
                try { socket?.close() } catch (_: Throwable) {}
            }
        }
        return null
    }

    private fun startForegroundSafe(providerName: String, ipv4: String) {
        ensureNotificationChannel()
        val notification = buildNotification(providerName, ipv4)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.vpn_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.vpn_notification_channel_desc)
                setShowBadge(false)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(providerName: String, ipv4: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            pendingIntentFlags()
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DnsVpnService::class.java).apply { action = ACTION_STOP },
            pendingIntentFlags()
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.vpn_notification_title))
            .setContentText("$providerName ($ipv4)")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.vpn_notification_stop), stopIntent)
            .build()
    }

    private fun pendingIntentFlags(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
    }

    private fun registerNetworkListener() {
        if (networkCallbackRegistered) return
        try {
            val req = NetworkRequest.Builder().build()
            connectivityManager.registerNetworkCallback(req, networkChangeCallback)
            networkCallbackRegistered = true
        } catch (_: Throwable) {
        }
    }

    private fun unregisterNetworkListener() {
        if (!networkCallbackRegistered) return
        try {
            connectivityManager.unregisterNetworkCallback(networkChangeCallback)
        } catch (_: Throwable) {
        }
        networkCallbackRegistered = false
    }

    private fun stopTunnelOnly() {
        isRunning.set(false)
        unregisterNetworkListener()
        try {
            vpnInterface?.close()
        } catch (_: Throwable) {
        }
        vpnInterface = null
        readerThread?.interrupt()
        readerThread = null
    }

    private fun stopVpnCleanly() {
        stopTunnelOnly()
        _state.value = VpnState.Disconnected
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        stopVpnCleanly()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnelOnly()
        serviceScope.cancel()
        if (_state.value is VpnState.Connected || _state.value is VpnState.Connecting) {
            _state.value = VpnState.Disconnected
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "DnsVpnService"
        private const val CHANNEL_ID = "nettools_dns_vpn_channel"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.example.vpn.ACTION_START"
        const val ACTION_STOP = "com.example.vpn.ACTION_STOP"
        const val EXTRA_PROVIDER_ID = "extra_provider_id"

        private const val VIRTUAL_CLIENT_IPV4 = "10.233.233.1"
        private const val VIRTUAL_DNS_IPV4 = "10.233.233.2"
        private const val VIRTUAL_CLIENT_IPV6 = "fd00:233::1"
        private const val VIRTUAL_DNS_IPV6 = "fd00:233::2"

        private val _state = MutableStateFlow<VpnState>(VpnState.Disconnected)
        val state: StateFlow<VpnState> = _state.asStateFlow()

        fun start(context: Context, providerId: String) {
            val intent = Intent(context, DnsVpnService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PROVIDER_ID, providerId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, DnsVpnService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
