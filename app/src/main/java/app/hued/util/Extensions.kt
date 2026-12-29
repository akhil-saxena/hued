package app.hued.util

import androidx.compose.ui.graphics.Color
import java.util.Locale
import kotlin.math.roundToInt
import androidx.core.graphics.toColorInt

fun String.toComposeColor(): Color {
    return try {
        Color(this.toColorInt())
    } catch (e: Exception) {
        Color.Gray
    }
}

fun Color.toHexString(): String {
    // roundToInt, not toInt: truncating drops a channel by one step on most values, so a colour
    // round-tripped through hex drifts away from the one that was extracted.
    val red = (this.red * 255f).roundToInt().coerceIn(0, 255)
    val green = (this.green * 255f).roundToInt().coerceIn(0, 255)
    val blue = (this.blue * 255f).roundToInt().coerceIn(0, 255)
    // Locale.US so non-ASCII-digit locales can't produce hex that fails to parse later.
    return String.format(Locale.US, "#%02X%02X%02X", red, green, blue)
}
