package com.nexus.connect.rgb

import com.nexus.connect.themes.ControllerTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class RgbMode(val key: String, val displayName: String) {
    OFF("off", "Off"),
    CYCLE("cycle", "RGB cycle"),
    BREATHING("breathing", "Breathing"),
    STATIC("static", "Static color"),
    REACTIVE("reactive", "Reactive");

    companion object {
        fun fromKey(key: String?): RgbMode = entries.firstOrNull { it.key == key } ?: CYCLE
    }
}

data class RgbSettings(
    val enabled: Boolean = true,
    val mode: RgbMode = RgbMode.CYCLE,
    val speed: Float = 0.5f,
    val brightness: Float = 0.85f,
    val colorA: Long = 0xFF00E5FFL,
    val colorB: Long = 0xFFFF3DF2L
) {
    /** True when the canvas should keep animating without new input. */
    val animates: Boolean
        get() = enabled && (mode == RgbMode.CYCLE || mode == RgbMode.BREATHING)
}

/** Pure-Kotlin ARGB helpers so RGB behavior is testable on the JVM. */
object RgbEngine {
    fun argb(a: Int, r: Int, g: Int, b: Int): Long =
        ((a.coerceIn(0, 255).toLong() shl 24) or
            (r.coerceIn(0, 255).toLong() shl 16) or
            (g.coerceIn(0, 255).toLong() shl 8) or
            b.coerceIn(0, 255).toLong()) and 0xFFFFFFFFL

    fun alpha(color: Long): Int = ((color ushr 24) and 0xFF).toInt()
    fun red(color: Long): Int = ((color ushr 16) and 0xFF).toInt()
    fun green(color: Long): Int = ((color ushr 8) and 0xFF).toInt()
    fun blue(color: Long): Int = (color and 0xFF).toInt()

    fun withAlpha(color: Long, alpha: Float): Long =
        argb((alpha.coerceIn(0f, 1f) * 255f).roundToInt(), red(color), green(color), blue(color))

    fun scale(color: Long, factor: Float, keepAlpha: Boolean = true): Long {
        val f = factor.coerceIn(0f, 2f)
        val a = if (keepAlpha) alpha(color) else (255f * factor).roundToInt().coerceIn(0, 255)
        return argb(a, (red(color) * f).roundToInt(), (green(color) * f).roundToInt(), (blue(color) * f).roundToInt())
    }

    fun lerp(from: Long, to: Long, fraction: Float): Long {
        val f = fraction.coerceIn(0f, 1f)
        return argb(
            (alpha(from) + (alpha(to) - alpha(from)) * f).roundToInt(),
            (red(from) + (red(to) - red(from)) * f).roundToInt(),
            (green(from) + (green(to) - green(from)) * f).roundToInt(),
            (blue(from) + (blue(to) - blue(from)) * f).roundToInt()
        )
    }

    fun hsvToArgb(hueDegrees: Float, saturation: Float, value: Float, alpha: Int = 255): Long {
        val h = ((hueDegrees % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - kotlin.math.abs(((h / 60f) % 2f) - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return argb(alpha, ((r1 + m) * 255f).roundToInt(), ((g1 + m) * 255f).roundToInt(), ((b1 + m) * 255f).roundToInt())
    }

    fun hueOf(color: Long): Float {
        val r = red(color) / 255f
        val g = green(color) / 255f
        val b = blue(color) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        if (delta < 0.0001f) return 0f
        val hue = when (max) {
            r -> 60f * (((g - b) / delta) % 6f)
            g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        return ((hue % 360f) + 360f) % 360f
    }

    fun saturationOf(color: Long): Float {
        val max = maxOf(red(color), green(color), blue(color)) / 255f
        val min = minOf(red(color), green(color), blue(color)) / 255f
        return if (max <= 0.0001f) 0f else (max - min) / max
    }

    fun valueOf(color: Long): Float = maxOf(red(color), green(color), blue(color)) / 255f

    /** Accent color for the current lighting mode at a moment in time. */
    fun colorAt(settings: RgbSettings, theme: ControllerTheme, timeMs: Long, reactive: Float = 0f): Long {
        if (!settings.enabled || settings.mode == RgbMode.OFF) return theme.accent
        val speed = settings.speed.coerceIn(0f, 1f)
        val brightness = settings.brightness.coerceIn(0.05f, 1f)
        val seconds = timeMs / 1000.0
        return when (settings.mode) {
            RgbMode.STATIC -> scale(settings.colorA, brightness)
            RgbMode.CYCLE -> {
                val hue = ((seconds * (0.08 + speed * 0.32)) % 1.0).toFloat() * 360f
                hsvToArgb(hue, 0.80f, brightness)
            }
            RgbMode.BREATHING -> {
                val blend = (0.5 + 0.5 * sin(seconds * (0.6 + speed * 2.4))).toFloat()
                val base = lerp(settings.colorA, settings.colorB, blend)
                val pulse = (0.60 + 0.40 * (0.5 + 0.5 * sin(seconds * (1.6 + speed * 4.0) + PI / 2))).toFloat()
                scale(base, brightness * pulse)
            }
            RgbMode.REACTIVE -> {
                val base = scale(theme.accent, brightness * 0.42f)
                val phase = (0.5 + 0.5 * sin(seconds * (0.5 + speed * 2.0))).toFloat()
                val hot = scale(lerp(settings.colorA, settings.colorB, phase), brightness)
                lerp(base, hot, reactive.coerceIn(0f, 1f))
            }
            RgbMode.OFF -> theme.accent
        }
    }

    /** Soft helper for the subtle ambient glow around analog sticks. */
    fun glowAlpha(settings: RgbSettings, timeMs: Long): Float {
        if (!settings.enabled || settings.mode == RgbMode.OFF) return 0.35f
        val pulse = (0.5 + 0.5 * cos(timeMs / 1000.0 * (0.8 + settings.speed * 2.2))).toFloat()
        return (0.25f + 0.25f * pulse) * settings.brightness.coerceIn(0.2f, 1f)
    }
}
