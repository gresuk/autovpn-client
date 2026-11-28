package com.gresuk.autovpnclient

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
import com.gresuk.autovpnclient.profile.VlessUriParser

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AutoVpnScreen() }
    }
}

@Composable
private fun AutoVpnScreen() {
    var link by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Ядро VPN ще не підключене") }
    var profileName by remember { mutableStateOf("Сервер не вибрано") }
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
                    onValueChange = { link = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("VLESS-посилання") },
                    minLines = 3
                )
                Button(
                    onClick = {
                        when (val parsed = VlessUriParser.parse(link)) {
                            is ProfileParseResult.Success -> {
                                profileName = parsed.profile.name
                                error = null
                                status = "Посилання перевірено. VPN-ядро ще не інтегроване."
                            }
                            is ProfileParseResult.Error -> error = parsed.reason
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Перевірити конфігурацію") }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                HorizontalDivider()
                Text("Підключення стане доступним після інтеграції libXray та Android VpnService.")
            }
        }
    }
}
