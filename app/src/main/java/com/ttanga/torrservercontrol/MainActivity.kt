package com.ttanga.torrservercontrol

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CONTROL_PATH = "/data/adb/torrserver-control/control.sh"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                var port by remember { mutableStateOf(prefs.getString("port", "8090") ?: "8090") }
                var useSocks5 by remember { mutableStateOf(prefs.getBoolean("use_socks5", true)) }
                var report by remember { mutableStateOf("Нажми «Обновить», чтобы проверить root и состояние TorrServer.") }
                var busy by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()

                suspend fun execute(action: String, configure: Boolean = true) {
                    if (busy) return
                    val parsedPort = port.toIntOrNull()
                    if (configure && (parsedPort == null || parsedPort !in 1..65535)) {
                        report = "Ошибка: порт должен быть числом от 1 до 65535."
                        return
                    }
                    busy = true
                    report = "Выполняется: $action…"
                    val result = withContext(Dispatchers.IO) {
                        try {
                            installControlScript()
                            if (configure) {
                                val configResult = rootCommand("configure $parsedPort ${if (useSocks5) 1 else 0}")
                                if (configResult.first != 0) return@withContext configResult
                            }
                            rootCommand(action)
                        } catch (e: Exception) {
                            -1 to "Ошибка: ${e.message}"
                        }
                    }
                    report = result.second
                    if (result.first == 0) {
                        prefs.edit().putString("port", port).putBoolean("use_socks5", useSocks5).apply()
                        if (action != "status") {
                            val refreshed = withContext(Dispatchers.IO) { rootCommand("status") }
                            report += "\n\n" + refreshed.second
                        }
                    }
                    busy = false
                }

                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("TorrServer Control", style = MaterialTheme.typography.headlineMedium)
                        Text("Pixel 6a · локальное управление через Magisk root")
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Настройки запуска", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = port,
                                    onValueChange = { value -> if (value.all(Char::isDigit) && value.length <= 5) port = value },
                                    label = { Text("Порт TorrServer") },
                                    supportingText = { Text("По умолчанию: 8090") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Использовать SOCKS5")
                                        Text("Xray · 127.0.0.1:10808 · tracker", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Switch(checked = useSocks5, onCheckedChange = { useSocks5 = it })
                                }
                                Text("Адрес сервера: 192.168.1.50 (фиксированный)", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text("Управление", style = MaterialTheme.typography.titleMedium)
                        Button(
                            enabled = !busy && (port.toIntOrNull() in 1..65535),
                            onClick = {
                                val selectedPort = port.toIntOrNull() ?: return@Button
                                val url = "http://127.0.0.1:$selectedPort/"
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    report = "Открываю админку: $url"
                                } catch (e: Exception) {
                                    report = "Не удалось открыть браузер: ${e.message}"
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Открыть админку") }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = !busy, onClick = { scope.launch { execute("start") } }) { Text("Запустить") }
                            Button(enabled = !busy, onClick = { scope.launch { execute("stop", configure = false) } }) { Text("Остановить") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = !busy, onClick = { scope.launch { execute("restart") } }) { Text("Перезапустить") }
                            Button(enabled = !busy, onClick = { scope.launch { execute("status", configure = false) } }) { Text("Обновить") }
                        }
                        Text("Автозапуск после загрузки", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(enabled = !busy, onClick = { scope.launch { execute("install-autostart") } }) { Text("Включить") }
                            Button(enabled = !busy, onClick = { scope.launch { execute("disable-autostart", configure = false) } }) { Text("Выключить") }
                        }
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Text(report, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            "При выключенном переключателе параметры proxyurl и proxymode не передаются. Настройки сохраняются при выполнении команды.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    private fun installControlScript() {
        val input = assets.open("torrserver-control.sh")
        val process = ProcessBuilder(
            "su", "-c",
            "mkdir -p /data/adb/torrserver-control && cat > $CONTROL_PATH && chmod 700 $CONTROL_PATH"
        ).start()
        input.use { source -> process.outputStream.use { target -> source.copyTo(target) } }
        val error = process.errorStream.bufferedReader().use { it.readText() }
        val exit = process.waitFor()
        if (exit != 0) throw IllegalStateException("Не удалось установить root-скрипт (код $exit): $error")
    }

    private fun rootCommand(command: String): Pair<Int, String> {
        val process = ProcessBuilder("su", "-c", "$CONTROL_PATH $command")
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        return process.waitFor() to output
    }
}
