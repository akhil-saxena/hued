package app.hued.ui.share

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
import androidx.core.graphics.createBitmap
import kotlin.math.roundToInt
import androidx.core.graphics.withSave

/**
 * Share card renderer that matches the in-app Compose typography exactly.
 *
 * Scale mapping: app is ~360dp wide, card is 1080px → 3× scale.
 * Every sp/dp value from Type.kt is multiplied by 3 to get px.
 *
 * App typography reference (Type.kt):
 *   labelSmall  → Light  10sp  ls 0.3sp   → 30px  ls 0.03em
 *   displaySmall → Light  28sp  ls -0.5sp  → 84px  ls -0.018em
 *   bodySmall   → Light  10sp  ls 1.0sp   → 30px  ls 0.1em
 *   headlineSmall → Bold  16sp  ls 6.0sp   → 48px  ls 0.375em
 *   bodyMedium  → Normal 12sp  ls 0.2sp   → 36px  ls 0.017em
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
    private const val LABEL_SIZE = 10f * S      // 30px — labelSmall
    private const val LABEL_LS = 0.03f          // 0.3sp / 10sp in em

    private const val DISPLAY_SIZE = 28f * S    // 84px — displaySmall
    private const val DISPLAY_LS = -0.018f      // -0.5sp / 28sp in em

    private const val BODY_SIZE = 10f * S       // 30px — bodySmall
    private const val BODY_LS = 0.1f            // 1.0sp / 10sp in em

    private const val WORDMARK_SIZE = 16f * S   // 48px — headlineSmall
    private const val WORDMARK_LS = 0.375f      // 6.0sp / 16sp in em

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
        muted = android.graphics.Color.rgb(0x50, 0x4E, 0x4C),  // HuedTextMutedResting
        faint = android.graphics.Color.rgb(0x6E, 0x6B, 0x68),  // HuedTextFaint
    )
    private val DARK_INK = Ink(
        text = android.graphics.Color.rgb(0xED, 0xEB, 0xE8),   // HuedTextPrimaryDark
        muted = android.graphics.Color.rgb(0x9C, 0x98, 0x93),  // HuedTextMutedDark
        faint = android.graphics.Color.rgb(0x8A, 0x86, 0x80),  // HuedTextFaintDark
    )

    fun renderBitmap(
        context: Context,
        palette: PeriodPaletteUi,
        period: TimePeriod,
        isCurrent: Boolean,
        dark: Boolean = false,
        format: ShareFormat = ShareFormat.STORY,
    ): Bitmap = when (format) {
        ShareFormat.STORY -> renderStory(context, palette, period, isCurrent, dark)
        ShareFormat.SQUARE -> renderSquare(context, palette, period, isCurrent, dark)
        // Even bands, like the strip on the cards; the automatic wallpaper follows the bands setting.
        ShareFormat.WALLPAPER -> renderWallpaper(context, palette.colors, emptyList())
    }

    /**
     * The small line above the title and the title itself. Months and seasons put their name big
     * and their year small ("Summer" / "2026"); weeks and years are one big label.
     */
    private fun cardLabels(palette: PeriodPaletteUi, period: TimePeriod, isCurrent: Boolean): Pair<String, String> {
        if (period == TimePeriod.MONTH || period == TimePeriod.SEASON) {
            val parts = palette.periodLabel.split(" ", limit = 2)
            if (parts.size == 2) return parts[1] to parts[0].replaceFirstChar { it.uppercase() }
        }
        val small = if (period == TimePeriod.WEEK && isCurrent) "this week" else ""
        return small to palette.periodLabel
    }

    // ── Square ── the same card cut for a feed post: title, strip, line, wordmark on 1080×1080.
    private fun renderSquare(
        context: Context,
        palette: PeriodPaletteUi,
        period: TimePeriod,
        isCurrent: Boolean,
        dark: Boolean,
    ): Bitmap {
        val bitmap = createBitmap(W, W)
        val canvas = Canvas(bitmap)
        canvas.drawColor(deriveBgColor(palette, dark))
        val fonts = loadFonts(context, if (dark) DARK_INK else LIGHT_INK)
        val (smallLabel, bigLabel) = cardLabels(palette, period, isCurrent)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = W / 2f
        val stripW = W - MARGIN * 2
        val stripH = 150f * S

        paint.typeface = fonts.light
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = LABEL_SIZE
        paint.color = fonts.ink.muted
        paint.letterSpacing = LABEL_LS
        var y = 62f * S
        canvas.drawText(smallLabel, cx, y, paint)

        paint.textSize = DISPLAY_SIZE
        paint.color = fonts.ink.text
        paint.letterSpacing = DISPLAY_LS
        val labelWidth = paint.measureText(bigLabel)
        if (labelWidth > stripW) paint.textSize = DISPLAY_SIZE * stripW / labelWidth
        y += 8f * S + DISPLAY_SIZE
        canvas.drawText(bigLabel, cx, y, paint)

        val stripY = y + 16f * S
        drawStrip(canvas, palette.colors, MARGIN, stripY, stripW, stripH, STRIP_RADIUS)

        paint.typeface = fonts.lightItalic
        paint.textSize = BODY_SIZE
        paint.color = fonts.ink.muted
        paint.letterSpacing = BODY_LS
        y = stripY + stripH + 14f * S + BODY_SIZE
        canvas.drawText("\u201c${palette.poeticDescription}\u201d", cx, y, paint)

        drawWordmark(canvas, fonts, W)
        return bitmap
    }

    /**
     * Nothing but the palette, edge to edge, at the size of this device's screen — made to sit
     * behind a lock-screen clock or a row of app icons. Bands follow [weights] when they are valid.
     */
    fun renderWallpaper(
        context: Context,
        colors: List<androidx.compose.ui.graphics.Color>,
        weights: List<Float>,
    ): Bitmap {
        val metrics = context.resources.displayMetrics
        val width = minOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(720)
        val height = maxOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(1280)
        val bitmap = createBitmap(width, height)
        if (colors.isEmpty()) return bitmap
        val canvas = Canvas(bitmap)
        val paint = Paint()
        val shares = if (weights.size == colors.size && weights.all { it > 0f }) {
            weights.map { it / weights.sum() }
        } else {
            List(colors.size) { 1f / colors.size }
        }
        var x = 0f
        colors.forEachIndexed { index, color ->
            paint.color = android.graphics.Color.rgb(
                (color.red * 255).roundToInt(),
                (color.green * 255).roundToInt(),
                (color.blue * 255).roundToInt(),
            )
            // The last band runs to the edge so rounding never leaves a sliver uncovered.
            val right = if (index == colors.lastIndex) width.toFloat() else x + width * shares[index]
            canvas.drawRect(x, 0f, right, height.toFloat(), paint)
            x = right
        }
        return bitmap
    }

    private fun renderStory(
        context: Context,
        palette: PeriodPaletteUi,
        period: TimePeriod,
        isCurrent: Boolean,
        dark: Boolean,
    ): Bitmap {
        val bitmap = createBitmap(W, H_STORY)
        val canvas = Canvas(bitmap)
        canvas.drawColor(deriveBgColor(palette, dark))

        val fonts = loadFonts(context, if (dark) DARK_INK else LIGHT_INK)

        when (period) {
            TimePeriod.WEEK, TimePeriod.MONTH, TimePeriod.SEASON ->
                drawWeekMonthStory(canvas, palette, period, isCurrent, fonts)
            TimePeriod.YEAR -> drawYearStory(canvas, palette, fonts)
        }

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
        drawStrip(canvas, recap.yearColors, MARGIN, stripTop, contentW, stripH, STRIP_RADIUS)

        // Caption
        paint.typeface = fonts.lightItalic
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

        drawWordmark(canvas, fonts)
        return bitmap
    }

    // ── A1: Week/Month Story ──
    // Layout: centered vertically
    //   small label (labelSmall Light)
    //   big date (displaySmall Light)
    //   palette strip
    //   poetic (bodySmall Light italic)
    //   HUED wordmark at bottom

    private fun drawWeekMonthStory(
        canvas: Canvas,
        palette: PeriodPaletteUi,
        period: TimePeriod,
        isCurrent: Boolean,
        fonts: Fonts,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = W / 2f
        val stripW = W - MARGIN * 2

        val (smallLabel, bigLabel) = cardLabels(palette, period, isCurrent)

        // Calculate total content height to center it
        val gap1 = 6f * S    // between label and date (matches app's 6dp spacer)
        val gap2 = 12f * S   // between date and strip (matches app's ~12dp)
        val gap3 = 12f * S   // between strip and poetic (matches app's 12dp)

        val contentH = LABEL_SIZE + gap1 + DISPLAY_SIZE + gap2 + STRIP_H + gap3 + BODY_SIZE
        val startY = (H_STORY - contentH) / 2f

        // Small label — labelSmall: Light 10sp, ls 0.3sp
        paint.typeface = fonts.light
        paint.textSize = LABEL_SIZE
        paint.color = fonts.ink.muted
        paint.textAlign = Paint.Align.CENTER
        paint.letterSpacing = LABEL_LS
        var y = startY + LABEL_SIZE
        canvas.drawText(smallLabel, cx, y, paint)

        // Big date — displaySmall: Light 28sp, ls -0.5sp
        paint.typeface = fonts.light
        paint.textSize = DISPLAY_SIZE
        paint.color = fonts.ink.text
        paint.letterSpacing = DISPLAY_LS
        y += gap1 + DISPLAY_SIZE
        // A week that spans two months ("28 December – 3 January 2027") is wider than the card at
        // full size, so shrink the label until it fits between the strip edges.
        val labelWidth = paint.measureText(bigLabel)
        if (labelWidth > stripW) paint.textSize = DISPLAY_SIZE * stripW / labelWidth
        canvas.drawText(bigLabel, cx, y, paint)

        // Strip
        val stripY = y + gap2
        drawStrip(canvas, palette.colors, MARGIN, stripY, stripW, STRIP_H, STRIP_RADIUS)

        // Poetic — bodySmall: Light 10sp italic, ls 1.0sp
        paint.typeface = fonts.lightItalic
        paint.textSize = BODY_SIZE
        paint.color = fonts.ink.muted
        paint.letterSpacing = BODY_LS
        y = stripY + STRIP_H + gap3 + BODY_SIZE
        canvas.drawText("\u201c${palette.poeticDescription}\u201d", cx, y, paint)

        // Top color swatch + name
        y += gap3
        y = drawTopColorSwatches(canvas, palette, NAMED_COLORS, cx, y, fonts)

        drawWordmark(canvas, fonts)
    }

    // ── D1: Year Story ──
    // Layout: centered vertically
    //   large year number
    //   tall palette strip
    //   poetic
    //   stats (image count)
    //   HUED wordmark at bottom

    private fun drawYearStory(
        canvas: Canvas,
        palette: PeriodPaletteUi,
        fonts: Fonts,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = W / 2f
        val stripW = W - MARGIN * 2

        val gap1 = 24f * S   // between year and strip
        val gap2 = 12f * S   // between strip and poetic
        val gap3 = 8f * S    // between poetic and stats

        val contentH = YEAR_HERO_SIZE + gap1 + STRIP_H_YEAR + gap2 + BODY_SIZE + gap3 + STATS_SIZE
        val startY = (H_STORY - contentH) / 2f

        // Year number — large Light
        paint.typeface = fonts.light
        paint.textSize = YEAR_HERO_SIZE
        paint.color = fonts.ink.text
        paint.textAlign = Paint.Align.CENTER
        paint.letterSpacing = YEAR_HERO_LS
        var y = startY + YEAR_HERO_SIZE
        canvas.drawText(palette.periodLabel, cx, y, paint)

        // Strip (taller)
        val stripY = y + gap1
        drawStrip(canvas, palette.colors, MARGIN, stripY, stripW, STRIP_H_YEAR, STRIP_RADIUS)

        // Poetic — bodySmall italic
        paint.typeface = fonts.lightItalic
        paint.textSize = BODY_SIZE
        paint.color = fonts.ink.muted
        paint.letterSpacing = BODY_LS
        y = stripY + STRIP_H_YEAR + gap2 + BODY_SIZE
        canvas.drawText("\u201c${palette.poeticDescription}\u201d", cx, y, paint)

        // Top color swatch + name
        y += gap3
        y = drawTopColorSwatches(canvas, palette, NAMED_COLORS, cx, y, fonts)

        // Stats — bodyMedium
        if (palette.photoCount > 0) {
            paint.typeface = fonts.regular
            paint.textSize = STATS_SIZE
            paint.color = fonts.ink.faint
            paint.letterSpacing = STATS_LS
            canvas.drawText("${palette.photoCount} photos", cx, y + gap3 + STATS_SIZE, paint)
        }

        drawWordmark(canvas, fonts)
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
        paint.typeface = fonts.light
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
            paint.typeface = fonts.light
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
    ) {
        if (colors.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val bandWidth = width / colors.size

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

            colors.forEachIndexed { index, color ->
                paint.color = android.graphics.Color.rgb(
                    (color.red * 255).roundToInt(),
                    (color.green * 255).roundToInt(),
                    (color.blue * 255).roundToInt(),
                )
                drawRect(
                    x + index * bandWidth, y,
                    x + (index + 1) * bandWidth, y + height,
                    paint,
                )
            }
        }
    }

    private fun drawWordmark(canvas: Canvas, fonts: Fonts, canvasHeight: Int = H_STORY) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.bold
            textSize = WORDMARK_SIZE
            color = fonts.ink.text
            textAlign = Paint.Align.CENTER
            letterSpacing = WORDMARK_LS
        }
        canvas.drawText("HUED", W / 2f, canvasHeight - 32f * S, paint)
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
        val lightItalic: Typeface,
        val regular: Typeface,
        val bold: Typeface,
        val ink: Ink,
    )

    private fun loadFonts(context: Context, ink: Ink): Fonts {
        val light = ResourcesCompat.getFont(context, R.font.outfit_light)
            ?: Typeface.create("sans-serif-light", Typeface.NORMAL)
        return Fonts(
            light = light,
            lightItalic = Typeface.create(light, Typeface.ITALIC),
            regular = ResourcesCompat.getFont(context, R.font.outfit_regular)
                ?: Typeface.create("sans-serif", Typeface.NORMAL),
            bold = ResourcesCompat.getFont(context, R.font.outfit_bold)
                ?: Typeface.create("sans-serif", Typeface.BOLD),
            ink = ink,
        )
    }
}
