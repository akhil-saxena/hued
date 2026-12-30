package app.hued.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import app.hued.ui.theme.HuedRadius
import app.hued.ui.theme.LocalHuedTextMuted
import app.hued.wallpaper.WallpaperLayout
import app.hued.wallpaper.WallpaperStyle

/**
 * A small picture of the wallpaper, in the shape of this phone's screen. It is drawn from the
 * same layout arithmetic as the real one, so what it shows is what will be applied. As wide as it
 * is told to be.
 */
@Composable
fun WallpaperPreview(
    colors: List<Color>,
    weights: List<Float>,
    style: WallpaperStyle,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    // The shape of the window the app is in, tall way up.
    val window = LocalWindowInfo.current.containerSize
    val short = minOf(window.width, window.height).coerceAtLeast(1)
    val long = maxOf(window.width, window.height).coerceAtLeast(1)
    val shape = RoundedCornerShape(HuedRadius.medium)
    Canvas(
        modifier = modifier
            .aspectRatio(short.toFloat() / long)
            .clip(shape)
            .border(
                if (selected) 2.dp else 0.75.dp,
                if (selected) MaterialTheme.colorScheme.onBackground else LocalHuedTextMuted.current.copy(alpha = 0.3f),
                shape,
            ),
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
