package com.gresuk.autovpnclient

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gresuk.autovpnclient.profile.ProfileParseResult
import com.gresuk.autovpnclient.profile.ProfileStore
import com.gresuk.autovpnclient.profile.VlessUriParser
import com.gresuk.autovpnclient.vpn.AutoVpnService

class MainActivity : ComponentActivity() {
    private var pendingAction = AutoVpnService.ACTION_START

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = ProfileStore.load(this).orEmpty()
        setContent {
            AutoVpnScreen(
                initialLink = saved,
                onSaveAndConnect = { link ->
                    when (val parsed = VlessUriParser.parse(link)) {
                        is ProfileParseResult.Success -> {
                            ProfileStore.save(this, link.trim())
                            requestVpnPermission(AutoVpnService.ACTION_START)
                            parsed.profile.name
                        }
                        is ProfileParseResult.Error -> throw IllegalArgumentException(parsed.reason)
                    }
                },
                onStop = { stopService(Intent(this, AutoVpnService::class.java)) },
                onClear = { ProfileStore.clear(this) }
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
        if (requestCode == REQUEST_VPN && resultCode == RESULT_OK) {
            launchVpnService(pendingAction)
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
    onSaveAndConnect: (String) -> String,
    onStop: () -> Unit,
    onClear: () -> Unit
) {
    var link by remember { mutableStateOf(initialLink) }
    var profileName by remember { mutableStateOf("Профіль не вибрано") }
    var status by remember { mutableStateOf("Очікує підключення") }
    var error by remember { mutableStateOf<String?>(null) }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Scaffold { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("AutoVPN Client", style = MaterialTheme.typography.headlineMedium)
                Text(status, color = MaterialTheme.colorScheme.secondary)
                Text(profileName, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("VLESS-посилання") },
                    minLines = 3,
                    maxLines = 6
                )
                Button(
                    onClick = {
                        try {
                            profileName = onSaveAndConnect(link)
                            status = "Запускаю VPN…"
                            error = null
                        } catch (e: Exception) {
                            error = e.message ?: "Не вдалося зберегти профіль"
                        }
                    },
                    enabled = link.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Зберегти та підключити") }

                OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
                    Text("Відключити VPN")
                }
                TextButton(onClick = {
                    onClear()
                    link = ""
                    profileName = "Профіль не вибрано"
                    status = "Профіль видалено"
                }) { Text("Видалити збережений профіль") }

                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                HorizontalDivider()
                Text(
                    "Профіль зберігається зашифрованим у Android Keystore. " +
                        "Підтримка першого етапу: VLESS + TCP + REALITY + Vision."
                )
            }
        }
    }
}
