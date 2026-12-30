package app.hued.widget

import androidx.compose.ui.graphics.toArgb
import androidx.glance.Image
import androidx.glance.ImageProvider
import app.hued.ui.theme.WordmarkSpec
import android.content.Context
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
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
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

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val options = widgetOptions(context, id)
        val shown = options.period ?: period
        var hexColors = emptyList<String>()
        // Until there is a palette, the caption is the tagline beside the mark.
        var label = context.getString(R.string.tagline)

        try {
            val db = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java).database()
            val palette = withContext(Dispatchers.IO) { db.periodPaletteDao().getLatestByType(shown.name).firstOrNull() }
            if (palette != null) {
                hexColors = widgetJson.decodeFromString<List<String>>(palette.colors)
                // Only claim "this week" when the newest stored palette really is the live one.
                val isCurrent = palette.startDate == DateUtils.startOf(shown, LocalDate.now()).toEpochDay()
                label = context.getString(
                    // Its own period keeps its own wording (the square one is shorter).
                    if (shown == period) (if (isCurrent) currentLabel else latestLabel) else captionFor(shown, isCurrent),
                )
            }
        } catch (e: Exception) {
            android.util.Log.w("PaletteWidget", "Failed to load palette", e)
        }

        val isDark = options.isDark(systemIsDark(context))
        provideContent {
            WidgetContent(label, hexColors.map(::parseColor), isDark, options)
        }
    }
}

/** This year so far: one stripe per week, in that week's leading colour. */
class HuedYearBandWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val options = widgetOptions(context, id)
        val isDark = options.isDark(systemIsDark(context))
        var stripes = emptyList<Color>()
        try {
            val db = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java).database()
            val weeks = withContext(Dispatchers.IO) { db.periodPaletteDao().getAllByType(TimePeriod.WEEK.name).firstOrNull() }.orEmpty()
            val today = LocalDate.now()
            // A week without photos is a gap: a stripe of the canvas, a shade off.
            val gap = if (isDark) Color(0xFF242220) else Color(0xFFECEAE6)
            stripes = InsightsMath.stripes(
                weeks.associate { it.startDate to parseColor(it.dominantColor) },
                DateUtils.startOfWeek(LocalDate.of(today.year, 1, 1)),
                DateUtils.startOfWeek(today),
            ).map { it ?: gap }.takeIf { weeks.isNotEmpty() }.orEmpty()
        } catch (e: Exception) {
            android.util.Log.w("YearBandWidget", "Failed to load weeks", e)
        }
        val label = context.getString(if (stripes.isEmpty()) R.string.tagline else R.string.year_so_far)
        provideContent { WidgetContent(label, stripes, isDark, options) }
    }
}

/** One colour: the one that led the newest week (or month, or year), with its name. */
class HuedColorWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val options = widgetOptions(context, id)
        var colors = emptyList<Color>()
        var label = context.getString(R.string.tagline)
        try {
            val entryPoint = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
            val palette = withContext(Dispatchers.IO) {
                entryPoint.database().periodPaletteDao().getLatestByType((options.period ?: TimePeriod.WEEK).name).firstOrNull()
            }
            if (palette != null) {
                colors = listOf(parseColor(palette.dominantColor))
                label = entryPoint.colorNamer().getName(palette.dominantColor).lowercase()
            }
        } catch (e: Exception) {
            android.util.Log.w("ColorWidget", "Failed to load palette", e)
        }
        val isDark = options.isDark(systemIsDark(context))
        provideContent { WidgetContent(label, colors, isDark, options) }
    }
}

/**
 * The colours are the widget: the bands fill it edge to edge. A translucent footer carries the
 * caption and the hued mark, so both stay readable whatever colours sit behind them. Either can
 * be switched off; with both off there is no footer at all.
 */
@Composable
private fun WidgetContent(label: String, colors: List<Color>, isDark: Boolean, options: WidgetOptions) {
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
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ColorProvider(footerBackground))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (showCaption) label else "",
                    maxLines = 1,
                    style = TextStyle(color = ColorProvider(footerText), fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    modifier = GlanceModifier.defaultWeight(),
                )
                if (showWordmark) {
                    // Widgets cannot use the app's typeface, so the mark is drawn as a picture of itself.
                    val context = LocalContext.current
                    val mark = WordmarkSpec.bitmap(
                        context,
                        sizePx = 15f * context.resources.displayMetrics.scaledDensity,
                        color = footerText.toArgb(),
                    )
                    Image(provider = ImageProvider(mark), contentDescription = WordmarkSpec.TEXT)
                }
            }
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
