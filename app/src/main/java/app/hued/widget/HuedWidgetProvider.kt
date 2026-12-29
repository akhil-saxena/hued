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
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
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

class HuedWidget : GlanceAppWidget() {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        var hexColors = emptyList<String>()
        var label = context.getString(R.string.app_name)
        var tagline = context.getString(R.string.tagline)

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
            WidgetContent(label = label, tagline = tagline, hexColors = hexColors, isDark = isDark)
        }
    }
}

@Composable
private fun WidgetContent(label: String, tagline: String, hexColors: List<String>, isDark: Boolean) {
    val bgColor = ColorProvider(if (isDark) Color(0xFF141312) else Color(0xFFF8F7F5))
    val textColor = ColorProvider(if (isDark) Color(0xFFEDEBE8) else Color(0xFF2A2826))
    val mutedColor = ColorProvider(if (isDark) Color(0xFF9C9893) else Color(0xFF504E4C))
    val placeholderColor = ColorProvider(if (isDark) Color(0xFF2A2826) else Color(0xFFE0DDD8))

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bgColor)
            .clickable(actionStartActivity<MainActivity>())
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = label,
                style = TextStyle(color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Normal),
            )
            Text(
                text = tagline,
                style = TextStyle(color = mutedColor, fontSize = 9.sp, fontWeight = FontWeight.Normal),
            )
        }
        Spacer(modifier = GlanceModifier.width(12.dp))
        Row(modifier = GlanceModifier.defaultWeight().height(36.dp)) {
            if (hexColors.isNotEmpty()) {
                hexColors.forEach { hex ->
                    val color = try {
                        Color(hex.toColorInt())
                    } catch (_: Exception) { Color.Gray }
                    Spacer(
                        modifier = GlanceModifier.defaultWeight().height(36.dp).background(ColorProvider(color)),
                    )
                }
            } else {
                Spacer(
                    modifier = GlanceModifier.defaultWeight().height(36.dp).background(placeholderColor),
                )
            }
        }
    }
}

class HuedWidgetProvider : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HuedWidget()
}
