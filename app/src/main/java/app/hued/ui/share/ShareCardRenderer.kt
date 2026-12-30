package app.hued.ui.share

import app.hued.wallpaper.WallpaperLayout
import app.hued.wallpaper.WallpaperStyle
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import app.hued.R
import app.hued.data.model.TimePeriod
import app.hued.ui.main.PeriodPaletteUi
import app.hued.ui.recap.RecapData
import app.hued.ui.theme.WordmarkSpec
import androidx.core.graphics.createBitmap
import kotlin.math.roundToInt
import androidx.core.graphics.withSave

/**
 * Draws share cards on an Android canvas, in the app's own type and inks (see DESIGN.md).
 *
 * Scale: the app is about 360dp wide and a card is 1080px, so every dp/sp value is multiplied by
 * 3. Small text is Outfit Regular, never Light, and a little larger than its on-screen
 * counterpart, because a card is usually looked at smaller than it was drawn.
 */
/** The shapes a palette can be exported in. */
enum class ShareFormat(@androidx.annotation.StringRes val labelRes: Int) {
    STORY(R.string.format_story),
    SQUARE(R.string.format_square),
    WALLPAPER(R.string.format_wallpaper),
}

object ShareCardRenderer {

    private const val W = 1080
    private const val H_STORY = 1920 // 9:16

    // 3× scale from dp/sp to px
    private const val S = 3f

    // App layout values scaled to card pixels
    private const val MARGIN = 24f * S          // 72px — matches app's 24dp horizontal padding
    private const val STRIP_H = 300f * S         // 900px — close to half of the 1920px card
    private const val STRIP_H_YEAR = 330f * S   // 990px — year gets even taller
    private const val STRIP_RADIUS = 4f * S     // 12px — matches app's 4dp corner radius

    // Typography — exact 3× of Type.kt values
    private const val LABEL_SIZE = 12f * S      // 36px — labels and colour names
    private const val LABEL_LS = 0.02f

    private const val DISPLAY_SIZE = 28f * S    // 84px — displaySmall
    private const val DISPLAY_LS = -0.018f      // -0.5sp / 28sp in em

    private const val BODY_SIZE = 12f * S       // 36px — the line under the strip
    private const val BODY_LS = 0.02f

    private const val WORDMARK_SIZE = 20f * S   // 60px — the wordmark, as in the app's top bar

    private const val YEAR_HERO_SIZE = 42f * S  // 126px — larger than displaySmall for year hero
    private const val YEAR_HERO_LS = -0.012f

    private const val STATS_SIZE = 12f * S      // 36px — bodyMedium
    private const val STATS_LS = 0.017f         // 0.2sp / 12sp in em

    // How many of the heaviest colours are named under the strip.
    private const val NAMED_COLORS = 3

    /** Text colours for one rendering of the card — light canvas or dark. From Color.kt. */
    private class Ink(val text: Int, val muted: Int, val faint: Int)

    private val LIGHT_INK = Ink(
        text = android.graphics.Color.rgb(0x2A, 0x28, 0x26),   // HuedTextPrimary
        muted = android.graphics.Color.rgb(0x4A, 0x48, 0x46),  // HuedTextMutedResting
        faint = android.graphics.Color.rgb(0x5F, 0x5C, 0x59),  // HuedTextFaint
    )
    private val DARK_INK = Ink(
        text = android.graphics.Color.rgb(0xED, 0xEB, 0xE8),   // HuedTextPrimaryDark
        muted = android.graphics.Color.rgb(0xB8, 0xB4, 0xAE),  // HuedTextMutedDark
        faint = android.graphics.Color.rgb(0xA5, 0xA1, 0x9B),  // HuedTextFaintDark
    )

    fun renderBitmap(
        context: Context,
        palette: PeriodPaletteUi,
        period: TimePeriod,
        isCurrent: Boolean,
        dark: Boolean = false,
        format: ShareFormat = ShareFormat.STORY,
        options: ShareOptions = ShareOptions(),
        wallpaperStyle: WallpaperStyle = WallpaperStyle.STRIPES,
        weightedBands: Boolean = false,
    ): Bitmap = when (format) {
        ShareFormat.STORY -> renderCard(context, palette, period, isCurrent, dark, W, H_STORY, options, weightedBands)
        ShareFormat.SQUARE -> renderCard(context, palette, period, isCurrent, dark, W, W, options, weightedBands)
        // The wallpaper as settings would apply it: the chosen style, weighted when bands are.
        ShareFormat.WALLPAPER -> renderWallpaper(
            context,
            palette.colors,
            if (weightedBands) palette.colorWeights else emptyList(),
            wallpaperStyle,
        )
    }

    /**
     * The small line above the title and the title itself. Months put their name big and their
     * year small ("August" / "2026"); weeks and years are one big label.
     */
    private fun cardLabels(context: Context, palette: PeriodPaletteUi, period: TimePeriod, isCurrent: Boolean): Pair<String, String> {
        // A named period leads with its name; its dates become the small line.
        palette.name?.let { return palette.periodLabel to it }
        if (period == TimePeriod.MONTH) {
            val parts = palette.periodLabel.split(" ", limit = 2)
            if (parts.size == 2) return parts[1] to parts[0].replaceFirstChar { it.uppercase() }
        }
        val small = if (period == TimePeriod.WEEK && isCurrent) context.getString(R.string.this_week) else ""
        return small to palette.periodLabel
    }

    /**
     * Nothing but the palette, edge to edge, at the size of this device's screen — made to sit
     * behind a lock-screen clock or a row of app icons. [style] decides how the colours are laid
     * out; [weights], when valid, how much of the screen each one takes.
     */
    fun renderWallpaper(
        context: Context,
        colors: List<androidx.compose.ui.graphics.Color>,
        weights: List<Float>,
        style: WallpaperStyle = WallpaperStyle.STRIPES,
    ): Bitmap {
        val metrics = context.resources.displayMetrics
        val width = minOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(720)
        val height = maxOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(1280)
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        // No anti-aliasing: every edge is a hard edge between two flat colours.
        val paint = Paint()
        WallpaperLayout.tiles(style, colors.size, weights, width.toFloat(), height.toFloat()).forEach { tile ->
            val color = colors[tile.colorIndex]
            paint.color = android.graphics.Color.rgb(
                (color.red * 255).roundToInt(),
                (color.green * 255).roundToInt(),
                (color.blue * 255).roundToInt(),
            )
            canvas.drawRect(tile.left, tile.top, tile.right, tile.bottom, paint)
        }
        return bitmap
    }

    /** One part of a card: how tall it is, the gap above it, and how to draw it from its top. */
    private class Block(val height: Float, val gapAbove: Float, val draw: (top: Float) -> Unit)

    /**
     * A card for a week, a month or a year, tall (story) or square. It is a stack of parts — date,
     * strip, a line of text, the names of the heaviest colours — centred as a whole, so taking a
     * part off closes the gap instead of leaving a hole. The wordmark sits at the foot.
     */
    private fun renderCard(
        context: Context,
        palette: PeriodPaletteUi,
        period: TimePeriod,
        isCurrent: Boolean,
        dark: Boolean,
        width: Int,
        height: Int,
        options: ShareOptions,
        weightedBands: Boolean,
    ): Bitmap {
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        canvas.drawColor(deriveBgColor(palette, dark))
        val fonts = loadFonts(context, if (dark) DARK_INK else LIGHT_INK)

        val square = height <= width
        val isYear = period == TimePeriod.YEAR
        val cx = width / 2f
        val contentW = width - MARGIN * 2
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        val blocks = mutableListOf<Block>()

        // Text that is wider than the card is shrunk until it fits between the strip's edges.
        fun fitted(text: String, size: Float): Float {
            paint.textSize = size
            val measured = paint.measureText(text)
            return if (measured > contentW) size * contentW / measured else size
        }

        if (options.showDate) {
            val (smallLabel, bigLabel) = cardLabels(context, palette, period, isCurrent)
            val bigSize = if (isYear && !square) YEAR_HERO_SIZE else DISPLAY_SIZE
            val smallH = if (smallLabel.isEmpty()) 0f else LABEL_SIZE + 6f * S
            blocks += Block(height = smallH + bigSize, gapAbove = 0f) { top ->
                if (smallLabel.isNotEmpty()) {
                    paint.typeface = fonts.regular
                    paint.textSize = LABEL_SIZE
                    paint.color = fonts.ink.muted
                    paint.letterSpacing = LABEL_LS
                    canvas.drawText(smallLabel, cx, top + LABEL_SIZE, paint)
                }
                paint.typeface = fonts.light
                paint.color = fonts.ink.text
                paint.letterSpacing = if (isYear) YEAR_HERO_LS else DISPLAY_LS
                paint.textSize = fitted(bigLabel, bigSize)
                canvas.drawText(bigLabel, cx, top + smallH + bigSize, paint)
            }
        }

        val stripH = when {
            square -> 150f * S
            isYear -> STRIP_H_YEAR
            else -> STRIP_H
        }
        blocks += Block(height = stripH, gapAbove = if (isYear) 24f * S else 14f * S) { top ->
            drawStrip(canvas, palette.colors, MARGIN, top, contentW, stripH, STRIP_RADIUS, if (weightedBands) palette.colorWeights else emptyList())
        }

        val line = options.lineFor(palette.poeticDescription)
        if (line != null) {
            // The poetic line is italic; the user's own words are set upright.
            val own = options.note.isNotBlank()
            blocks += Block(height = BODY_SIZE, gapAbove = 14f * S) { top ->
                paint.typeface = if (own) fonts.regular else fonts.italic
                paint.color = fonts.ink.muted
                paint.letterSpacing = BODY_LS
                paint.textSize = fitted(line, BODY_SIZE)
                canvas.drawText(line, cx, top + BODY_SIZE, paint)
            }
        }

        if (options.showNames && palette.colorNames.isNotEmpty()) {
            blocks += Block(height = 14f * S, gapAbove = 14f * S) { top ->
                drawTopColorSwatches(canvas, palette, NAMED_COLORS, cx, top, fonts)
            }
            if (isYear && palette.photoCount > 0) {
                blocks += Block(height = STATS_SIZE, gapAbove = 10f * S) { top ->
                    paint.typeface = fonts.regular
                    paint.textSize = STATS_SIZE
                    paint.color = fonts.ink.faint
                    paint.letterSpacing = STATS_LS
                    val count = context.resources.getQuantityString(
                        R.plurals.images_count, palette.photoCount, palette.photoCount,
                    )
                    canvas.drawText(count, cx, top + STATS_SIZE, paint)
                }
            }
        }

        // Centre the stack in the space above the wordmark's line (or the whole card without it).
        val foot = if (options.showWordmark) 32f * S + WORDMARK_SIZE else 0f
        val total = blocks.mapIndexed { index, block -> block.height + if (index == 0) 0f else block.gapAbove }.sum()
        var y = ((height - foot - total) / 2f).coerceAtLeast(MARGIN)
        blocks.forEachIndexed { index, block ->
            if (index > 0) y += block.gapAbove
            block.draw(y)
            y += block.height
        }

        if (options.showWordmark) drawWordmark(context, canvas, fonts, height)
        return bitmap
    }

    /**
     * The year as a poster: the year, a stripe for every week in that week's strongest colour, the
     * year's palette under it, and the names of its heaviest colours.
     */
    fun renderYearPoster(context: Context, recap: RecapData, dark: Boolean = false): Bitmap {
        val bitmap = createBitmap(W, H_STORY)
        val canvas = Canvas(bitmap)
        val fonts = loadFonts(context, if (dark) DARK_INK else LIGHT_INK)
        canvas.drawColor(
            if (dark) android.graphics.Color.rgb(0x14, 0x13, 0x12) else android.graphics.Color.rgb(0xF8, 0xF7, 0xF5),
        )

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = W / 2f
        val contentW = W - MARGIN * 2

        // Year
        paint.typeface = fonts.light
        paint.textSize = YEAR_HERO_SIZE
        paint.color = fonts.ink.text
        paint.textAlign = Paint.Align.CENTER
        paint.letterSpacing = YEAR_HERO_LS
        var y = 110f * S
        canvas.drawText(recap.year.toString(), cx, y, paint)

        // One stripe per week
        val stripesTop = y + 28f * S
        val stripesH = 290f * S
        val stripes = recap.weeklyStripes
        if (stripes.isNotEmpty()) {
            val gap = if (dark) android.graphics.Color.rgb(0x24, 0x22, 0x20) else android.graphics.Color.rgb(0xEC, 0xEA, 0xE6)
            val stripeW = contentW / stripes.size
            canvas.withSave {
                val path = android.graphics.Path()
                path.addRoundRect(
                    RectF(MARGIN, stripesTop, MARGIN + contentW, stripesTop + stripesH),
                    STRIP_RADIUS, STRIP_RADIUS,
                    android.graphics.Path.Direction.CW,
                )
                clipPath(path)
                stripes.forEachIndexed { index, color ->
                    paint.color = color?.let {
                        android.graphics.Color.rgb(
                            (it.red * 255).roundToInt(),
                            (it.green * 255).roundToInt(),
                            (it.blue * 255).roundToInt(),
                        )
                    } ?: gap
                    // Overlap by half a pixel so anti-aliasing leaves no hairline between stripes.
                    drawRect(
                        MARGIN + index * stripeW, stripesTop,
                        MARGIN + (index + 1) * stripeW + 0.5f, stripesTop + stripesH,
                        paint,
                    )
                }
            }
        }

        // The year's palette
        val stripTop = stripesTop + stripesH + 14f * S
        val stripH = 56f * S
        drawStrip(canvas, recap.yearColors, MARGIN, stripTop, contentW, stripH, STRIP_RADIUS, recap.yearColorWeights)

        // Caption
        paint.typeface = fonts.italic
        paint.textSize = BODY_SIZE
        paint.color = fonts.ink.muted
        paint.letterSpacing = BODY_LS
        y = stripTop + stripH + 22f * S + BODY_SIZE
        canvas.drawText(context.getString(R.string.recap_poster_caption), cx, y, paint)

        // Heaviest colours by name
        val yearPalette = PeriodPaletteUi(
            id = 0,
            periodLabel = recap.year.toString(),
            colors = recap.yearColors,
            colorNames = recap.yearColorNames,
            colorWeights = recap.yearColorWeights,
            poeticDescription = "",
            photoCount = recap.totalPhotos,
            dominantColorName = null,
        )
        drawTopColorSwatches(canvas, yearPalette, NAMED_COLORS, cx, y + 12f * S, fonts)

        drawWordmark(context, canvas, fonts)
        return bitmap
    }

    /**
     * Draws top N colors as swatch rectangles + name text, centered horizontally.
     * Returns the Y position after drawing.
     */
    private fun drawTopColorSwatches(
        canvas: Canvas,
        palette: PeriodPaletteUi,
        n: Int,
        cx: Float,
        startY: Float,
        fonts: Fonts,
    ): Float {
        val names = palette.colorNames
        val colors = palette.colors
        val weights = palette.colorWeights

        val top = if (weights.size == names.size) {
            names.zip(colors).zip(weights)
                .map { (nc, w) -> Triple(nc.first, nc.second, w) }
                .sortedByDescending { it.third }
                .take(n)
        } else {
            names.zip(colors).take(n).map { (name, color) -> Triple(name, color, 1f) }
        }

        if (top.isEmpty()) return startY

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val swatchW = 28f * S   // 84px
        val swatchH = 14f * S   // 42px
        val swatchRadius = 2f * S
        val gap = 10f * S       // between swatch and text
        val itemGap = 24f * S   // between items

        // Measure total width to center
        paint.typeface = fonts.regular
        paint.textSize = LABEL_SIZE
        paint.letterSpacing = LABEL_LS
        val itemWidths = top.map { (name, _, _) ->
            swatchW + gap + paint.measureText(name.lowercase())
        }
        var shown = top
        var widths = itemWidths
        // Long names can make the row wider than the card; drop the lightest colour until it fits.
        while (shown.size > 1 && widths.sum() + itemGap * (shown.size - 1) > W - MARGIN * 2) {
            shown = shown.dropLast(1)
            widths = widths.dropLast(1)
        }
        val totalWidth = widths.sum() + itemGap * (shown.size - 1)
        var x = cx - totalWidth / 2f
        val y = startY + swatchH // baseline for text aligns with swatch bottom

        shown.forEachIndexed { i, (name, color, _) ->
            // Draw swatch
            paint.color = android.graphics.Color.rgb(
                (color.red * 255).roundToInt(),
                (color.green * 255).roundToInt(),
                (color.blue * 255).roundToInt(),
            )
            val rect = RectF(x, startY, x + swatchW, startY + swatchH)
            canvas.drawRoundRect(rect, swatchRadius, swatchRadius, paint)

            // Draw name
            paint.typeface = fonts.regular
            paint.textSize = LABEL_SIZE
            paint.color = fonts.ink.faint
            paint.letterSpacing = LABEL_LS
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText(name.lowercase(), x + swatchW + gap, y - 4f * S, paint)

            x += widths[i] + itemGap
        }

        // Reset alignment
        paint.textAlign = Paint.Align.CENTER

        return startY + swatchH
    }

    // ── Drawing Helpers ──

    private fun drawStrip(
        canvas: Canvas,
        colors: List<androidx.compose.ui.graphics.Color>,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        cornerRadius: Float,
        // How much of the strip each colour takes; equal parts when there is not one for each.
        weights: List<Float> = emptyList(),
    ) {
        if (colors.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val shares = weights.takeIf { it.size == colors.size && it.all { share -> share > 0f } } ?: colors.map { 1f }
        val unit = width / shares.sum()
        var left = x

        // withSave restores the clip in a finally block, so a throw mid-draw can't leak the
        // clip onto whatever is painted next.
        canvas.withSave {
            val path = android.graphics.Path()
            path.addRoundRect(
                RectF(x, y, x + width, y + height),
                cornerRadius, cornerRadius,
                android.graphics.Path.Direction.CW,
            )
            clipPath(path)

            colors.zip(shares).forEach { (color, share) ->
                paint.color = android.graphics.Color.rgb(
                    (color.red * 255).roundToInt(),
                    (color.green * 255).roundToInt(),
                    (color.blue * 255).roundToInt(),
                )
                drawRect(left, y, left + share * unit, y + height, paint)
                left += share * unit
            }
        }
    }

    /** The same mark as the app icon and the top bar: lowercase, Outfit Regular, untracked. */
    private fun drawWordmark(context: Context, canvas: Canvas, fonts: Fonts, canvasHeight: Int = H_STORY) {
        val paint = WordmarkSpec.paint(context, WORDMARK_SIZE, fonts.ink.text).apply {
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(WordmarkSpec.TEXT, W / 2f, canvasHeight - 32f * S, paint)
    }

    // ── Background ──

    private fun deriveBgColor(palette: PeriodPaletteUi, dark: Boolean): Int {
        val dominant = palette.heaviestColor
        if (dark) {
            // HuedCanvasDark, leaned a few steps toward the palette's warmth.
            val warmth = if (dominant == null) 0f else dominant.red - dominant.blue
            val shift = (warmth * 0.035f * 255).toInt()
            return android.graphics.Color.rgb(
                (0x14 + shift).coerceIn(0x0A, 0x22),
                0x13,
                (0x12 - shift).coerceIn(0x0A, 0x22),
            )
        }
        if (dominant == null) return android.graphics.Color.rgb(0xF8, 0xF7, 0xF5)
        val warmth = dominant.red - dominant.blue
        val r = (0xF8 + (warmth * 0.08f * 255).toInt()).coerceIn(0xE8, 0xFF)
        val g = 0xF7
        val b = (0xF5 - (warmth * 0.08f * 255).toInt()).coerceIn(0xE8, 0xFF)
        return android.graphics.Color.rgb(r, g, b)
    }

    // ── Fonts ──

    private data class Fonts(
        val light: Typeface,
        val italic: Typeface,
        val regular: Typeface,
        val ink: Ink,
    )

    private fun loadFonts(context: Context, ink: Ink): Fonts {
        val regular = ResourcesCompat.getFont(context, R.font.outfit_regular)
            ?: Typeface.create("sans-serif", Typeface.NORMAL)
        return Fonts(
            light = ResourcesCompat.getFont(context, R.font.outfit_light)
                ?: Typeface.create("sans-serif-light", Typeface.NORMAL),
            italic = Typeface.create(regular, Typeface.ITALIC),
            regular = regular,
            ink = ink,
        )
    }
}
