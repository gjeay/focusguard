package app.focusguard.stats

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComparisonsTest {

    private fun row(date: LocalDate, hour: Int, seconds: Long, key: String = "app:a", background: Boolean = false) =
        UsageRow(key, date, hour, seconds, 0, background)

    @Test
    fun `today against yesterday until the same time`() {
        val now = LocalDateTime.of(2026, 12, 2, 14, 15) // Wednesday 14:15
        val today = now.toLocalDate()
        val yesterday = today.minusDays(1)
        val rows = listOf(
            row(today, 9, 1200),
            row(today, 14, 300),
            row(yesterday, 9, 600),
            row(yesterday, 14, 2400), // a quarter of it counts: 600
            row(yesterday, 20, 3600), // after 14:15: not counted
        )
        val c = Comparisons.compare(rows, Period.TODAY, now)
        assertEquals(1500L, c.current)
        assertEquals(1200L, c.previous)
        assertEquals(300L, c.diff)
        assertEquals(25, c.percent)
    }

    @Test
    fun `week so far against the same days last week`() {
        val now = LocalDateTime.of(2026, 12, 2, 12, 0) // Wednesday
        val rows = listOf(
            row(LocalDate.of(2026, 11, 30), 10, 1000), // this Monday
            row(LocalDate.of(2026, 12, 2), 10, 1000), // today
            row(LocalDate.of(2026, 11, 23), 10, 500), // last Monday
            row(LocalDate.of(2026, 11, 25), 10, 500), // last Wednesday, before 12:00
            row(LocalDate.of(2026, 11, 25), 18, 900), // last Wednesday, after 12:00: not counted
            row(LocalDate.of(2026, 11, 26), 10, 900), // last Thursday: not counted
        )
        val c = Comparisons.compare(rows, Period.WEEK, now)
        assertEquals(2000L, c.current)
        assertEquals(1000L, c.previous)
        assertEquals(100, c.percent)
    }

    @Test
    fun `month so far against the same days last month`() {
        val now = LocalDateTime.of(2026, 12, 10, 23, 59, 59)
        val rows = listOf(
            row(LocalDate.of(2026, 12, 1), 10, 3000),
            row(LocalDate.of(2026, 11, 1), 10, 1000),
            row(LocalDate.of(2026, 11, 10), 10, 1000),
            row(LocalDate.of(2026, 11, 11), 10, 5000), // after the 10th: not counted
        )
        val c = Comparisons.compare(rows, Period.MONTH, now)
        assertEquals(3000L, c.current)
        assertEquals(2000L, c.previous)
        assertEquals(1000L, c.diff)
        assertEquals(50, c.percent)
    }

    @Test
    fun `31st against a shorter month uses all of it`() {
        val now = LocalDateTime.of(2027, 3, 31, 12, 0)
        val rows = listOf(row(LocalDate.of(2027, 2, 28), 20, 600), row(LocalDate.of(2027, 3, 31), 9, 300))
        val c = Comparisons.compare(rows, Period.MONTH, now)
        assertEquals(300L, c.current)
        assertEquals(600L, c.previous)
        assertEquals(-50, c.percent)
    }

    @Test
    fun `no percentage without a previous period`() {
        val now = LocalDateTime.of(2026, 12, 2, 12, 0)
        val c = Comparisons.compare(listOf(row(now.toLocalDate(), 9, 60)), Period.TODAY, now)
        assertEquals(0L, c.previous)
        assertNull(c.percent)
    }

    @Test
    fun `daily average over the days so far`() {
        val wednesday = LocalDate.of(2026, 12, 2)
        assertEquals(3, Comparisons.elapsedDays(Period.WEEK, wednesday))
        assertEquals(1200L, Comparisons.dailyAverage(3600, Period.WEEK, wednesday))
        assertEquals(2, Comparisons.elapsedDays(Period.MONTH, wednesday))
    }

    @Test
    fun `targets become daily figures and are sorted worst first`() {
        val today = LocalDate.of(2026, 12, 2) // Wednesday, December has 31 days
        val cats = mapOf("app:yt" to Category.DISTRACTING, "app:mail" to Category.PRODUCTIVE)
        val categoryOf = { k: String -> cats[k] ?: Category.NEUTRAL }
        val rows = listOf(
            row(LocalDate.of(2026, 11, 30), 9, 3 * 3600L, "app:yt"),
            row(today, 9, 3600, "app:mail"),
            row(today, 10, 1800, "app:insta"),
            row(LocalDate.of(2026, 11, 29), 9, 99_999, "app:yt"), // last week: outside
        )
        val targets = listOf(
            ScreenTarget(1, TargetPeriod.WEEK, TargetScope.ALL, minutes = 21 * 60), // 3 h a day
            ScreenTarget(2, TargetPeriod.WEEK, TargetScope.APP, "insta", minutes = 70), // 10 min a day
            ScreenTarget(3, TargetPeriod.DAY, TargetScope.APP, "yt", minutes = 30),
            ScreenTarget(4, TargetPeriod.MONTH, TargetScope.DISTRACTING, minutes = 31 * 60), // not in the week view
        )
        val p = TargetsCalc.evaluate(targets, rows, Period.WEEK, today, categoryOf)
        assertEquals(listOf(1L, 3L, 2L), p.map { it.target.id })
        // All apps: 4.5 h over 3 days = 5400 s a day, target 3 h a day.
        assertEquals(5400L, p[0].usedSeconds)
        assertEquals(10800L, p[0].limitSeconds)
        // YouTube: 1 h a day against 30 min: +30 min (+100%), worst app first.
        assertEquals(3600L, p[1].usedSeconds)
        assertEquals(1800L, p[1].diff)
        assertEquals(100, p[1].percent)
        // Instagram: 10 min a day against 10 min a day.
        assertEquals(600L, p[2].usedSeconds)
        assertEquals(600L, p[2].limitSeconds)

        val month = TargetsCalc.evaluate(targets, rows, Period.MONTH, today, categoryOf)
        val distracting = month.first { it.target.id == 4L }
        assertEquals(3600L, distracting.limitSeconds) // 31 h / 31 days
        assertEquals(0L, distracting.usedSeconds) // the YouTube use was in November

        val day = TargetsCalc.evaluate(targets, rows, Period.TODAY, today, categoryOf)
        assertEquals(listOf(3L), day.map { it.target.id })
        assertEquals(0L, day[0].usedSeconds)
    }

    @Test
    fun `past period is compared in full with the one before`() {
        val rows = listOf(
            row(LocalDate.of(2026, 10, 1), 10, 1000),
            row(LocalDate.of(2026, 10, 31), 23, 1000), // last hour of October counts
            row(LocalDate.of(2026, 9, 30), 23, 500),
            row(LocalDate.of(2026, 11, 1), 10, 9999), // after: not counted
        )
        val c = Comparisons.compare(rows, Period.MONTH, LocalDateTime.of(2026, 10, 31, 23, 59, 59), complete = true)
        assertEquals(2000L, c.current)
        assertEquals(500L, c.previous)
    }

    @Test
    fun `period navigation ranges`() {
        val today = LocalDate.of(2026, 12, 5) // Saturday
        assertEquals(LocalDate.of(2026, 12, 3) to LocalDate.of(2026, 12, 3), PeriodNav.range(Period.TODAY, today, -2))
        assertEquals(LocalDate.of(2026, 11, 23) to LocalDate.of(2026, 11, 29), PeriodNav.range(Period.WEEK, today, -1))
        assertEquals(LocalDate.of(2026, 2, 1) to LocalDate.of(2026, 2, 28), PeriodNav.range(Period.MONTH, today, -10))
        assertEquals(today, PeriodNav.anchor(Period.MONTH, today, 0))
        assertEquals(LocalDate.of(2026, 11, 30), PeriodNav.anchor(Period.MONTH, today, -1))
        assertEquals(30, Comparisons.elapsedDays(Period.MONTH, PeriodNav.anchor(Period.MONTH, today, -1)))
    }

    @Test
    fun `left arrow stops at the first day counted`() {
        val today = LocalDate.of(2026, 12, 5)
        val first = LocalDate.of(2026, 11, 30)
        assertEquals(true, PeriodNav.canGoBack(Period.TODAY, today, -4, first)) // Dec 1 -> Nov 30
        assertEquals(false, PeriodNav.canGoBack(Period.TODAY, today, -5, first)) // Nov 30 is the first
        assertEquals(true, PeriodNav.canGoBack(Period.MONTH, today, 0, first)) // November has data
        assertEquals(false, PeriodNav.canGoBack(Period.MONTH, today, -1, first))
        assertEquals(false, PeriodNav.canGoBack(Period.WEEK, today, 0, null))
    }
}
