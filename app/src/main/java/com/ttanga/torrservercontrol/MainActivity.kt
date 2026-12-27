package com.ttanga.torrservercontrol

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                var report by remember { mutableStateOf("Нажми «Проверить», чтобы определить root-доступ и состояние TorrServer.") }
                var checking by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text("TorrServer Control", style = MaterialTheme.typography.headlineMedium)
                        Text("Pixel · локальное управление", style = MaterialTheme.typography.bodyMedium)
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Text(report, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                enabled = !checking,
                                onClick = {
                                    scope.launch {
                                        checking = true
                                        report = withContext(Dispatchers.IO) { RootDiagnostics.check() }
                                        checking = false
                                    }
                                }
                            ) { Text(if (checking) "Проверка…" else "Проверить") }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Начальная сборка. Управление процессом добавим после проверки фактической команды запуска TorrServer.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

private object RootDiagnostics {
    fun check(): String = try {
        val process = ProcessBuilder(
            "su", "-c",
            "printf 'ROOT:'; id; printf '\\nTORRSERVER_PID:'; pidof TorrServer 2>/dev/null || true"
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        val exitCode = process.waitFor()
        if (exitCode == 0) output else "Команда завершилась с кодом $exitCode\n$output"
    } catch (error: Exception) {
        "Не удалось выполнить su: ${error.message}"
    }
}
