package app.hued.ui.main

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/** How one palette's mood differs from an earlier one. */
enum class Comparison { WARMER, COOLER, BRIGHTER, SOFTER, SIMILAR }

/** Pure colour arithmetic shared by the home screen, the colour sheet and the year recap. */
object PaletteMath {

    /** How far a colour leans warm (positive) or cool (negative): red minus blue. */
    fun warmth(colors: List<Color>): Float =
        if (colors.isEmpty()) 0f else colors.map { it.red - it.blue }.average().toFloat()

    /** Mean HSL saturation, 0 (all grey) to 1 (all vivid). */
    fun vividness(colors: List<Color>): Float =
        if (colors.isEmpty()) 0f else colors.map { saturation(it) }.average().toFloat()

    private fun saturation(c: Color): Float {
        val max = maxOf(c.red, c.green, c.blue)
        val min = minOf(c.red, c.green, c.blue)
        val delta = max - min
        if (delta == 0f) return 0f
        val lightness = (max + min) / 2f
        return delta / (1f - abs(2f * lightness - 1f)).coerceAtLeast(0.0001f)
    }

    /**
     * The one difference worth mentioning between [now] and [then]: temperature first, since it
     * is what people notice, then how vivid the colours are.
     */
    fun compare(now: List<Color>, then: List<Color>): Comparison {
        if (now.isEmpty() || then.isEmpty()) return Comparison.SIMILAR
        val warmthShift = warmth(now) - warmth(then)
        val vividShift = vividness(now) - vividness(then)
        return when {
            warmthShift > 0.08f -> Comparison.WARMER
            warmthShift < -0.08f -> Comparison.COOLER
            vividShift > 0.08f -> Comparison.BRIGHTER
            vividShift < -0.08f -> Comparison.SOFTER
            else -> Comparison.SIMILAR
        }
    }

    /** CIELAB coordinates of an sRGB colour (D65). */
    fun toLab(c: Color): FloatArray {
        fun linear(v: Float): Double =
            if (v <= 0.04045f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        val r = linear(c.red)
        val g = linear(c.green)
        val b = linear(c.blue)
        val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
        val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
        val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
        fun f(t: Double): Double = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116.0
        val fx = f(x)
        val fy = f(y)
        val fz = f(z)
        return floatArrayOf((116.0 * fy - 16.0).toFloat(), (500.0 * (fx - fy)).toFloat(), (200.0 * (fy - fz)).toFloat())
    }

    /** Perceptual distance between two colours (CIE76 ΔE). Under ~20 they read as the same colour. */
    fun distance(a: Color, b: Color): Float {
        val la = toLab(a)
        val lb = toLab(b)
        val dl = la[0] - lb[0]
        val da = la[1] - lb[1]
        val db = la[2] - lb[2]
        return sqrt(dl * dl + da * da + db * db)
    }

    /** True when any of [photoColors] is close enough to [target] to count as that colour. */
    fun containsColor(photoColors: List<Color>, target: Color, threshold: Float = SAME_COLOR): Boolean =
        photoColors.any { distance(it, target) < threshold }

    const val SAME_COLOR = 20f

    /** A palette as plain text, one colour per line: "Toad King  #3E6B52". */
    fun asText(title: String, names: List<String>, hexCodes: List<String>): String =
        buildString {
            append(title)
            names.zip(hexCodes).forEach { (name, hex) ->
                append('\n').append(name).append("  ").append(hex)
            }
        }
}
