package app.hued.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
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
import app.hued.ui.theme.inkOn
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

class HuedWidget : GlanceAppWidget() {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        var hexColors = emptyList<String>()
        var label = context.getString(R.string.app_name)

        try {
            val entryPoint = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
            val db = entryPoint.database()

            val paletteEntity = withContext(Dispatchers.IO) {
                db.periodPaletteDao().getLatestByType(TimePeriod.WEEK.name).firstOrNull()
            }

            if (paletteEntity != null) {
                hexColors = json.decodeFromString<List<String>>(paletteEntity.colors)
                // "This week" was hardcoded — both untranslated and untrue whenever the newest
                // stored week is an older one (no photos yet this week).
                val isCurrentWeek =
                    paletteEntity.startDate == DateUtils.startOfWeek(LocalDate.now()).toEpochDay()
                label = if (isCurrentWeek) {
                    context.getString(R.string.this_week)
                } else {
                    context.getString(R.string.widget_latest_week)
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("HuedWidget", "Failed to load palette", e)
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
 * The palette is the widget: the bands fill it edge to edge, and the label sits on the first band
 * in whichever of black or white reads on that colour.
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
    val labelColor = if (colors.isEmpty()) {
        if (isDark) Color(0xFFEDEBE8) else Color(0xFF2A2826)
    } else {
        inkOn(colors.first())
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
        Text(
            text = label,
            maxLines = 1,
            style = TextStyle(
                color = ColorProvider(labelColor),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            ),
            modifier = GlanceModifier.padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}

class HuedWidgetProvider : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HuedWidget()
}
