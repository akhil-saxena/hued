package app.hued.ui.browse

import androidx.compose.ui.graphics.Color
import app.hued.ui.main.PaletteMath

/** Finding palettes by one colour. Pure, so it can be unit tested. */
object ColorSearch {

    /**
     * How far apart two colours may be and still count as "this colour": a CIE Lab ΔE of 18.
     * Around 2 is the smallest difference an eye notices side by side; under about 20 two
     * swatches read as shades of one colour; past that they are different colours.
     */
    const val CLOSE = 18f

    /** How near [colors] come to [target]: the distance of the closest one. */
    fun distance(colors: List<Color>, target: Color): Float =
        colors.minOfOrNull { PaletteMath.distance(it, target) } ?: Float.MAX_VALUE

    /** The items holding a colour close to [target], nearest first. */
    fun <T> nearest(
        items: List<T>,
        target: Color,
        maxDistance: Float = CLOSE,
        colorsOf: (T) -> List<Color>,
    ): List<T> = items
        .map { it to distance(colorsOf(it), target) }
        .filter { it.second <= maxDistance }
        .sortedBy { it.second }
        .map { it.first }

    private val TONES = listOf(0.86f, 0.72f, 0.58f, 0.44f, 0.30f)
    private const val HUES = 12

    /** How many swatches sit side by side: few enough that each is a comfortable target. */
    const val SWATCH_COLUMNS = 6

    /**
     * The colours offered to pick from, in rows of [SWATCH_COLUMNS]: each tone, light to dark,
     * takes two rows (warm hues, then cool), and the greys take the last two. Flat swatches, no
     * blends — the same hard edges as a palette strip.
     */
    val swatches: List<List<Color>> = (
        TONES.flatMap { tone -> List(HUES) { hue -> Color.hsl(hue * 360f / HUES, 0.62f, tone) } } +
            List(HUES) { step -> Color.hsl(0f, 0f, 0.92f - step * 0.07f) }
        ).chunked(SWATCH_COLUMNS)
}
