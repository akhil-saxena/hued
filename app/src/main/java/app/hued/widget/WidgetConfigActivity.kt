package app.hued.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.lifecycleScope
import app.hued.R
import app.hued.data.model.TimePeriod
import app.hued.ui.components.CenteredContent
import app.hued.ui.components.ChoiceRow
import app.hued.ui.components.ScreenHeader
import app.hued.ui.components.SwitchRow
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedTheme
import kotlinx.coroutines.launch

/**
 * Sets up one placed widget: which period it shows, whether it carries a caption and the hued
 * mark, and whether it is light, dark or follows the system. Android opens this from a widget's
 * own "reconfigure" control (Android 12 and later); a widget that is never set up keeps the
 * defaults, which are the widget as it always was.
 */
class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        // Leaving without "done" changes nothing.
        setResult(RESULT_CANCELED, result)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // The year band always shows this year, so it has no period to choose.
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider?.className
        val isYearBand = provider == HuedYearBandWidgetProvider::class.java.name
        // The period this kind of widget was made for. Choosing it is the same as never choosing.
        val ownPeriod = if (provider == HuedMonthWidgetProvider::class.java.name) TimePeriod.MONTH else TimePeriod.WEEK

        lifecycleScope.launch {
            val glanceId = try {
                GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(widgetId)
            } catch (e: IllegalArgumentException) {
                finish()
                return@launch
            }
            val saved = widgetOptions(this@WidgetConfigActivity, glanceId)

            setContent {
                var options by remember { mutableStateOf(saved) }
                HuedTheme {
                    CenteredContent(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(horizontal = HuedSpacing.screen),
                        ) {
                            ScreenHeader(
                                title = stringResource(R.string.widget_setup),
                                actionLabel = stringResource(R.string.done),
                                onAction = {
                                    lifecycleScope.launch {
                                        updateAppWidgetState(this@WidgetConfigActivity, glanceId) { prefs ->
                                            val period = options.period
                                            if (period == null) prefs.remove(OPTION_PERIOD) else prefs[OPTION_PERIOD] = period.name
                                            prefs[OPTION_CAPTION] = options.showCaption
                                            prefs[OPTION_WORDMARK] = options.showWordmark
                                            prefs[OPTION_THEME] = options.theme.name
                                        }
                                        HuedWidgets.updateAll(this@WidgetConfigActivity)
                                        setResult(RESULT_OK, result)
                                        finish()
                                    }
                                },
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            if (!isYearBand) {
                                val periods = listOf(TimePeriod.WEEK, TimePeriod.MONTH, TimePeriod.YEAR)
                                ChoiceRow(
                                    title = stringResource(R.string.widget_shows),
                                    options = listOf(
                                        stringResource(R.string.period_week),
                                        stringResource(R.string.period_month),
                                        stringResource(R.string.period_year),
                                    ),
                                    selectedIndex = periods.indexOf(options.period ?: ownPeriod),
                                    onSelect = { options = options.copy(period = periods[it].takeIf { p -> p != ownPeriod }) },
                                )
                            }
                            SwitchRow(stringResource(R.string.widget_caption), options.showCaption) {
                                options = options.copy(showCaption = it)
                            }
                            SwitchRow(stringResource(R.string.share_option_mark), options.showWordmark) {
                                options = options.copy(showWordmark = it)
                            }
                            // Colours cover the other widgets edge to edge. Only the year has gaps, for
                            // weeks without photos, where light or dark can be seen.
                            if (isYearBand) {
                                val themes = WidgetTheme.entries
                                ChoiceRow(
                                    title = stringResource(R.string.widget_theme),
                                    options = listOf(
                                        stringResource(R.string.widget_theme_auto),
                                        stringResource(R.string.widget_theme_light),
                                        stringResource(R.string.widget_theme_dark),
                                    ),
                                    selectedIndex = themes.indexOf(options.theme),
                                    onSelect = { options = options.copy(theme = themes[it]) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
