package app.hued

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
        val openWeekly = intent?.getBooleanExtra("open_weekly", false) ?: false
        setContent {
            HuedApp(openWeekly = openWeekly)
        }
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
