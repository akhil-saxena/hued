package app.hued.widget

import androidx.compose.ui.graphics.toArgb
import androidx.glance.Image
import androidx.glance.ImageProvider
import app.hued.ui.theme.WordmarkSpec
import android.content.Context
import kotlinx.coroutines.flow.catch
import app.hued.data.local.entity.PeriodPaletteEntity
import androidx.glance.layout.Spacer
import androidx.glance.currentState
import androidx.glance.appwidget.SizeMode
import androidx.glance.LocalSize
import androidx.datastore.preferences.core.Preferences
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import android.util.TypedValue
import android.text.TextUtils
import android.text.TextPaint
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.unit.ColorProvider
import app.hued.MainActivity
import app.hued.R
import app.hued.data.local.HuedDatabase
import app.hued.data.model.TimePeriod
import app.hued.util.DateUtils
import app.hued.processing.ColorNamer
import app.hued.ui.insights.InsightsMath
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.LocalDate
import androidx.core.graphics.toColorInt

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun database(): HuedDatabase
    fun colorNamer(): ColorNamer
}

internal val OPTION_PERIOD = stringPreferencesKey(WidgetOptions.KEY_PERIOD)
internal val OPTION_CAPTION = booleanPreferencesKey(WidgetOptions.KEY_CAPTION)
internal val OPTION_WORDMARK = booleanPreferencesKey(WidgetOptions.KEY_WORDMARK)
internal val OPTION_THEME = stringPreferencesKey(WidgetOptions.KEY_THEME)

/** How this placed widget was set up, or the defaults if it never was. */
internal suspend fun widgetOptions(context: Context, id: GlanceId): WidgetOptions = try {
    val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
    WidgetOptions.from(prefs[OPTION_PERIOD], prefs[OPTION_CAPTION], prefs[OPTION_WORDMARK], prefs[OPTION_THEME])
} catch (e: Exception) {
    WidgetOptions()
}

private fun systemIsDark(context: Context): Boolean =
    (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES

private val widgetJson = Json { ignoreUnknownKeys = true }

private fun parseColor(hex: String): Color = try {
    Color(hex.toColorInt())
} catch (_: Exception) {
    Color.Gray
}

/**
 * The colours as equal upright bands, each drawn wide enough that stretching the picture to the
 * widget's size keeps the edges between them hard.
 */
private fun bandsBitmap(colors: List<Color>): android.graphics.Bitmap {
    val band = (BANDS_WIDTH_PX / colors.size).coerceAtLeast(8)
    val bitmap = androidx.core.graphics.createBitmap(band * colors.size, 8)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = android.graphics.Paint()
    colors.forEachIndexed { index, color ->
        paint.color = color.toArgb()
        canvas.drawRect((index * band).toFloat(), 0f, ((index + 1) * band).toFloat(), 8f, paint)
    }
    return bitmap
}

private const val BANDS_WIDTH_PX = 1200

/** The caption for a palette of [period], when the widget shows a period other than its own. */
private fun captionFor(period: TimePeriod, isCurrent: Boolean): Int = when (period) {
    TimePeriod.WEEK -> if (isCurrent) R.string.widget_this_week else R.string.widget_latest_week
    TimePeriod.MONTH -> if (isCurrent) R.string.widget_this_month else R.string.widget_latest_month
    TimePeriod.YEAR -> if (isCurrent) R.string.widget_this_year else R.string.widget_latest_year
}

/** How this widget is set up, read as it is drawn, so a change shows at once. */
@Composable
private fun currentOptions(): WidgetOptions {
    val prefs = currentState<Preferences>()
    return WidgetOptions.from(prefs[OPTION_PERIOD], prefs[OPTION_CAPTION], prefs[OPTION_WORDMARK], prefs[OPTION_THEME])
}

private fun database(context: Context): HuedDatabase =
    EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java).database()

/**
 * The newest palette of [period], followed while the widget is live. After it is drawn a widget
 * stays live for a little under a minute, and in that time an "update" only draws again what it
 * already holds: anything loaded once, up front, would be stale. When [period] changes the old
 * palette stays until the new one is here.
 */
@Composable
private fun latestPalette(context: Context, period: TimePeriod, initial: PeriodPaletteEntity?): PeriodPaletteEntity? {
    val palette by produceState(initial, period) {
        database(context).periodPaletteDao().getLatestByType(period.name)
            .catch { android.util.Log.w("HuedWidget", "Failed to follow the palette", it) }
            .collect { value = it }
    }
    return palette
}

/** What to draw first, so that a widget never starts out empty when there is something to show. */
private suspend fun firstPalette(context: Context, id: GlanceId, own: TimePeriod): PeriodPaletteEntity? = try {
    val period = widgetOptions(context, id).period ?: own
    withContext(Dispatchers.IO) { database(context).periodPaletteDao().getLatestByType(period.name).firstOrNull() }
} catch (e: Exception) {
    android.util.Log.w("HuedWidget", "Failed to load the palette", e)
    null
}

/**
 * A widget that shows the newest palette of one period. Each size on offer is its own subclass,
 * because the launcher tells widgets apart by class. [period] is what it shows unless the widget
 * has been set up to show another.
 */
abstract class PaletteWidget(
    private val period: TimePeriod,
    @StringRes private val currentLabel: Int,
    @StringRes private val latestLabel: Int,
) : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = firstPalette(context, id, period)
        provideContent {
            val options = currentOptions()
            val palette = latestPalette(context, options.period ?: period, first)
            // What the palette in hand is of, which for a moment after a change is the old period.
            val shown = TimePeriod.entries.firstOrNull { it.name == palette?.periodType } ?: period
            val label = if (palette == null) {
                // Until there is a palette, the caption is the tagline beside the mark.
                context.getString(R.string.tagline)
            } else {
                // Only claim "this week" when the newest stored palette really is the live one.
                val isCurrent = palette.startDate == DateUtils.startOf(shown, LocalDate.now()).toEpochDay()
                // Its own period keeps its own wording (the square one is shorter).
                context.getString(
                    if (shown == period) (if (isCurrent) currentLabel else latestLabel) else captionFor(shown, isCurrent),
                )
            }
            WidgetContent(label, palette?.let(::colorsOf).orEmpty(), options)
        }
    }
}

private fun colorsOf(palette: PeriodPaletteEntity): List<Color> = try {
    widgetJson.decodeFromString<List<String>>(palette.colors).map(::parseColor)
} catch (e: Exception) {
    android.util.Log.w("HuedWidget", "Unreadable palette", e)
    emptyList()
}

/** This year so far: one stripe per week, in that week's leading colour. */
class HuedYearBandWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = try {
            withContext(Dispatchers.IO) { database(context).periodPaletteDao().getAllByType(TimePeriod.WEEK.name).firstOrNull() }.orEmpty()
        } catch (e: Exception) {
            android.util.Log.w("YearBandWidget", "Failed to load weeks", e)
            emptyList()
        }
        provideContent {
            val options = currentOptions()
            val weeks by produceState(first) {
                database(context).periodPaletteDao().getAllByType(TimePeriod.WEEK.name)
                    .catch { android.util.Log.w("YearBandWidget", "Failed to follow weeks", it) }
                    .collect { value = it }
            }
            val today = LocalDate.now()
            // A week without photos is a gap: a stripe of the canvas, a shade off.
            val gap = if (options.isDark(systemIsDark(LocalContext.current))) Color(0xFF242220) else Color(0xFFECEAE6)
            val stripes = InsightsMath.stripes(
                weeks.associate { it.startDate to parseColor(it.dominantColor) },
                DateUtils.startOfWeek(LocalDate.of(today.year, 1, 1)),
                DateUtils.startOfWeek(today),
            ).map { it ?: gap }.takeIf { weeks.isNotEmpty() }.orEmpty()
            val label = context.getString(if (stripes.isEmpty()) R.string.tagline else R.string.year_so_far)
            WidgetContent(label, stripes, options)
        }
    }
}

/** One colour: the one that led the newest week (or month, or year), with its name. */
class HuedColorWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = firstPalette(context, id, TimePeriod.WEEK)
        val namer = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java).colorNamer()
        provideContent {
            val options = currentOptions()
            val palette = latestPalette(context, options.period ?: TimePeriod.WEEK, first)
            val label = palette?.let { namer.getName(it.dominantColor).lowercase() } ?: context.getString(R.string.tagline)
            WidgetContent(label, listOfNotNull(palette?.let { parseColor(it.dominantColor) }), options)
        }
    }
}

/**
 * The colours are the widget: the bands fill it edge to edge. A translucent footer carries the
 * caption and the hued mark, so both stay readable whatever colours sit behind them. Either can
 * be switched off; with both off there is no footer at all.
 */
@Composable
private fun WidgetContent(label: String, colors: List<Color>, options: WidgetOptions) {
    val context = LocalContext.current
    val isDark = options.isDark(systemIsDark(context))
    val canvas = if (isDark) Color(0xFF141312) else Color(0xFFF8F7F5)
    val hasPalette = colors.isNotEmpty()
    // The veil is 60% black: white text on it stays above 5.7:1 even over a white band. A lighter
    // veil let the caption wash out on pale palettes.
    val footerBackground = if (hasPalette) Color(0x99000000) else Color.Transparent
    val footerText = when {
        hasPalette -> Color.White
        isDark -> Color(0xFFEDEBE8)
        else -> Color(0xFF2A2826)
    }
    // With nothing to show yet the footer is all there is, so it stays whatever was chosen.
    val showCaption = options.showCaption || !hasPalette
    val showWordmark = options.showWordmark || !hasPalette

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(canvas))
            .cornerRadius(20.dp)
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = Alignment.BottomStart,
    ) {
        if (hasPalette) {
            // One picture of the bands, stretched to fill. A widget row holds at most ten
            // children, which a year of weeks — or a palette of more than ten colours — exceeds.
            Image(
                provider = ImageProvider(bandsBitmap(colors)),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
        if (showCaption || showWordmark) {
            // Widgets cannot use the app's typeface, so the words are drawn as pictures of themselves.
            val metrics = context.resources.displayMetrics
            val captionPaint = WordmarkSpec.paint(context, sp(metrics, 13f), footerText.toArgb())
            val markPaint = WordmarkSpec.paint(context, sp(metrics, 15f), footerText.toArgb())
            val width = LocalSize.current.width.value
            val padding = if (width < NARROW_WIDTH) FOOTER_PADDING_NARROW else FOOTER_PADDING
            val room = (width - 2 * padding) * metrics.density
            val fit = FooterFit.of(
                captionWidth = if (showCaption) captionPaint.measureText(label) else 0f,
                markWidth = if (showWordmark) markPaint.measureText(WordmarkSpec.TEXT) else 0f,
                gap = 10 * metrics.density,
                room = room,
            )
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ColorProvider(footerBackground))
                    .padding(horizontal = padding.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showCaption) {
                    // A long colour name on the smallest widget takes two lines, a little smaller.
                    val lines = FooterFit.lines(label, fit.captionRoom) { captionPaint.measureText(it) }
                    val widest = lines.maxOf { captionPaint.measureText(it) }
                    val size = (13f * fit.captionRoom / widest).coerceIn(MIN_CAPTION_SP, 13f)
                    val linePaint = WordmarkSpec.paint(context, sp(metrics, size), footerText.toArgb())
                    Column {
                        lines.forEachIndexed { index, line ->
                            val text = TextUtils.ellipsize(line, TextPaint(linePaint), fit.captionRoom, TextUtils.TruncateAt.END).toString()
                            Image(
                                provider = ImageProvider(WordmarkSpec.bitmap(text.ifEmpty { line }, linePaint)),
                                // Said once, whole, by the first line.
                                contentDescription = label.takeIf { index == 0 },
                            )
                        }
                    }
                }
                Spacer(modifier = GlanceModifier.defaultWeight())
                if (fit.showMark) {
                    Image(
                        provider = ImageProvider(WordmarkSpec.bitmap(WordmarkSpec.TEXT, markPaint)),
                        contentDescription = WordmarkSpec.TEXT,
                    )
                }
            }
        }
    }
}

private const val FOOTER_PADDING = 14
private const val FOOTER_PADDING_NARROW = 8
private const val NARROW_WIDTH = 100f
private const val MIN_CAPTION_SP = 9.5f

private fun sp(metrics: android.util.DisplayMetrics, value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, metrics)

/**
 * What a widget's footer has room for. When the caption and the mark do not fit side by side the
 * mark gives way: the caption is what the widget says, the mark only who says it.
 */
internal data class FooterFit(val showMark: Boolean, val captionRoom: Float) {
    companion object {
        fun of(captionWidth: Float, markWidth: Float, gap: Float, room: Float): FooterFit {
            if (markWidth <= 0f) return FooterFit(false, room)
            if (captionWidth <= 0f) return FooterFit(true, 0f)
            val besideMark = room - markWidth - gap
            return if (captionWidth <= besideMark) FooterFit(true, besideMark) else FooterFit(false, room)
        }

        /** [caption] on one line if it fits in [room], otherwise broken at the space that leaves the shortest lines. */
        fun lines(caption: String, room: Float, measure: (String) -> Float): List<String> {
            if (measure(caption) <= room) return listOf(caption)
            return caption.indices.filter { caption[it] == ' ' }
                .map { listOf(caption.substring(0, it), caption.substring(it + 1)) }
                .minByOrNull { pair -> pair.maxOf(measure) }
                ?: listOf(caption)
        }
    }
}

/** 3×1 — this week. The original widget; its class names stay so placed widgets keep working. */
class HuedWidget : PaletteWidget(TimePeriod.WEEK, R.string.widget_this_week, R.string.widget_latest_week)

/** 2×2 — this week, as a square. Narrower, so its caption is the short form. */
class HuedSquareWidget : PaletteWidget(TimePeriod.WEEK, R.string.this_week, R.string.widget_latest_week_short)

/** 4×1 — this month. */
class HuedMonthWidget : PaletteWidget(TimePeriod.MONTH, R.string.widget_this_month, R.string.widget_latest_month)

class HuedWidgetProvider : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HuedWidget()
}

class HuedSquareWidgetProvider : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HuedSquareWidget()
}

class HuedMonthWidgetProvider : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HuedMonthWidget()
}

class HuedYearBandWidgetProvider : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HuedYearBandWidget()
}

class HuedColorWidgetProvider : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HuedColorWidget()
}

object HuedWidgets {
    /** Redraws every placed hued widget, of every kind. One failing never stops the others. */
    suspend fun updateAll(context: Context) {
        listOf(HuedWidget(), HuedSquareWidget(), HuedMonthWidget(), HuedYearBandWidget(), HuedColorWidget()).forEach { widget ->
            try {
                widget.updateAll(context)
            } catch (e: Exception) {
                android.util.Log.w("HuedWidgets", "Widget refresh failed", e)
            }
        }
    }
}
