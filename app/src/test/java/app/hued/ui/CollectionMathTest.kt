package app.hued.ui

import app.hued.ui.collections.CollectionMath
import app.hued.ui.collections.CollectionQuery
import app.hued.ui.collections.CollectionWords
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId

class CollectionMathTest {

    private val zone = ZoneId.of("UTC")
    private val words = CollectionWords(anyDates = "all dates", from = "from %s", until = "until %s")
    private val third = LocalDate.of(2026, 8, 3).toEpochDay()
    private val twelfth = LocalDate.of(2026, 8, 12).toEpochDay()

    @Test
    fun `the last day of a range is included`() {
        val (start, end) = CollectionMath.millisRange(CollectionQuery(third, twelfth), zone)
        assertEquals(LocalDate.of(2026, 8, 3).atStartOfDay(zone).toInstant().toEpochMilli(), start)
        assertEquals(LocalDate.of(2026, 8, 13).atStartOfDay(zone).toInstant().toEpochMilli(), end)
    }

    @Test
    fun `no dates means all of time`() {
        assertEquals(0L to Long.MAX_VALUE, CollectionMath.millisRange(CollectionQuery(folderPath = "DCIM/Trip"), zone))
    }

    @Test
    fun `dates read naturally, whichever sides are set`() {
        assertEquals("3 Aug 2026 \u2013 12 Aug 2026", CollectionMath.datesLabel(CollectionQuery(third, twelfth), words))
        assertEquals("3 Aug 2026", CollectionMath.datesLabel(CollectionQuery(third, third), words))
        assertEquals("from 3 Aug 2026", CollectionMath.datesLabel(CollectionQuery(startDay = third), words))
        assertEquals("until 12 Aug 2026", CollectionMath.datesLabel(CollectionQuery(endDay = twelfth), words))
        assertNull(CollectionMath.datesLabel(CollectionQuery(), words))
    }

    @Test
    fun `the summary names the dates, the folder, or both`() {
        assertEquals("3 Aug 2026 \u2013 12 Aug 2026 \u00B7 Trip", CollectionMath.summary(CollectionQuery(third, twelfth, "/storage/DCIM/Trip"), words))
        assertEquals("Trip", CollectionMath.summary(CollectionQuery(folderPath = "DCIM/Trip"), words))
        assertEquals("all dates", CollectionMath.summary(CollectionQuery(), words))
    }

    @Test
    fun `a picked day is the same day whatever the phone's time zone`() {
        val utcMidnight = LocalDate.of(2026, 8, 3).atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        assertEquals(third, CollectionMath.epochDayOfUtcMillis(utcMidnight))
    }
}
