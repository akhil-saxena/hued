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
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.fillMaxHeight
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
}

/**
 * A widget that shows the newest palette of one [period]. Each size on offer is its own subclass,
 * because the launcher tells widgets apart by class.
 *
 * @param currentLabel the caption when the palette covers the live period.
 * @param latestLabel the caption when the newest palette is an older one.
 */
abstract class PaletteWidget(
    private val period: TimePeriod,
    @StringRes private val currentLabel: Int,
    @StringRes private val latestLabel: Int,
) : GlanceAppWidget() {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        var hexColors = emptyList<String>()
        // Until there is a palette, the caption is the tagline beside the mark.
        var label = context.getString(R.string.tagline)

        try {
            val entryPoint = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
            val db = entryPoint.database()

            val paletteEntity = withContext(Dispatchers.IO) {
                db.periodPaletteDao().getLatestByType(period.name).firstOrNull()
            }

            if (paletteEntity != null) {
                hexColors = json.decodeFromString<List<String>>(paletteEntity.colors)
                // Only claim "this week" when the newest stored palette really is the live one.
                val isCurrent = paletteEntity.startDate == DateUtils.startOf(period, LocalDate.now()).toEpochDay()
                label = context.getString(if (isCurrent) currentLabel else latestLabel)
            }
        } catch (e: Exception) {
            android.util.Log.w("PaletteWidget", "Failed to load palette", e)
        }

        // This Glance version has no day/night ColorProvider, so resolve night mode from config here.
        val isDark = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

        provideContent {
            WidgetContent(label = label, hexColors = hexColors, isDark = isDark)
        }
    }
}

/**
 * The palette is the widget: the bands fill it edge to edge. A translucent footer carries the
 * caption and the hued mark, so both stay readable whatever colours sit behind them.
 */
@Composable
private fun WidgetContent(label: String, hexColors: List<String>, isDark: Boolean) {
    val canvas = if (isDark) Color(0xFF141312) else Color(0xFFF8F7F5)
    val colors = hexColors.map { hex ->
        try {
            Color(hex.toColorInt())
        } catch (_: Exception) {
            Color.Gray
        }
    }
    val hasPalette = colors.isNotEmpty()
    // On a palette the footer is a dark veil with white text; with nothing to show yet it is
    // plain text on the canvas.
    // The veil is 60% black: white text on it stays above 5.7:1 even over a white band. A lighter
    // veil let the caption wash out on pale palettes.
    val footerBackground = if (hasPalette) Color(0x99000000) else Color.Transparent
    val footerText = when {
        hasPalette -> Color.White
        isDark -> Color(0xFFEDEBE8)
        else -> Color(0xFF2A2826)
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(canvas))
            .cornerRadius(20.dp)
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = Alignment.BottomStart,
    ) {
        Row(modifier = GlanceModifier.fillMaxSize()) {
            colors.forEach { color ->
                Spacer(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .fillMaxHeight()
                        .background(ColorProvider(color)),
                )
            }
        }
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(ColorProvider(footerBackground))
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                maxLines = 1,
                style = TextStyle(color = ColorProvider(footerText), fontSize = 13.sp, fontWeight = FontWeight.Medium),
                modifier = GlanceModifier.defaultWeight(),
            )
            // Widgets cannot use the app's typeface, so the mark is drawn as a picture of itself.
            val context = LocalContext.current
            val mark = WordmarkSpec.bitmap(
                context,
                sizePx = 15f * context.resources.displayMetrics.scaledDensity,
                color = footerText.toArgb(),
            )
            Image(
                provider = ImageProvider(mark),
                contentDescription = WordmarkSpec.TEXT,
            )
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

object HuedWidgets {
    /** Redraws every placed hued widget, of every size. One failing never stops the others. */
    suspend fun updateAll(context: Context) {
        listOf(HuedWidget(), HuedSquareWidget(), HuedMonthWidget()).forEach { widget ->
            try {
                widget.updateAll(context)
            } catch (e: Exception) {
                android.util.Log.w("HuedWidgets", "Widget refresh failed", e)
            }
        }
    }
}
