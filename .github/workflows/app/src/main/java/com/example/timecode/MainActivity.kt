package com.example.timecode

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color

data class TimecodeSettings(
    val fps: FrameRate = FrameRate.FPS_25,
    val dropFrame: Boolean = false,
    val startTimecode: String = "10:00:00:00",
    val autoStart: Boolean = false,
    val keepScreenOn: Boolean = true,
    val background: BackgroundColor = BackgroundColor.BLACK,
    val foreground: ForegroundColor = ForegroundColor.GREEN,
    val speed: PlaybackSpeed = PlaybackSpeed.NORMAL,
    val udpEnabled: Boolean = false,
    val udpPort: Int = 9000
)

fun loadSettings(p: SharedPreferences): TimecodeSettings = TimecodeSettings(
    fps = FrameRate.values().find { it.name == p.getString("fps", null) } ?: FrameRate.FPS_25,
    dropFrame = p.getBoolean("df", false),
    startTimecode = p.getString("stc", "10:00:00:00") ?: "10:00:00:00",
    autoStart = p.getBoolean("autostart", false),
    keepScreenOn = p.getBoolean("keep", true),
    background = BackgroundColor.values().find { it.name == p.getString("bg", null) } ?: BackgroundColor.BLACK,
    foreground = ForegroundColor.values().find { it.name == p.getString("fg", null) } ?: ForegroundColor.GREEN,
    speed = PlaybackSpeed.values().find { it.name == p.getString("sp", null) } ?: PlaybackSpeed.NORMAL,
    udpEnabled = p.getBoolean("udp", false),
    udpPort = p.getInt("port", 9000)
)

fun saveSettings(p: SharedPreferences, s: TimecodeSettings) {
    p.edit()
        .putString("fps", s.fps.name).putBoolean("df", s.dropFrame)
        .putString("stc", s.startTimecode).putBoolean("autostart", s.autoStart)
        .putBoolean("keep", s.keepScreenOn).putString("bg", s.background.name)
        .putString("fg", s.foreground.name).putString("sp", s.speed.name)
        .putBoolean("udp", s.udpEnabled).putInt("port", s.udpPort).apply()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) { App() }
        }
    }
}

@Composable
fun App() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("tc_prefs", Context.MODE_PRIVATE) }

    var settings by remember { mutableStateOf(loadSettings(prefs)) }
    var showSettings by remember { mutableStateOf(false) }
    var showSetTc by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var timecodeText by remember { mutableStateOf(settings.startTimecode) }
    val engine = remember { TimecodeEngine() }

    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(Unit) {
        engine.speed = settings.speed.mult
        engine.configure(settings.fps, settings.dropFrame && settings.fps.supportsDropFrame, settings.startTimecode)
        timecodeText = engine.currentTimecode()
        if (settings.autoStart) { engine.start(); running = true }
    }

    LaunchedEffect(settings) { saveSettings(prefs, settings) }

    LaunchedEffect(settings.fps, settings.dropFrame, settings.speed) {
        engine.speed = settings.speed.mult
        engine.configure(settings.fps, settings.dropFrame && settings.fps.supportsDropFrame, settings.startTimecode)
        timecodeText = engine.currentTimecode()
    }

    LaunchedEffect(running) { if (running) engine.start() else engine.stop() }

    LaunchedEffect(running, settings.fps, settings.dropFrame) {
        while (running) {
            withFrameNanos { if (running) timecodeText = engine.currentTimecode() }
        }
    }

    if (settings.udpEnabled) {
        UdpReceiver(settings.udpPort) { cmd ->
            when (cmd.type) {
                UdpCmd.Type.SET -> {
                    engine.configure(settings.fps, settings.dropFrame && settings.fps.supportsDropFrame, cmd.tc)
                    timecodeText = engine.currentTimecode()
                }
                UdpCmd.Type.START -> { engine.start(); running = true }
                UdpCmd.Type.STOP -> { engine.stop(); running = false }
                UdpCmd.Type.RESET -> {
                    engine.configure(settings.fps, settings.dropFrame && settings.fps.supportsDropFrame, settings.startTimecode)
                    timecodeText = engine.currentTimecode()
                }
            }
        }
    }

    var wallClock by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            val c = java.util.Calendar.getInstance()
            wallClock = String.format("%02d:%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE), c.get(java.util.Calendar.SECOND))
            delay(500)
        }
    }

    if (showSettings) {
        SettingsScreen(settings, onSettingsChange = { settings = it }, onDismiss = { showSettings = false })
    } else {
        TimecodeScreen(
            timecode = timecodeText, running = running, settings = settings, wallClock = wallClock,
            onStartStop = {
                if (running) { engine.stop(); running = false }
                else { engine.configure(settings.fps, settings.dropFrame && settings.fps.supportsDropFrame, timecodeText); engine.start(); running = true }
            },
            onReset = {
                engine.configure(settings.fps, settings.dropFrame && settings.fps.supportsDropFrame, settings.startTimecode)
                timecodeText = engine.currentTimecode(); running = false; engine.stop()
            },
            onSetTc = { showSetTc = true }, onOpenSettings = { showSettings = true }
        )
    }

    if (showSetTc) {
        SetTimecodeDialog(
            initial = timecodeText, df = settings.dropFrame && settings.fps.supportsDropFrame, nominal = settings.fps.nominal,
            onConfirm = { tc ->
                timecodeText = tc
                engine.configure(settings.fps, settings.dropFrame && settings.fps.supportsDropFrame, tc)
                engine.reset(); showSetTc = false
            },
            onDismiss = { showSetTc = false }
        )
    }
}
