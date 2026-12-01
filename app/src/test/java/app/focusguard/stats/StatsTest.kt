package app.focusguard.stats

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsTest {

    private val monday = LocalDate.of(2026, 11, 30)

    @Test
    fun `defaults, subdomains and user choice`() {
        assertEquals(Category.DISTRACTING, Categories.of("app:com.instagram.android", emptyMap()))
        assertEquals(Category.PRODUCTIVE, Categories.of("app:com.google.android.gm", emptyMap()))
        assertEquals(Category.NEUTRAL, Categories.of("app:com.unknown.app", emptyMap()))
        assertEquals(Category.DISTRACTING, Categories.of("web:m.youtube.com", emptyMap()))
        val mine = mapOf("app:com.google.android.youtube" to Category.PRODUCTIVE, "web:youtube.com" to Category.NEUTRAL)
        assertEquals(Category.PRODUCTIVE, Categories.of("app:com.google.android.youtube", mine))
        assertEquals(Category.NEUTRAL, Categories.of("web:m.youtube.com", mine))
    }

    @Test
    fun `background use is kept apart from screen time`() {
        val rows = listOf(
            UsageRow("app:yt", monday, 9, 600, 2),
            UsageRow("app:yt", monday, 9, 1200, 0, background = true),
            UsageRow("app:spotify", monday, 22, 2000, 0, background = true),
        )
        val s = StatsCalculator.compute(rows, monday, monday, { Category.DISTRACTING })
        assertEquals(600L, s.totalSeconds)
        assertEquals(3200L, s.totalBackgroundSeconds)
        // Ranked by screen time: background is extra time unless the setting adds it.
        assertEquals(listOf("app:yt", "app:spotify"), s.items.map { it.key })
        val yt = s.items.first { it.key == "app:yt" }
        assertEquals(600L, yt.seconds)
        assertEquals(1200L, yt.backgroundSeconds)
        assertEquals(2, yt.opens)
        assertEquals(600L, s.byHourCategory[9][Category.DISTRACTING])
        assertEquals(1200L, s.byHourBackground[9][Category.DISTRACTING])
        assertEquals(600L, s.byDay[0].second)
    }

    @Test
    fun `background in totals when the setting is on`() {
        val rows = listOf(
            UsageRow("app:yt", monday, 9, 600, 2),
            UsageRow("app:yt", monday, 9, 1200, 0, background = true),
            UsageRow("app:spotify", monday, 22, 2000, 0, background = true),
        )
        val s = StatsCalculator.compute(rows, monday, monday, { Category.DISTRACTING }, backgroundInTotals = true)
        assertEquals(3800L, s.totalSeconds)
        assertEquals(3200L, s.totalBackgroundSeconds)
        assertEquals(listOf("app:spotify", "app:yt"), s.items.map { it.key }) // 2000 vs 600 + 1200
        assertEquals(3800L, s.byCategory[Category.DISTRACTING])
        assertEquals(1800L, s.byHour[9])
    }

    @Test
    fun `category source`() {
        val mine = mapOf("app:com.unknown.app" to Category.PRODUCTIVE)
        assertEquals(CategorySource.MANUAL, Categories.sourceOf("app:com.unknown.app", mine))
        assertEquals(CategorySource.AUTO, Categories.sourceOf("app:com.instagram.android", mine))
        assertEquals(CategorySource.DEFAULT, Categories.sourceOf("app:com.other.app", mine))
        assertEquals(CategorySource.AUTO, Categories.sourceOf("web:m.youtube.com", mine))
        assertEquals(Category.DISTRACTING, Categories.automatic("app:com.instagram.android"))
    }

    @Test
    fun `trend of one app`() {
        val today = LocalDate.of(2026, 12, 3) // Thursday
        val rows = listOf(
            UsageRow("app:insta", LocalDate.of(2026, 11, 20), 9, 1400, 2), // last month, in the 4-week window
            UsageRow("app:insta", LocalDate.of(2026, 12, 1), 9, 600, 1), // this week, this month
            UsageRow("app:insta", LocalDate.of(2026, 12, 3), 9, 800, 1),
        )
        val t = Trends.of(rows, today, countingSince = LocalDate.of(2026, 11, 20))
        assertEquals(1400L, t.thisWeekSeconds)
        assertEquals(1400L, t.thisMonthSeconds)
        assertEquals(1400L, t.lastMonthSeconds)
        assertEquals(14, t.basedOnDays) // 20 Nov → 3 Dec
        assertEquals(200L, t.avgPerDaySeconds) // 2800 / 14
        assertEquals(1400L, t.avgPerWeekSeconds)
    }

    @Test
    fun `trend with one day of data averages over that day`() {
        val today = LocalDate.of(2026, 11, 30)
        val t = Trends.of(listOf(UsageRow("app:insta", today, 9, 600, 1)), today, countingSince = today)
        assertEquals(1, t.basedOnDays)
        assertEquals(4200L, t.avgPerWeekSeconds)
    }

    @Test
    fun `totals, ranking, split, days and hours`() {
        val rows = listOf(
            UsageRow("app:insta", monday, 9, 600, 3),
            UsageRow("app:insta", monday.plusDays(1), 22, 300, 1),
            UsageRow("app:mail", monday, 9, 120, 2),
            UsageRow("web:news.example", monday, 10, 60, 1),
            UsageRow("app:launcher", monday, 9, 999, 9),
            UsageRow("app:old", monday.minusDays(1), 9, 500, 1),
        )
        val categories = mapOf("app:insta" to Category.DISTRACTING, "app:mail" to Category.PRODUCTIVE)
        val s = StatsCalculator.compute(
            rows,
            from = monday,
            to = monday.plusDays(6),
            categoryOf = { categories[it] ?: Category.NEUTRAL },
            exclude = setOf("app:launcher"),
        )
        assertEquals(1080L, s.totalSeconds)
        assertEquals(7, s.totalOpens)
        assertEquals(listOf("app:insta", "app:mail", "web:news.example"), s.items.map { it.key })
        assertEquals(900L, s.byCategory[Category.DISTRACTING])
        assertEquals(120L, s.byCategory[Category.PRODUCTIVE])
        assertEquals(60L, s.byCategory[Category.NEUTRAL])
        assertEquals(7, s.byDay.size)
        assertEquals(780L, s.byDay[0].second)
        assertEquals(300L, s.byDay[1].second)
        assertEquals(720L, s.byHour[9])
        assertEquals(300L, s.byHour[22])
        // Stacked columns: Monday = 600 distracting + 120 productive + 60 neutral.
        assertEquals(600L, s.byDayCategory[0][Category.DISTRACTING])
        assertEquals(120L, s.byDayCategory[0][Category.PRODUCTIVE])
        assertEquals(60L, s.byDayCategory[0][Category.NEUTRAL])
        assertEquals(600L, s.byHourCategory[9][Category.DISTRACTING])
        assertEquals(120L, s.byHourCategory[9][Category.PRODUCTIVE])
    }
}
