package app.hued.ui.browse

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import app.hued.R

/** The colour families a week can be searched by. [swatch] is the chip shown for the family. */
enum class HueFamily(@StringRes val labelRes: Int, val swatch: Color) {
    RED(R.string.hue_red, Color(0xFFC8443C)),
    ORANGE(R.string.hue_orange, Color(0xFFD98236)),
    YELLOW(R.string.hue_yellow, Color(0xFFDDBE3F)),
    GREEN(R.string.hue_green, Color(0xFF5B9A57)),
    TEAL(R.string.hue_teal, Color(0xFF3F9C98)),
    BLUE(R.string.hue_blue, Color(0xFF3F6FB0)),
    PURPLE(R.string.hue_purple, Color(0xFF7A5AA6)),
    PINK(R.string.hue_pink, Color(0xFFCB5C8D)),
    NEUTRAL(R.string.hue_neutral, Color(0xFFA9A49C)),
    ;

    companion object {
        /**
         * Sorts a colour (channels 0–1) into a family by its hue. Colours with almost no
         * saturation, and near-black or near-white ones, are [NEUTRAL] whatever their hue.
         */
        fun of(red: Float, green: Float, blue: Float): HueFamily {
            val max = maxOf(red, green, blue)
            val min = minOf(red, green, blue)
            val delta = max - min
            val lightness = (max + min) / 2f
            val saturation = if (delta == 0f) 0f else delta / (1f - kotlin.math.abs(2f * lightness - 1f))
            if (saturation < 0.15f || lightness < 0.10f || lightness > 0.92f) return NEUTRAL

            val hue = when (max) {
                red -> 60f * (((green - blue) / delta) % 6f)
                green -> 60f * (((blue - red) / delta) + 2f)
                else -> 60f * (((red - green) / delta) + 4f)
            }.let { if (it < 0f) it + 360f else it }

            return when {
                hue < 15f || hue >= 345f -> RED
                hue < 42f -> ORANGE
                hue < 70f -> YELLOW
                hue < 160f -> GREEN
                hue < 195f -> TEAL
                hue < 255f -> BLUE
                hue < 300f -> PURPLE
                else -> PINK
            }
        }

        fun of(color: Color): HueFamily = of(color.red, color.green, color.blue)
    }
}
