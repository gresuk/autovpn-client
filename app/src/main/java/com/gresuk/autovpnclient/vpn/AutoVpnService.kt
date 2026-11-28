package com.gresuk.autovpnclient.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.gresuk.autovpnclient.profile.ProfileParseResult
import com.gresuk.autovpnclient.profile.ProfileStore
import com.gresuk.autovpnclient.profile.VlessUriParser
import com.gresuk.autovpnclient.profile.VlessXrayConfigBuilder

class AutoVpnService : VpnService() {
    private var tunnelFd: Int? = null
    private var bridge: LibXrayBridge? = null
    private val handler = Handler(Looper.getMainLooper())
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var hasSeenInitialNetwork = false
    private var networkWasLost = false
    private var reconnectScheduled = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        registerNetworkMonitoring()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, notification("Підготовка VPN…"))
        when (intent?.action) {
            ACTION_STOP -> stopTunnel()
            ACTION_RESTART -> {
                closeTunnel()
                startTunnel()
            }
            else -> if (tunnelFd == null) startTunnel()
        }
        return START_STICKY
    }

    private fun startTunnel() {
        val raw = ProfileStore.load(this)
        if (raw.isNullOrBlank()) {
            updateNotification("Немає збереженого профілю")
            stopSelf()
            return
        }
        val profile = when (val result = VlessUriParser.parse(raw)) {
            is ProfileParseResult.Success -> result.profile
            is ProfileParseResult.Error -> {
                updateNotification("Помилка профілю: ${result.reason}")
                stopSelf()
                return
            }
        }

        try {
            val descriptor: ParcelFileDescriptor = Builder()
                .setSession("AutoVPN")
                .setMtu(1500)
                .addAddress("10.66.0.1", 30)
                .addAddress("fd66:66::1", 126)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .addDnsServer("1.1.1.1")
                .addDnsServer("2606:4700:4700::1111")
                .establish() ?: error("Android не створив VPN-інтерфейс")

            val fd = descriptor.detachFd()
            tunnelFd = fd
            val runtime = LibXrayBridge(this)
            bridge = runtime
            runtime.registerSocketProtection()
            runtime.run(VlessXrayConfigBuilder.build(profile, fd))
            updateNotification("VPN запущено: ${profile.name}")
        } catch (error: Throwable) {
            closeTunnel()
            updateNotification("Помилка запуску: ${error.message ?: "невідома"}")
            stopSelf()
        }
    }

    private fun registerNetworkMonitoring() {
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        connectivityManager = manager
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (!hasSeenInitialNetwork) {
                    hasSeenInitialNetwork = true
                    return
                }
                if (networkWasLost && tunnelFd != null && !reconnectScheduled) {
                    reconnectScheduled = true
                    updateNotification("Мережа відновилась — перепідключення…")
                    handler.postDelayed({
                        reconnectScheduled = false
                        if (networkWasLost && tunnelFd != null) {
                            networkWasLost = false
                            closeTunnel()
                            startTunnel()
                        }
                    }, RECONNECT_DELAY_MS)
                }
            }

            override fun onLost(network: Network) {
                if (tunnelFd != null) {
                    networkWasLost = true
                    updateNotification("Немає мережі — очікую відновлення")
                }
            }
        }
        networkCallback = callback
        runCatching { manager.registerNetworkCallback(request, callback) }
            .onFailure { updateNotification("Не вдалося відстежувати мережу: ${it.message}") }
    }

    private fun stopTunnel() {
        closeTunnel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun closeTunnel() {
        handler.removeCallbacksAndMessages(null)
        reconnectScheduled = false
        runCatching { bridge?.stop() }
        bridge = null
        tunnelFd?.let { runCatching { ParcelFileDescriptor.adoptFd(it).close() } }
        tunnelFd = null
    }

    override fun onRevoke() {
        stopTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        closeTunnel()
        networkCallback?.let { callback ->
            runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
        connectivityManager = null
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "AutoVPN", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AutoVPN Client")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(message))
    }

    companion object {
        const val ACTION_START = "com.gresuk.autovpnclient.START"
        const val ACTION_RESTART = "com.gresuk.autovpnclient.RESTART"
        const val ACTION_STOP = "com.gresuk.autovpnclient.STOP"
        private const val CHANNEL_ID = "autovpn_tunnel"
        private const val NOTIFICATION_ID = 4201
        private const val RECONNECT_DELAY_MS = 1_500L
    }
}
