package com.example.timecode

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import java.net.DatagramPacket
import java.net.DatagramSocket

@Composable
fun TimecodeScreen(
    timecode: String, running: Boolean, settings: TimecodeSettings, wallClock: String,
    onStartStop: () -> Unit, onReset: () -> Unit, onSetTc: () -> Unit, onOpenSettings: () -> Unit
) {
    val bg = settings.background.color
    val fg = if (running) settings.foreground.color else settings.foreground.color.copy(alpha = 0.45f)

    Box(Modifier.fillMaxSize().background(bg)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth.value
            val h = maxHeight.value
            val sizeByW = w / 7.0f
            val sizeByH = h / 1.4f
            val sz = minOf(sizeByW, sizeByH).coerceAtLeast(24f)
            Text(
                text = timecode, color = fg, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                fontSize = sz.sp, maxLines = 1, modifier = Modifier.align(Alignment.Center)
            )
        }

        Row(Modifier.fillMaxWidth().padding(16.dp).align(Alignment.TopCenter), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "${settings.fps.label}${if (settings.dropFrame && settings.fps.supportsDropFrame) " DF" else ""}" + (if (settings.speed != PlaybackSpeed.NORMAL) "  ${settings.speed.label}" else ""),
                color = fg.copy(alpha = 0.6f), fontFamily = FontFamily.Monospace, fontSize = 14.sp
            )
            Text("wall $wallClock", color = fg.copy(alpha = 0.4f), fontFamily = FontFamily.Monospace, fontSize = 14.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (settings.udpEnabled) { Box(Modifier.size(8.dp).background(Color(0xFF00AAFF), CircleShape)); Spacer(Modifier.width(4.dp)) }
                if (running) {
                    Box(Modifier.size(10.dp).background(Color.Red, CircleShape)); Spacer(Modifier.width(6.dp))
                    Text("RUN", color = Color.Red, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
                } else Text("STOP", color = fg.copy(alpha = 0.6f), fontFamily = FontFamily.Monospace, fontSize = 14.sp)
            }
        }

        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onStartStop, modifier = Modifier.weight(1f)) { Text(if (running) "STOP" else "START") }
            Button(onClick = onReset, modifier = Modifier.weight(1f)) { Text("RESET") }
            Button(onClick = onSetTc, modifier = Modifier.weight(1f)) { Text("SET") }
            Button(onClick = onOpenSettings, modifier = Modifier.weight(1f)) { Text("⚙") }
        }
    }
}

@Composable
fun SetTimecodeDialog(
    initial: String, df: Boolean, nominal: Int, onConfirm: (String) -> Unit, onDismiss: () -> Unit
) {
    var digits by remember { mutableStateOf(TimecodeUtils.extractDigits(initial)) }
    val sep = if (df) ';' else ':'
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Установить таймкод") },
        text = {
            Column {
                OutlinedTextField(
                    value = if (digits.length == 8) TimecodeUtils.formatInput(digits, df) else digits,
                    onValueChange = { digits = it.filter { ch -> ch.isDigit() }.take(8) },
                    label = { Text("HH:MM:SS${sep}FF") }, placeholder = { Text("10:00:00${sep}00") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true
                )
                if (digits.length == 8) {
                    val h = digits.substring(0, 2).toInt(); val m = digits.substring(2, 4).toInt()
                    val s = digits.substring(4, 6).toInt(); val f = digits.substring(6, 8).toInt()
                    if (h >= 24 || m >= 60 || s >= 60 || f >= nominal) Text("Некорректный таймкод", color = Color.Red, fontSize = 12.sp)
                }
            }
        },
        confirmButton = { TextButton(enabled = digits.length == 8, onClick = { onConfirm(TimecodeUtils.formatInput(digits, df)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: TimecodeSettings, onSettingsChange: (TimecodeSettings) -> Unit, onDismiss: () -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text("Настройки") }, navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Default.ArrowBack, contentDescription = null) } }) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Text("Частота кадров", fontWeight = FontWeight.Bold, fontSize = 18.sp); Spacer(Modifier.height(6.dp))
                FlowRowSimple(options = FrameRate.values().toList(), selected = settings.fps, label = { it.label }) { fps ->
                    onSettingsChange(settings.copy(fps = fps, dropFrame = if (fps.supportsDropFrame) settings.dropFrame else false))
                }
            }
            if (settings.fps.supportsDropFrame) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = settings.dropFrame, onCheckedChange = { onSettingsChange(settings.copy(dropFrame = it)) }); Spacer(Modifier.width(12.dp)); Text("Drop Frame (${if (settings.dropFrame) ";" else ":"})")
                    }
                }
            }
            item {
                Text("Стартовый таймкод", fontWeight = FontWeight.Bold, fontSize = 18.sp); Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = settings.startTimecode, onValueChange = { onSettingsChange(settings.copy(startTimecode = it)) }, label = { Text("HH:MM:SS:FF") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = settings.autoStart, onCheckedChange = { onSettingsChange(settings.copy(autoStart = it)) }); Spacer(Modifier.width(12.dp)); Text("Автозапуск при открытии")
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = settings.keepScreenOn, onCheckedChange = { onSettingsChange(settings.copy(keepScreenOn = it)) }); Spacer(Modifier.width(12.dp)); Text("Не гасить экран")
                }
            }
            item {
                Text("Скорость (тест дрейфа)", fontWeight = FontWeight.Bold, fontSize = 18.sp); Spacer(Modifier.height(6.dp))
                FlowRowSimple(options = PlaybackSpeed.values().toList(), selected = settings.speed, label = { it.label }) { sp -> onSettingsChange(settings.copy(speed = sp)) }
            }
            item {
                Text("Фон", fontWeight = FontWeight.Bold, fontSize = 16.sp); Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BackgroundColor.values().forEach { bg -> ColorChip(color = bg.color, selected = settings.background == bg, label = bg.label) { onSettingsChange(settings.copy(background = bg)) } }
                }
            }
            item {
                Text("Цвет текста", fontWeight = FontWeight.Bold, fontSize = 16.sp); Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ForegroundColor.values().forEach { fg -> ColorChip(color = fg.color, selected = settings.foreground == fg, label = fg.label) { onSettingsChange(settings.copy(foreground = fg)) } }
                }
            }
            item {
                Text("Сетевой вход (UDP)", fontWeight = FontWeight.Bold, fontSize = 18.sp); Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = settings.udpEnabled, onCheckedChange = { onSettingsChange(settings.copy(udpEnabled = it)) }); Spacer(Modifier.width(12.dp)); Text("Принимать команды по UDP")
                }
                if (settings.udpEnabled) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = settings.udpPort.toString(), onValueChange = { v -> v.toIntOrNull()?.takeIf { it in 1..65535 }?.let { onSettingsChange(settings.copy(udpPort = it)) } }, label = { Text("Порт") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    Text("Формат: SET 01:00:00:00, START, STOP, RESET", fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
fun ColorChip(color: Color, selected: Boolean, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(color).border(width = if (selected) 3.dp else 1.dp, color = if (selected) Color(0xFF4CAF50) else Color.Gray, shape = CircleShape).clickable { onClick() })
        Spacer(Modifier.height(4.dp)); Text(label, fontSize = 10.sp)
    }
}

@Composable
fun <T> FlowRowSimple(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { item ->
                    val isSel = item == selected
                    Surface(color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(20.dp), modifier = Modifier.clickable { onSelect(item) }) {
                        Text(label(item), modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

data class UdpCmd(val type: Type, val tc: String = "") { enum class Type { SET, START, STOP, RESET } }

@Composable
fun UdpReceiver(port: Int, onCmd: (UdpCmd) -> Unit) {
    LaunchedEffect(port) {
        try {
            DatagramSocket(port).use { socket ->
                val buf = ByteArray(256)
                while (isActive) {
                    val pkt = DatagramPacket(buf, buf.size); socket.receive(pkt)
                    val text = String(pkt.data, 0, pkt.length).trim(); parseCmd(text)?.let { onCmd(it) }
                }
            }
        } catch (_: Exception) {}
    }
}

private fun parseCmd(raw: String): UdpCmd? {
    val t = raw.trim(); if (t.isEmpty()) return null; val up = t.uppercase()
    return when {
        up == "START" || up == "RUN" -> UdpCmd(UdpCmd.Type.START)
        up == "STOP" -> UdpCmd(UdpCmd.Type.STOP)
        up == "RESET" -> UdpCmd(UdpCmd.Type.RESET)
        up.startsWith("SET ") -> { val tc = t.substring(4).trim(); if (isTc(tc)) UdpCmd(UdpCmd.Type.SET, tc) else null }
        isTc(t) -> UdpCmd(UdpCmd.Type.SET, t)
        else -> null
    }
}
private fun isTc(s: String): Boolean = Regex("""^\d{2}:\d{2}:\d{2}[:;]\d{2}$""").matches(s)
