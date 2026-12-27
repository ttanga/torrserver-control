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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
                var useSocks5 by remember { mutableStateOf(prefs.getBoolean("use_socks5", false)) }
                var serverRunning by remember { mutableStateOf<Boolean?>(null) }
                var autostartEnabled by remember { mutableStateOf(false) }
                var report by remember { mutableStateOf("Подготавливаю управление TorrServer…") }
                var busy by remember { mutableStateOf(true) }
                var scriptReady by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()

                fun updateStatus(output: String) {
                    output.lineSequence().forEach { line ->
                        when (line.trim()) {
                            "STATE: running" -> serverRunning = true
                            "STATE: stopped" -> serverRunning = false
                            "AUTOSTART: enabled" -> autostartEnabled = true
                            "AUTOSTART: disabled" -> autostartEnabled = false
                        }
                    }
                }

                suspend fun execute(command: String): Pair<Int, String> {
                    return withContext(Dispatchers.IO) {
                        try {
                            rootCommand(command)
                        } catch (e: Exception) {
                            -1 to "Ошибка выполнения root-команды: ${e.message}"
                        }
                    }
                }

                suspend fun runCommand(command: String, progress: String): Pair<Int, String> {
                    if (busy || !scriptReady) return 1 to "Управление ещё подготавливается."
                    busy = true
                    report = progress
                    val result = execute(command)
                    updateStatus(result.second)
                    report = result.second
                    busy = false
                    if (result.first == 0) {
                        prefs.edit()
                            .putString("port", port)
                            .putBoolean("use_socks5", useSocks5)
                            .apply()
                    }
                    return result
                }

                LaunchedEffect(Unit) {
                    try {
                        withContext(Dispatchers.IO) { installControlScript() }
                        scriptReady = true
                        val initial = execute("status")
                        if (initial.first == 0) {
                            updateStatus(initial.second)
                            report = "Состояние обновлено."
                        } else {
                            report = initial.second
                        }
                    } catch (e: Exception) {
                        report = "Не удалось подготовить управление: ${e.message}"
                    } finally {
                        busy = false
                    }

                    while (true) {
                        delay(5000)
                        if (scriptReady && !busy) {
                            val status = execute("status")
                            if (status.first == 0) updateStatus(status.second)
                        }
                    }
                }

                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("TorrServer Control", style = MaterialTheme.typography.headlineMedium)
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(18.dp),
                                    shape = CircleShape,
                                    color = when (serverRunning) {
                                        true -> Color(0xFF2EAD62)
                                        false -> Color(0xFFD94A45)
                                        null -> Color(0xFF9E9E9E)
                                    }
                                ) {}
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        when (serverRunning) {
                                            true -> "TorrServer запущен"
                                            false -> "TorrServer остановлен"
                                            null -> "Состояние неизвестно"
                                        },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(report, style = MaterialTheme.typography.bodySmall)
                                }
                                if (busy) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        }

                        Button(
                            enabled = !busy && scriptReady && serverRunning != null &&
                                (port.toIntOrNull() in 1..65535),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val selectedPort = port.toIntOrNull() ?: return@Button
                                val socks = if (useSocks5) 1 else 0
                                val command = "toggle $selectedPort $socks"
                                val progress = if (serverRunning == true) {
                                    "Останавливаю TorrServer…"
                                } else {
                                    "Запускаю TorrServer…"
                                }
                                scope.launch { runCommand(command, progress) }
                            }
                        ) {
                            Text(
                                when {
                                    busy -> "Выполняется…"
                                    serverRunning == true -> "Остановить TorrServer"
                                    serverRunning == false -> "Запустить TorrServer"
                                    else -> "Определяю состояние…"
                                }
                            )
                        }

                        Button(
                            enabled = !busy && scriptReady && (port.toIntOrNull() in 1..65535),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val selectedPort = port.toIntOrNull() ?: return@Button
                                val url = "http://127.0.0.1:$selectedPort/"
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    report = "Открываю локальную админку: $url"
                                } catch (e: Exception) {
                                    report = "Не удалось открыть браузер: ${e.message}"
                                }
                            }
                        ) { Text("Открыть админку") }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Настройки", style = MaterialTheme.typography.titleLarge)
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = port,
                                    onValueChange = { value ->
                                        if (value.all(Char::isDigit) && value.length <= 5) port = value
                                    },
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
                                    Switch(
                                        checked = useSocks5,
                                        enabled = !busy,
                                        onCheckedChange = { useSocks5 = it }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Автозапуск", style = MaterialTheme.typography.titleLarge)
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Запускать после загрузки Android")
                                    Text("Через Magisk service.d", style = MaterialTheme.typography.bodySmall)
                                }
                                Switch(
                                    checked = autostartEnabled,
                                    enabled = !busy && scriptReady,
                                    onCheckedChange = { checked ->
                                        scope.launch {
                                            runCommand(
                                                if (checked) "install-autostart" else "disable-autostart",
                                                if (checked) "Включаю автозапуск…" else "Отключаю автозапуск…"
                                            )
                                        }
                                    }
                                )
                            }
                        }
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
        ).redirectErrorStream(true).start()
        input.use { source -> process.outputStream.use { target -> source.copyTo(target) } }
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val exit = process.waitFor()
        if (exit != 0) throw IllegalStateException("Не удалось установить root-скрипт (код $exit): $output")
    }

    private fun rootCommand(command: String): Pair<Int, String> {
        val process = ProcessBuilder("su", "-c", "$CONTROL_PATH $command")
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        return process.waitFor() to output
    }
}
