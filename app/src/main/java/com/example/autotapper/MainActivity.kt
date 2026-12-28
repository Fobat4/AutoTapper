package com.example.autotapper

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private val vm by viewModels<MainViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(darkColorScheme(primary = Color(0xFF39FF88), onPrimary = Color.Black,
                background = Color(0xFF080A09), surfaceContainerHighest = Color(0xFF171A19))) {
                Surface(Modifier.fillMaxSize()) { Screen() }
            }
        }
    }

    private fun settings() = startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    private fun withService(f: (TapService) -> Unit) = TapService.instance.value?.let(f) ?: settings()

    @Composable
    private fun Block(title: String, body: @Composable ColumnScope.() -> Unit) =
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) { Text(title, color = MaterialTheme.colorScheme.primary); body() }
        }

    @Composable
    private fun Screen() {
        val c by vm.config.collectAsState()
        val service by TapService.instance.collectAsState()
        val run by TapService.run.collectAsState()
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("AUTO TAPPER", fontSize = 28.sp, color = MaterialTheme.colorScheme.primary)
            Text(if (run.active) "● Работает · нажатий: ${run.count}" else "Остановлено · нажатий: ${run.count}")
            if (service == null) Button(::settings) { Text("Включить службу Auto Tapper") }

            Block("ТОЧКИ") {
                listOf(true to c.a, false to c.b).forEach { (first, p) ->
                    val n = if (first) "A" else "B"
                    Text("Точка $n: ${p ?: "не выбрана"}")
                    Row {
                        TextButton({ withService { it.overlay.pick(first); moveTaskToBack(true) } }) { Text("Выбрать точку $n") }
                        TextButton({ service?.stop(); vm.update { if (first) it.copy(a = null) else it.copy(b = null) } }) { Text("Сброс") }
                    }
                }
                var preview by remember(service) { mutableStateOf(service?.overlay?.previews ?: true) }
                Row { Text("Маркеры A и B  "); Switch(preview, { preview = it; service?.overlay?.previews = it }) }
            }

            Block("СКОРОСТЬ (применяется при START)") {
                var value by remember(c.interval) { mutableFloatStateOf(c.interval.toFloat()) }
                var text by remember(c.interval) { mutableStateOf(c.interval.toString()) }
                Text("${(value.toLong() + 50) / 100 * 100} мс", fontSize = 24.sp)
                Slider(value, { value = it }, valueRange = 100f..10000f,
                    onValueChangeFinished = { vm.update { it.copy(interval = value.toLong()) } })
                Row {
                    OutlinedTextField(text, { text = it.filter(Char::isDigit).take(5) }, Modifier.weight(1f),
                        label = { Text("мс, 100–10000") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    TextButton({ text.toLongOrNull()?.let { v ->
                        vm.update { it.copy(interval = v) }
                        value = v.coerceIn(100, 10000).toFloat()
                    } }) { Text("OK") }
                }
                Row { listOf(100L, 500L, 1000L, 5000L).forEach { v ->
                    TextButton({ vm.update { it.copy(interval = v) } }) { Text("$v") }
                } }
            }

            Block("РЕЖИМ") {
                Row {
                    FilterChip(!c.reverse, { vm.update { it.copy(reverse = false) } }, { Text("A → B") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(c.reverse, { vm.update { it.copy(reverse = true) } }, { Text("B → A") })
                }
                Row { Text("Ограничить число нажатий  "); Switch(c.limited, { v -> vm.update { it.copy(limited = v) } }) }
                AnimatedVisibility(c.limited) {
                    var n by remember { mutableStateOf(c.limit.toString()) }
                    OutlinedTextField(n, { t ->
                        n = t.filter(Char::isDigit).take(7)
                        n.toIntOrNull()?.let { v -> vm.update { it.copy(limit = v) } }
                    }, label = { Text("Сколько нажатий") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            }

            Button({ withService { it.overlay.show(true); moveTaskToBack(true) } },
                Modifier.fillMaxWidth().height(64.dp)) { Text("START — открыть панель", fontSize = 20.sp) }
            TextButton({ service?.stop(); service?.overlay?.show(false) }) { Text("Остановить и скрыть панель") }
            TextButton({ service?.stop(); vm.update { Config() } }) { Text("Сбросить все настройки") }
            TextButton({ service?.disableSelf() }) { Text("Отключить службу (отозвать доступ)") }
        }
    }
}
