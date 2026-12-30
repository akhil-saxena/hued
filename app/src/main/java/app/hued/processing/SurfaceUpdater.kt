package app.hued.processing

import android.content.Context
import app.hued.wallpaper.WallpaperUpdater
import app.hued.widget.HuedWidgets
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Redraws the widgets and, when the user asked for it, the wallpaper. */
@Singleton
class SurfaceUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val wallpaperUpdater: WallpaperUpdater,
) : PaletteSurfaces {
    override suspend fun refresh() {
        HuedWidgets.updateAll(context)
        wallpaperUpdater.refresh()
    }
}
