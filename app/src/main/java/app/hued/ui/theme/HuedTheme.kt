package app.hued.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color

val LocalHuedCanvas = compositionLocalOf { HuedCanvasResting }
val LocalHuedTextMuted = compositionLocalOf { HuedTextMutedResting }
val LocalHuedTextFaint = compositionLocalOf { HuedTextFaint }

/**
 * @param dominantColor the heaviest colour of the palette on screen. When set, the canvas leans
 * toward its warmth, so the app takes on the mood of the palette it is showing.
 */
@Composable
fun HuedTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dominantColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val restingCanvas = if (darkTheme) HuedCanvasDark else HuedCanvasResting
    val textPrimary = if (darkTheme) HuedTextPrimaryDark else HuedTextPrimary
    val textFaint = if (darkTheme) HuedTextFaintDark else HuedTextFaint

    val targetCanvas = if (dominantColor == null) {
        restingCanvas
    } else {
        deriveCanvasTint(
            dominantColor = dominantColor,
            restingCanvas = restingCanvas,
            textColor = textPrimary,
            // The same step is far more visible on near-black than on off-white.
            tintStrength = if (darkTheme) 0.03f else 0.05f,
        )
    }
    val targetMuted = when {
        darkTheme -> HuedTextMutedDark
        dominantColor != null -> deriveMutedTextColor(dominantColor)
        else -> HuedTextMutedResting
    }

    val canvas by animateColorAsState(targetCanvas, tween(600), label = "canvas")
    val textMuted by animateColorAsState(targetMuted, tween(600), label = "muted")

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = textPrimary,
            onPrimary = canvas,
            secondary = textMuted,
            background = canvas,
            onBackground = textPrimary,
            surface = canvas,
            onSurface = textPrimary,
            surfaceVariant = canvas,
            onSurfaceVariant = textMuted,
        )
    } else {
        lightColorScheme(
            primary = textPrimary,
            onPrimary = canvas,
            secondary = textMuted,
            background = canvas,
            onBackground = textPrimary,
            surface = canvas,
            onSurface = textPrimary,
            surfaceVariant = canvas,
            onSurfaceVariant = textMuted,
        )
    }

    CompositionLocalProvider(
        LocalHuedCanvas provides canvas,
        LocalHuedTextMuted provides textMuted,
        LocalHuedTextFaint provides textFaint,
        // Screens draw on a plain background, not a Surface, so text with no explicit colour
        // would otherwise fall back to black and vanish on the dark canvas.
        LocalContentColor provides textPrimary,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HuedTypography,
            shapes = HuedShapes,
            content = content,
        )
    }
}
