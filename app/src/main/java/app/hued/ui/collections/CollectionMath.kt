package app.hued.ui.collections

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The dates and the folder a collection is made from. Null means "no limit" on that side. */
data class CollectionQuery(
    val startDay: Long? = null, // epoch day, inclusive
    val endDay: Long? = null, // epoch day, inclusive
    val folderPath: String? = null,
)

/**
 * The few words a collection's summary is built from, so they come from string resources
 * rather than being written into the arithmetic.
 *
 * @param from a template with one %s for the date ("from %s"); [until] likewise.
 */
data class CollectionWords(val anyDates: String, val from: String, val until: String)

/** Date arithmetic and labels for collections. Pure, so it can be unit tested. */
object CollectionMath {

    private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    /**
     * The stretch of time a query covers, in epoch millis, as [start, end). The end day is
     * inclusive for the user, so the stretch runs to the start of the day after it.
     */
    fun millisRange(query: CollectionQuery, zone: ZoneId): Pair<Long, Long> {
        val start = query.startDay?.let { LocalDate.ofEpochDay(it).atStartOfDay(zone).toInstant().toEpochMilli() } ?: 0L
        val end = query.endDay?.let { LocalDate.ofEpochDay(it).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() }
            ?: Long.MAX_VALUE
        return start to end
    }

    /** "3 Aug 2026 – 12 Aug 2026", "from 3 Aug 2026", "until 12 Aug 2026", or null for any date. */
    fun datesLabel(query: CollectionQuery, words: CollectionWords): String? {
        val start = query.startDay?.let { LocalDate.ofEpochDay(it).format(dayFormat) }
        val end = query.endDay?.let { LocalDate.ofEpochDay(it).format(dayFormat) }
        return when {
            start != null && end != null -> if (start == end) start else "$start \u2013 $end"
            start != null -> words.from.format(start)
            end != null -> words.until.format(end)
            else -> null
        }
    }

    /** The last part of a folder path, which is what people call the folder. */
    fun folderLabel(path: String): String = path.trimEnd('/').substringAfterLast('/').ifEmpty { path }

    /** One line that says what a collection is made from: its dates, its folder, or both. */
    fun summary(query: CollectionQuery, words: CollectionWords): String =
        listOfNotNull(
            datesLabel(query, words) ?: words.anyDates.takeIf { query.folderPath == null },
            query.folderPath?.let(::folderLabel),
        )
            .joinToString(" \u00B7 ")

    /** The date picker speaks UTC midnights; an epoch day is that, divided. */
    fun epochDayOfUtcMillis(millis: Long): Long = Math.floorDiv(millis, 86_400_000L)
}
