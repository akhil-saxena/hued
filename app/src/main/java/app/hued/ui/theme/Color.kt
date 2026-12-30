package app.hued.ui.theme

import androidx.compose.ui.graphics.Color

// Resting canvas — neutral off-white
val HuedCanvasResting = Color(0xFFF8F7F5)

// Primary text
val HuedTextPrimary = Color(0xFF2A2826)

// Muted text — resting state (no palette) — 8.5:1 on #F8F7F5
val HuedTextMutedResting = Color(0xFF4A4846)

// Muted text variants for palette tinting — both above 9:1 on every tint of the canvas
val HuedTextMutedWarm = Color(0xFF4B4034)
val HuedTextMutedCool = Color(0xFF34454F)

// Faint text — the quietest tier (counts, hints, section labels). A solid colour at 6.2:1 on the
// canvas (6.1:1 on its coolest tint), so small secondary copy clears AA with room to spare instead
// of sitting on the line. Quietness comes from the colour, never from stacked alpha.
val HuedTextFaint = Color(0xFF5F5C59)

// ── Dark theme ── warm near-black canvas to mirror the warm off-white light canvas
val HuedCanvasDark = Color(0xFF141312)
val HuedTextPrimaryDark = Color(0xFFEDEBE8)
// Muted text on dark canvas — 9.0:1 on #141312
val HuedTextMutedDark = Color(0xFFB8B4AE)
// Faint text on dark canvas — 7.2:1 on #141312
val HuedTextFaintDark = Color(0xFFA5A19B)

// Things that sit above the canvas — dialogs, menus, sheets. On the light canvas a dimmed
// background is enough to set them apart, so they are the canvas colour. On the dark canvas
// dimming does almost nothing, so they are a step lighter (and get a hairline edge). The dark
// inks on it: primary 14.1:1, muted 8.1:1, faint 6.5:1.
val HuedRaisedDark = Color(0xFF1F1D1B)

// The filled band of a selected range (the date picker), and its like: ink at about a tenth.
val HuedSelectionLight = Color(0xFFE6E3DE)
val HuedSelectionDark = Color(0xFF34312E)

// How strong the outline of a control is: ink at this opacity is at least 3:1 on the canvas in
// both themes (3.4:1 light, 5.4:1 dark), so an outlined pill is visibly a pill.
const val OUTLINE_ALPHA = 0.55f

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

/**
 * Black or white ink, whichever has the higher WCAG contrast on top of [background]. Choosing by
 * measured contrast (rather than a brightness cut-off) keeps a label at 4.5:1 or better on any
 * colour a palette can hold; use it at full opacity, since fading it gives that margin away.
 */
fun inkOn(background: Color): Color {
    val onBlack = ContrastValidator.contrastRatio(Color.Black, background)
    val onWhite = ContrastValidator.contrastRatio(Color.White, background)
    return if (onBlack >= onWhite) Color.Black else Color.White
}
