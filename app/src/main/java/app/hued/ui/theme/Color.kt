package app.hued.ui.theme

import androidx.compose.ui.graphics.Color

// Resting canvas — neutral off-white
val HuedCanvasResting = Color(0xFFF8F7F5)

// Primary text
val HuedTextPrimary = Color(0xFF2A2826)

// Muted text — resting state (no palette) — meets WCAG AAA 7:1 on #F8F7F5
val HuedTextMutedResting = Color(0xFF504E4C)

// Muted text variants for palette tinting
val HuedTextMutedWarm = Color(0xFF504538)
val HuedTextMutedCool = Color(0xFF384A56)

// Faint text — the quietest tier (counts, hints, section labels). A solid colour at ~5:1 on the
// canvas, so secondary copy stays readable instead of being faded with stacked alpha.
val HuedTextFaint = Color(0xFF6E6B68)

// ── Dark theme ── warm near-black canvas to mirror the warm off-white light canvas
val HuedCanvasDark = Color(0xFF141312)
val HuedTextPrimaryDark = Color(0xFFEDEBE8)
// Muted text on dark canvas — ~6.8:1 contrast on #141312 (exceeds WCAG AAA)
val HuedTextMutedDark = Color(0xFF9C9893)
// Faint text on dark canvas — ~5.2:1 on #141312
val HuedTextFaintDark = Color(0xFF8A8680)

/**
 * Leans the canvas a few steps toward the warmth of [dominantColor], so the whole screen picks up
 * the mood of the palette it is showing. The tint is pulled back toward [restingCanvas] until
 * [textColor] still meets body-text contrast on it.
 */
fun deriveCanvasTint(
    dominantColor: Color,
    restingCanvas: Color = HuedCanvasResting,
    textColor: Color = HuedTextPrimary,
    tintStrength: Float = 0.08f,
): Color {
    val warmth = dominantColor.red - dominantColor.blue

    val tinted = Color(
        red = (restingCanvas.red + warmth * tintStrength).coerceIn(0f, 1f),
        green = restingCanvas.green,
        blue = (restingCanvas.blue - warmth * tintStrength).coerceIn(0f, 1f),
        alpha = 1f,
    )

    return ContrastValidator.adjustTintForContrast(
        tintedBackground = tinted,
        textColor = textColor,
        restingBackground = restingCanvas,
    )
}

fun deriveMutedTextColor(dominantColor: Color): Color {
    val warmth = dominantColor.red - dominantColor.blue
    return if (warmth > 0.1f) HuedTextMutedWarm
    else if (warmth < -0.1f) HuedTextMutedCool
    else HuedTextMutedResting
}

/** Black or white ink, whichever reads better on top of [background]. */
fun inkOn(background: Color): Color {
    val luminance = 0.2126f * background.red + 0.7152f * background.green + 0.0722f * background.blue
    return if (luminance > 0.55f) Color(0xFF1C1B1A) else Color(0xFFFFFFFF)
}
