package com.example.timecode

import androidx.compose.ui.graphics.Color

enum class FrameRate(
    val label: String,
    val nominal: Int,
    val realFps: Double,
    val supportsDropFrame: Boolean
) {
    FPS_23_976("23.976", 24, 24000.0 / 1001.0, false),
    FPS_24("24", 24, 24.0, false),
    FPS_25("25", 25, 25.0, false),
    FPS_29_97("29.97", 30, 30000.0 / 1001.0, true),
    FPS_30("30", 30, 30.0, false),
    FPS_50("50", 50, 50.0, false),
    FPS_59_94("59.94", 60, 60000.0 / 1001.0, true),
    FPS_60("60", 60, 60.0, false);
    override fun toString() = label
}

enum class PlaybackSpeed(val mult: Double, val label: String) {
    NORMAL(1.0, "1x"), HALF(0.5, "0.5x"), DOUBLE(2.0, "2x"),
    TEN(10.0, "10x"), SIXTY(60.0, "60x")
}

enum class BackgroundColor(val color: Color, val label: String) {
    BLACK(Color.Black, "Чёрный"),
    DARK_GRAY(Color(0xFF161616), "Графит"),
    DARK_BLUE(Color(0xFF00152B), "Тёмно-синий"),
    WHITE(Color.White, "Белый")
}

enum class ForegroundColor(val color: Color, val label: String) {
    GREEN(Color(0xFF00FF66), "Зелёный"),
    RED(Color(0xFFFF2222), "Красный"),
    AMBER(Color(0xFFFFB000), "Янтарный"),
    WHITE(Color.White, "Белый")
}

object TimecodeUtils {
    fun framesToTimecode(frames: Long, nominal: Int, df: Boolean): String {
        var n = frames
        if (df) {
            val drop = if (nominal == 60) 4 else 2
            val framesPer10Min = nominal * 600 - drop * 9
            val framesPerMin = nominal * 60 - drop
            val d = n / framesPer10Min
            val m = n % framesPer10Min
            n = if (m > drop) {
                n + drop * 9 * d + drop * ((m - drop) / framesPerMin)
            } else {
                n + drop * 9 * d
            }
        }
        val f = (n % nominal).toInt()
        val s = ((n / nominal) % 60).toInt()
        val mi = ((n / (nominal.toLong() * 60)) % 60).toInt()
        val h = ((n / (nominal.toLong() * 3600)) % 24).toInt()
        val sep = if (df) ';' else ':'
        return "%02d:%02d:%02d$sep%02d".format(h, mi, s, f)
    }

    fun timecodeToFrames(tc: String, nominal: Int, df: Boolean): Long {
        val clean = tc.trim().replace(';', ':')
        val parts = clean.split(":")
        if (parts.size != 4) return 0
        val h = parts[0].toIntOrNull() ?: 0
        val m = parts[1].toIntOrNull() ?: 0
        val s = parts[2].toIntOrNull() ?: 0
        val f = parts[3].toIntOrNull() ?: 0
        val totalMin = h * 60 + m
        val base = (h * 3600L + m * 60L + s) * nominal + f
        return if (df) {
            val drop = if (nominal == 60) 4 else 2
            base - drop.toLong() * (totalMin - totalMin / 10)
        } else base
    }

    fun formatInput(digits: String, df: Boolean): String {
        if (digits.length != 8) return digits
        val sep = if (df) ';' else ':'
        return "${digits.substring(0,2)}:${digits.substring(2,4)}:${digits.substring(4,6)}$sep${digits.substring(6,8)}"
    }

    fun extractDigits(tc: String): String = tc.filter { it.isDigit() }.take(8)
}

class TimecodeEngine {
    private var startNanos: Long = System.nanoTime()
    private var startFrames: Long = 0L
    private var pausedNanos: Long = 0L
    private var running: Boolean = false

    var fps: FrameRate = FrameRate.FPS_25
    var dropFrame: Boolean = false
    var speed: Double = 1.0

    fun configure(fps: FrameRate, df: Boolean, startTc: String) {
        this.fps = fps
        this.dropFrame = df
        this.startFrames = TimecodeUtils.timecodeToFrames(startTc, fps.nominal, df)
        reset()
    }

    fun start() {
        if (!running) {
            startNanos = System.nanoTime()
            pausedNanos = 0L
            running = true
        }
    }

    fun stop() {
        if (running) {
            pausedNanos = System.nanoTime() - startNanos
            running = false
        }
    }

    fun reset() {
        startNanos = System.nanoTime()
        pausedNanos = 0L
    }

    fun currentFrames(): Long {
        val elapsedNs = if (running) System.nanoTime() - startNanos else pausedNanos
        val elapsedSec = elapsedNs / 1_000_000_000.0 * speed
        return startFrames + (elapsedSec * fps.realFps).toLong()
    }

    fun currentTimecode(): String = TimecodeUtils.framesToTimecode(currentFrames(), fps.nominal, dropFrame)
}
