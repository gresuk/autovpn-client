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
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.gresuk.autovpnclient.profile.ProfileParseResult
import com.gresuk.autovpnclient.profile.ProfileStore
import com.gresuk.autovpnclient.profile.VlessUriParser
import com.gresuk.autovpnclient.profile.VlessXrayConfigBuilder
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class AutoVpnService : VpnService() {
    @Volatile private var tunnelFd: Int? = null
    @Volatile private var bridge: LibXrayBridge? = null
    private val worker = Executors.newSingleThreadExecutor()
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var hasSeenInitialNetwork = false
    @Volatile private var networkWasLost = false
    @Volatile private var reconnectScheduled = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        registerNetworkMonitoring()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, notification("Підготовка VPN…"))
        when (intent?.action) {
            ACTION_STOP -> worker.execute { stopTunnel() }
            ACTION_RESTART -> worker.execute {
                closeTunnel()
                startTunnel()
            }
            else -> if (tunnelFd == null) worker.execute { startTunnel() }
        }
        return START_STICKY
    }

    private fun startTunnel() {
        if (tunnelFd != null) return
        setStatus("CHECK_NETWORK", "Перевіряю доступ до інтернету…")
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = manager.activeNetwork
        val caps = active?.let { manager.getNetworkCapabilities(it) }
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            fail("Немає активного інтернет-з'єднання. Перевір Wi-Fi або мобільну мережу.")
            return
        }

        setStatus("LOAD_PROFILE", "Читаю збережений VLESS-профіль…")
        val raw = ProfileStore.load(this)
        if (raw.isNullOrBlank()) {
            fail("Немає збереженого профілю. Імпортуй VLESS-посилання.")
            return
        }
        val profile = when (val result = VlessUriParser.parse(raw)) {
            is ProfileParseResult.Success -> result.profile
            is ProfileParseResult.Error -> {
                fail("Помилка профілю: ${result.reason}")
                return
            }
        }

        var descriptor: ParcelFileDescriptor? = null
        try {
            setStatus("CREATE_TUN", "Створюю Android VPN-інтерфейс…")
            descriptor = Builder()
                .setSession("AutoVPN")
                .setMtu(1500)
                .addAddress("10.66.0.1", 30)
                .addAddress("fd66:66::1", 126)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .addDnsServer("1.1.1.1")
                .addDnsServer("2606:4700:4700::1111")
                .establish() ?: error("Android відмовив у створенні VPN-інтерфейсу. Перевір дозвіл VPN.")
            val fd = descriptor.detachFd()
            tunnelFd = fd

            setStatus("INIT_XRAY", "Завантажую libXray та налаштовую захист сокетів…")
            val runtime = LibXrayBridge(this)
            bridge = runtime
            runtime.registerSocketProtection()
            val config = VlessXrayConfigBuilder.build(profile, fd)

            setStatus("VALIDATE_CONFIG", "Перевіряю конфігурацію Xray…")
            runtime.validate(config)

            setStatus("START_XRAY", "Конфігурація правильна. Запускаю Xray Core…")
            runtime.run(config)

            setStatus("WAIT_XRAY", "Xray отримав команду запуску. Перевіряю стан ядра…")
            var running = false
            repeat(10) {
                if (runtime.isRunning()) {
                    running = true
                    return@repeat
                }
                Thread.sleep(500)
            }
            if (!running) {
                fail("Xray не підтвердив запуск. Перевірка конфігурації пройшла, але ядро не працює.")
                return
            }

            setStatus("CHECK_TRAFFIC", "Xray працює. Перевіряю реальний HTTPS-трафік через тунель…")
            val version = runCatching { runtime.version() }.getOrNull()
            val trafficResult = checkTunnelTraffic()
            if (trafficResult == null) {
                setStatus("CONNECTED", "Підключено • ${profile.name}" + (version?.let { " • Xray $it" } ?: ""))
            } else {
                setStatus("TRAFFIC_ERROR", "Xray запущено, але трафік не проходить: $trafficResult")
            }
        } catch (error: Throwable) {
            runCatching { descriptor?.close() }
            if (tunnelFd == null) descriptor?.let { runCatching { it.close() } }
            closeTunnel()
            fail(error.message ?: error.javaClass.simpleName)
        }
    }

    /** Returns null only when an HTTPS request completed through the active VPN route. */
    private fun checkTunnelTraffic(): String? {
        val testUrls = listOf(
            "https://cp.cloudflare.com/generate_204",
            "https://www.cloudflare.com/cdn-cgi/trace",
            "https://www.gstatic.com/generate_204"
        )
        val errors = mutableListOf<String>()
        for (address in testUrls) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(address).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7_000
                    readTimeout = 7_000
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    useCaches = false
                }
                val code = connection.responseCode
                if (code == 204 || code in 200..299) return null
                errors += "${URL(address).host}: HTTP $code"
            } catch (error: Throwable) {
                errors += "${URL(address).host}: ${error.message ?: error.javaClass.simpleName}"
            } finally {
                connection?.disconnect()
            }
        }
        return errors.joinToString("; ")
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
                    setStatus("RECONNECTING", "Мережа відновилась — перепідключаю VPN…")
                    worker.execute {
                        reconnectScheduled = false
                        if (networkWasLost && tunnelFd != null) {
                            networkWasLost = false
                            closeTunnel()
                            startTunnel()
                        }
                    }
                }
            }

            override fun onLost(network: Network) {
                if (tunnelFd != null) {
                    networkWasLost = true
                    setStatus("NETWORK_LOST", "Втрачено мережу. Очікую відновлення Wi-Fi або мобільного інтернету…")
                }
            }
        }
        networkCallback = callback
        runCatching { manager.registerNetworkCallback(request, callback) }
            .onFailure { setStatus("MONITOR_WARNING", "Не вдалося відстежувати мережу: ${it.message}") }
    }

    private fun stopTunnel() {
        setStatus("STOPPING", "Зупиняю VPN…")
        closeTunnel()
        setStatus("IDLE", "VPN вимкнено")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun closeTunnel() {
        runCatching { bridge?.stop() }
        bridge = null
        tunnelFd?.let { fd -> runCatching { ParcelFileDescriptor.adoptFd(fd).close() } }
        tunnelFd = null
    }

    private fun fail(message: String) {
        setStatus("ERROR", message)
        updateNotification("Помилка: $message")
        closeTunnel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun setStatus(stage: String, detail: String) {
        VpnStatusStore.update(this, stage, detail)
        updateNotification(detail)
    }

    override fun onRevoke() {
        worker.execute { stopTunnel() }
        super.onRevoke()
    }

    override fun onDestroy() {
        closeTunnel()
        networkCallback?.let { callback ->
            runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
        }
        networkCallback = null
        connectivityManager = null
        worker.shutdown()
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
    }
}
