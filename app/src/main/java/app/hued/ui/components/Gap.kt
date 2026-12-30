package app.hued.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/** How much a gap grows for a font size setting: a little over half as much as the text does. */
fun gapScale(fontScale: Float): Float = (1f + (fontScale - 1f) * 0.6f).coerceIn(1f, 1.6f)

/** This distance, opened up when the phone's text is set large, so lines stay as clearly grouped. */
@Composable
fun Dp.withText(): Dp = this * gapScale(LocalDensity.current.fontScale)

/** Empty space between two things, one above the other. */
@Composable
fun Gap(height: Dp) {
    Spacer(modifier = Modifier.height(height.withText()))
}
