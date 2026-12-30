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

    /** The tab a swipe lands on, or null at either end. [step] is +1 for the next tab, -1 for the one before. */
    fun neighbour(tabs: List<HomeTab>, current: HomeTab, step: Int): HomeTab? =
        tabs.getOrNull(tabs.indexOf(current) + step)?.takeIf { current in tabs }
}

/**
 * Whether the collections tab is the one the user is on, kept right as collections come and go.
 *
 * @param chosen the collections tab is the one to show.
 * @param awaitingSaved a collection has just been saved and the tab should be shown as soon as
 * it appears in the list. Saving is not instant: for a moment after "save" the list still holds
 * what it held before, which for the first collection is nothing.
 */
data class CollectionsTabChoice(val chosen: Boolean = false, val awaitingSaved: Boolean = false) {

    /** The user tapped a tab, or swiped to one. */
    fun select(collections: Boolean): CollectionsTabChoice = CollectionsTabChoice(chosen = collections)

    /** A collection was saved; go to its tab once it is there to be shown. */
    fun saved(): CollectionsTabChoice = copy(awaitingSaved = true)

    /**
     * Brings the choice in line with the collections that exist now.
     * - A saved collection has appeared: show the tab.
     * - The tab was showing and there are none left (the last one was deleted, or the place that
     *   was saved no longer exists): leave it. See [fellBack].
     * Nothing is decided before the list has been read from storage.
     */
    fun given(loaded: Boolean, collectionCount: Int): CollectionsTabChoice = when {
        !loaded -> this
        awaitingSaved && collectionCount > 0 -> CollectionsTabChoice(chosen = true)
        awaitingSaved -> this
        chosen && collectionCount == 0 -> CollectionsTabChoice()
        else -> this
    }

    /** True when [after] has just left the collections tab because there is nothing on it. */
    fun fellBack(after: CollectionsTabChoice): Boolean = chosen && !after.chosen
}
