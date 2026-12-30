package app.hued.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hued.ui.theme.HuedRadius
import app.hued.ui.theme.LocalHuedTextMuted
import app.hued.wallpaper.WallpaperLayout
import app.hued.wallpaper.WallpaperStyle

/**
 * A small picture of the wallpaper, in the shape of this phone's screen. It is drawn from the
 * same layout arithmetic as the real one, so what it shows is what will be applied.
 */
@Composable
fun WallpaperPreview(
    colors: List<Color>,
    weights: List<Float>,
    style: WallpaperStyle,
    description: String,
    modifier: Modifier = Modifier,
    width: Dp = 92.dp,
) {
    val configuration = LocalConfiguration.current
    val short = minOf(configuration.screenWidthDp, configuration.screenHeightDp).coerceAtLeast(1)
    val long = maxOf(configuration.screenWidthDp, configuration.screenHeightDp).coerceAtLeast(1)
    val shape = RoundedCornerShape(HuedRadius.large)
    Canvas(
        modifier = modifier
            .width(width)
            .aspectRatio(short.toFloat() / long)
            .clip(shape)
            .border(0.75.dp, LocalHuedTextMuted.current.copy(alpha = 0.3f), shape)
            .semantics { contentDescription = description },
    ) {
        WallpaperLayout.tiles(style, colors.size, weights, size.width, size.height).forEach { tile ->
            drawRect(
                color = colors[tile.colorIndex],
                topLeft = Offset(tile.left, tile.top),
                size = Size(tile.width, tile.height),
            )
        }
    }
}
