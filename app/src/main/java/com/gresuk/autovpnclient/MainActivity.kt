package com.gresuk.autovpnclient

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.gresuk.autovpnclient.profile.ProfileParseResult
import com.gresuk.autovpnclient.profile.ProfileStore
import com.gresuk.autovpnclient.profile.VlessUriParser
import com.gresuk.autovpnclient.vpn.AutoVpnService
import com.gresuk.autovpnclient.vpn.VpnStatusStore
import com.gresuk.autovpnclient.update.GithubUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var scannedQr by mutableStateOf<String?>(null)
    private val qrLauncher = registerForActivityResult(ScanContract()) { result ->
        if (result.contents != null) scannedQr = result.contents
    }
    private var pendingAction = AutoVpnService.ACTION_START

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = ProfileStore.load(this).orEmpty()
        setContent {
            AutoVpnScreen(
                initialLink = saved,
                scannedLink = scannedQr,
                onScanQr = {
                    qrLauncher.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        .setPrompt("Наведи камеру на QR-код VLESS").setBeepEnabled(false)
                        .setOrientationLocked(false))
                },
                onScannedLinkConsumed = { scannedQr = null },
                onSaveAndConnect = { link ->
                    when (val parsed = VlessUriParser.parse(link)) {
                        is ProfileParseResult.Success -> {
                            ProfileStore.save(this, link.trim())
                            VpnStatusStore.update(this, "REQUEST_PERMISSION", "Запитую дозвіл Android на VPN…")
                            requestVpnPermission(AutoVpnService.ACTION_START)
                            parsed.profile.name
                        }
                        is ProfileParseResult.Error -> throw IllegalArgumentException(parsed.reason)
                    }
                },
                onStop = {
                    VpnStatusStore.update(this, "STOPPING", "Надсилаю команду зупинки VPN…")
                    launchVpnService(AutoVpnService.ACTION_STOP)
                },
                onClear = { ProfileStore.clear(this) },
                onUpdate = { report ->
                    lifecycleScope.launch {
                        report("Перевіряю GitHub Releases…")
                        try {
                            report(GithubUpdater.checkAndInstall(this@MainActivity))
                        } catch (e: Exception) {
                            report("Помилка оновлення: " + (e.message ?: e.javaClass.simpleName))
                        }
                    }
                }
            )
        }
        if (intent?.action == AutoVpnService.ACTION_RESTART) {
            requestVpnPermission(AutoVpnService.ACTION_RESTART)
        }
    }

    private fun requestVpnPermission(action: String) {
        pendingAction = action
        val prepare = VpnService.prepare(this)
        if (prepare != null) {
            @Suppress("DEPRECATION")
            startActivityForResult(prepare, REQUEST_VPN)
        } else {
            launchVpnService(action)
        }
    }

    @Deprecated("Deprecated in Android, retained for compatibility with API 26")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_VPN) {
            if (resultCode == RESULT_OK) {
                launchVpnService(pendingAction)
            } else {
                VpnStatusStore.update(this, "ERROR", "Дозвіл Android на створення VPN не надано.")
            }
        }
    }

    private fun launchVpnService(action: String) {
        val intent = Intent(this, AutoVpnService::class.java).setAction(action)
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
    }

    companion object { private const val REQUEST_VPN = 7001 }
}

@Composable
private fun AutoVpnScreen(
    initialLink: String,
    scannedLink: String?,
    onScanQr: () -> Unit,
    onScannedLinkConsumed: () -> Unit,
    onSaveAndConnect: (String) -> String,
    onStop: () -> Unit,
    onClear: () -> Unit,
    onUpdate: ((String) -> Unit) -> Unit
) {
    var link by remember { mutableStateOf(initialLink) }
    var profileName by remember { mutableStateOf("Профіль не вибрано") }
    var status by remember { mutableStateOf(VpnStatusStore.Snapshot("IDLE", "Очікує підключення", 0L)) }
    var error by remember { mutableStateOf<String?>(null) }
    var updateMessage by remember { mutableStateOf("Оновлення через GitHub") }

    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(scannedLink) {
        if (!scannedLink.isNullOrBlank()) {
            link = scannedLink
            error = null
            onScannedLinkConsumed()
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            status = VpnStatusStore.read(context)
            delay(700)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Scaffold { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("AutoVPN Client", style = MaterialTheme.typography.headlineMedium)
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stageTitle(status.stage), style = MaterialTheme.typography.titleMedium)
                        Text(status.detail, color = if (status.stage == "ERROR" || status.stage == "TRAFFIC_ERROR")
                            MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Етап: ${status.stage}", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline)
                    }
                }
                Text(profileName, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("VLESS-посилання") },
                    minLines = 3,
                    maxLines = 6
                )
                OutlinedButton(onClick = onScanQr, modifier = Modifier.fillMaxWidth()) {
                    Text("Сканувати QR-код камерою")
                }
                Button(
                    onClick = {
                        try {
                            profileName = onSaveAndConnect(link)
                            error = null
                        } catch (e: Exception) {
                            error = e.message ?: "Не вдалося зберегти профіль"
                        }
                    },
                    enabled = link.isNotBlank() && status.stage !in setOf(
                        "CHECK_NETWORK", "LOAD_PROFILE", "CREATE_TUN", "INIT_XRAY",
                        "VALIDATE_CONFIG", "START_XRAY", "WAIT_XRAY", "CHECK_TRAFFIC"
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Зберегти та підключити") }

                OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
                    Text("Відключити VPN")
                }
                OutlinedButton(onClick = { onUpdate { updateMessage = it } },
                    modifier = Modifier.fillMaxWidth()) {
                    Text("Перевірити оновлення")
                }
                Text(updateMessage, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = {
                    onClear()
                    link = ""
                    profileName = "Профіль не вибрано"
                    VpnStatusStore.update(context, "IDLE", "Збережений профіль видалено")
                }) { Text("Видалити збережений профіль") }

                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                HorizontalDivider()
                Text(
                    "Діагностика: перевіряється інтернет, профіль, створення TUN, " +
                        "конфігурація Xray, стан ядра та реальний HTTPS-трафік через VPN. " +
                        "Підтримується VLESS + TCP + REALITY + Vision."
                )
            }
        }
    }
}

private fun stageTitle(stage: String): String = when (stage) {
    "IDLE" -> "VPN вимкнено"
    "REQUEST_PERMISSION" -> "Очікую дозвіл Android"
    "CHECK_NETWORK" -> "Перевірка мережі"
    "LOAD_PROFILE" -> "Завантаження профілю"
    "CREATE_TUN" -> "Створення VPN-тунелю"
    "INIT_XRAY" -> "Ініціалізація libXray"
    "VALIDATE_CONFIG" -> "Перевірка конфігурації"
    "START_XRAY" -> "Запуск Xray Core"
    "WAIT_XRAY" -> "Очікування Xray"
    "CHECK_TRAFFIC" -> "Перевірка трафіку"
    "CONNECTED" -> "VPN ПІДКЛЮЧЕНО"
    "TRAFFIC_ERROR" -> "Xray запущено, але немає трафіку"
    "NETWORK_LOST" -> "Втрачено мережу"
    "RECONNECTING" -> "Перепідключення"
    "STOPPING" -> "Зупинка VPN"
    "ERROR" -> "ПОМИЛКА ПІДКЛЮЧЕННЯ"
    "MONITOR_WARNING" -> "Попередження моніторингу"
    else -> "Стан VPN"
}
