package app.hued.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import app.hued.R
import kotlin.math.ceil

/**
 * The hued wordmark, as it is on the app icon: the word "hued" in lowercase, set in Outfit
 * Regular with the typeface's own spacing — no tracking, no capitals. Every place the mark
 * appears (the top bar, onboarding, the splash screen, share cards, the year poster, the widgets)
 * draws it from here, so it is the same mark everywhere.
 */
object WordmarkSpec {
    const val TEXT = "hued"

    /** Letter spacing in em. The logo uses none. */
    const val LETTER_SPACING = 0f

    fun typeface(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.outfit_regular) ?: Typeface.create("sans-serif", Typeface.NORMAL)

    /** A paint that draws the mark on an Android canvas (share cards, the poster). */
    fun paint(context: Context, sizePx: Float, color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = typeface(context)
        textSize = sizePx
        letterSpacing = LETTER_SPACING
        this.color = color
    }

    /** The mark as a picture, for places that cannot use the app's typeface (widgets). */
    fun bitmap(context: Context, sizePx: Float, color: Int): Bitmap {
        val paint = paint(context, sizePx, color)
        val metrics = paint.fontMetrics
        val width = ceil(paint.measureText(TEXT)).toInt().coerceAtLeast(1)
        val height = ceil(metrics.descent - metrics.ascent).toInt().coerceAtLeast(1)
        return createBitmap(width, height).also { bitmap ->
            Canvas(bitmap).drawText(TEXT, 0f, -metrics.ascent, paint)
        }
    }
}

/** The mark in a Compose layout. */
@Composable
fun Wordmark(
    modifier: Modifier = Modifier,
    size: TextUnit = 24.sp,
    color: Color = MaterialTheme.colorScheme.onBackground,
) {
    Text(
        text = WordmarkSpec.TEXT,
        style = TextStyle(
            fontFamily = OutfitFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = size,
            letterSpacing = 0.sp,
        ),
        color = color,
        maxLines = 1,
        modifier = modifier.semantics { contentDescription = WordmarkSpec.TEXT },
    )
}
