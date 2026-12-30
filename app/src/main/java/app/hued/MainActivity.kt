package app.hued

import app.hued.data.model.TimePeriod
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.hued.ui.HuedApp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Default edge-to-edge uses auto system-bar styles that adapt icon colors to light/dark.
        enableEdgeToEdge()
        // Phones stay upright: the layouts are built for a tall screen. Tablets and unfolded
        // phones are free to turn, since holding those sideways is normal.
        if (resources.configuration.smallestScreenWidthDp < 600) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        cleanShareCache()
        // A note that was tapped says where to open: the week, the month, or a year's recap.
        val recapYear = intent?.getIntExtra(EXTRA_OPEN_RECAP_YEAR, 0)?.takeIf { it > 0 }
        val openPeriod = when {
            intent?.getBooleanExtra(EXTRA_OPEN_WEEK, false) == true -> TimePeriod.WEEK
            intent?.getBooleanExtra(EXTRA_OPEN_MONTH, false) == true -> TimePeriod.MONTH
            else -> null
        }
        setContent {
            HuedApp(openPeriod = openPeriod, openRecapYear = recapYear)
        }
    }

    companion object {
        const val EXTRA_OPEN_WEEK = "open_weekly"
        const val EXTRA_OPEN_MONTH = "open_month"
        const val EXTRA_OPEN_RECAP_YEAR = "open_recap_year"
    }

    /**
     * Share cards are throwaway files handed to other apps. Clearing them is housekeeping, not
     * startup work — doing the listFiles()/delete() walk inline on the main thread delayed the
     * first frame for as long as the directory took to enumerate.
     */
    private fun cleanShareCache() {
        val dir = java.io.File(cacheDir, "share_cards")
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                if (dir.exists()) dir.listFiles()?.forEach { it.delete() }
            }.onFailure {
                android.util.Log.w("MainActivity", "Failed to clean share cache", it)
            }
        }
    }
}
