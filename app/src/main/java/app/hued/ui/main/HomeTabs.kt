package app.hued.ui.main

import androidx.annotation.StringRes
import app.hued.R
import app.hued.data.model.TimePeriod

/** The tabs across the top of the home screen: the three periods, then collections. */
enum class HomeTab(@StringRes val labelRes: Int, val period: TimePeriod?) {
    WEEK(R.string.period_week, TimePeriod.WEEK),
    MONTH(R.string.period_month, TimePeriod.MONTH),
    YEAR(R.string.period_year, TimePeriod.YEAR),
    COLLECTIONS(R.string.collections, null),
}

/** Which tabs there are and which one is showing. Pure, so the rules can be unit tested. */
object HomeTabs {

    /** Week, month, year — and collections, after year, once there is at least one. */
    fun shown(collectionCount: Int): List<HomeTab> =
        listOf(HomeTab.WEEK, HomeTab.MONTH, HomeTab.YEAR) +
            listOfNotNull(HomeTab.COLLECTIONS.takeIf { collectionCount > 0 })

    /** The tab on show: collections if it was chosen and still exists, otherwise the period's. */
    fun current(onCollections: Boolean, period: TimePeriod, collectionCount: Int): HomeTab =
        if (onCollections && collectionCount > 0) HomeTab.COLLECTIONS else HomeTab.entries.first { it.period == period }

    /**
     * True when the collections tab was showing and the last collection has gone, so the screen
     * should fall back to the year. Not before the collections have been read from storage:
     * "none yet" then only means "not loaded yet".
     */
    fun lostCollections(onCollections: Boolean, loaded: Boolean, collectionCount: Int): Boolean =
        onCollections && loaded && collectionCount == 0

    /** The tab a swipe lands on, or null at either end. [step] is +1 for the next tab, -1 for the one before. */
    fun neighbour(tabs: List<HomeTab>, current: HomeTab, step: Int): HomeTab? =
        tabs.getOrNull(tabs.indexOf(current) + step)?.takeIf { current in tabs }
}
