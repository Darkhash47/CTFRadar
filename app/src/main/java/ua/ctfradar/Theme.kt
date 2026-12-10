package ua.ctfradar

import android.graphics.Color

/**
 * Theme colors. Everything is derived from three colors: background, text and accent.
 * Secondary text and lines are mixed from text and background, so any combination stays readable.
 */
class Pal(val bg: Int, val fg: Int, val accent: Int) {
    val dark: Boolean = luminance(bg) < 0.5
    val fg2: Int = mix(fg, bg, 0.33f)
    val fg3: Int = mix(fg, bg, 0.55f)
    val line: Int = mix(fg, bg, 0.80f)
    val ripple: Int = (fg and 0x00FFFFFF) or (if (dark) 0x22000000 else 0x18000000)
    val live: Int = 0xFFFF3B30.toInt()

    /** Text drawn on top of the accent color (filled buttons, badges, selected day). */
    val onAccent: Int = run {
        val candidates = listOf(bg, fg, 0xFF000000.toInt(), 0xFFFFFFFF.toInt())
        candidates.maxByOrNull { contrast(it, accent) } ?: bg
    }

    companion object {
        fun mix(a: Int, b: Int, t: Float): Int {
            fun ch(x: Int, y: Int) = (x + (y - x) * t).toInt().coerceIn(0, 255)
            return Color.rgb(
                ch(Color.red(a), Color.red(b)),
                ch(Color.green(a), Color.green(b)),
                ch(Color.blue(a), Color.blue(b))
            )
        }

        fun luminance(c: Int): Double {
            fun lin(v: Int): Double {
                val s = v / 255.0
                return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * lin(Color.red(c)) + 0.7152 * lin(Color.green(c)) + 0.0722 * lin(Color.blue(c))
        }

        fun contrast(a: Int, b: Int): Double {
            val la = luminance(a) + 0.05
            val lb = luminance(b) + 0.05
            return if (la > lb) la / lb else lb / la
        }

        /** Readable text color for a background: near-white on dark, near-black on light. */
        fun autoText(bg: Int): Int =
            if (luminance(bg) < 0.4) 0xFFF2F2F2.toInt() else 0xFF0A0A0A.toInt()
    }
}

data class ThemePreset(val key: String, val bg: Int, val fg: Int, val accent: Int) {
    fun pal() = Pal(bg, fg, accent)
}

object Themes {
    /** Values stored in the "theme" preference. */
    const val SYSTEM = 0
    const val LIGHT = 1
    const val DARK = 2
    const val PRESET_BASE = 10
    const val CUSTOM = 99

    private fun c(hex: Long) = hex.toInt()

    val light = ThemePreset("theme_light", c(0xFFF5F5F3), c(0xFF0A0A0A), c(0xFF0A0A0A))
    val dark = ThemePreset("theme_dark", c(0xFF0A0A0A), c(0xFFF2F2F2), c(0xFFF2F2F2))

    val presets = listOf(
        ThemePreset("th_terminal", c(0xFF050A06), c(0xFFD7F5DC), c(0xFF39FF6A)),
        ThemePreset("th_amber", c(0xFF0F0A04), c(0xFFFFE2B8), c(0xFFFFB000)),
        ThemePreset("th_neon", c(0xFF0B0716), c(0xFFF1E9FF), c(0xFFFF2E88)),
        ThemePreset("th_ice", c(0xFF08111A), c(0xFFE6F1FA), c(0xFF4FC3F7)),
        ThemePreset("th_paper", c(0xFFF3EEE3), c(0xFF1E1B16), c(0xFFC2410C)),
        ThemePreset("th_ruby", c(0xFF0D0606), c(0xFFF5E9E9), c(0xFFFF3B30)),
    )

    /** Swatches for the custom theme editor. */
    val bgSwatches = listOf(
        0xFF0A0A0A, 0xFF1C1C1C, 0xFF0B1220, 0xFF08111A, 0xFF0F1A14, 0xFF160B1E,
        0xFF1A0F0A, 0xFFF5F5F3, 0xFFFFFFFF, 0xFFF3EEE3, 0xFFE8F0F2, 0xFFFFF4E0,
    ).map { it.toInt() }

    val fgSwatches = listOf(
        0xFFF2F2F2, 0xFFFFFFFF, 0xFFD7F5DC, 0xFFFFE2B8, 0xFFE6F1FA, 0xFF0A0A0A, 0xFF1E1B16,
    ).map { it.toInt() }

    val accentSwatches = listOf(
        0xFFF2F2F2, 0xFF0A0A0A, 0xFF39FF6A, 0xFF2EE59D, 0xFF00E5FF, 0xFF4F8CFF,
        0xFFB388FF, 0xFFFF2E88, 0xFFFF3B30, 0xFFFF8A00, 0xFFFFB000, 0xFFFFE600,
    ).map { it.toInt() }

    fun hex(c: Int): String = String.format("#%06X", c and 0xFFFFFF)

    fun parseHex(s: String): Int? {
        val t = s.trim().removePrefix("#")
        if (t.length != 6 || !t.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return (0xFF000000.toInt()) or t.toInt(16)
    }
}
