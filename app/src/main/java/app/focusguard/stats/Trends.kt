package app.focusguard.stats

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** One app or website over time. Averages use the last 4 weeks, or fewer days if counting started later. */
data class ItemTrend(
    val thisWeekSeconds: Long,
    val avgPerWeekSeconds: Long,
    val avgPerDaySeconds: Long,
    /** Days the averages are based on (1 to 28). */
    val basedOnDays: Int,
    val thisMonthSeconds: Long,
    val lastMonthSeconds: Long,
    val lastMonth: YearMonth,
)

object Trends {
    private const val WINDOW_DAYS = 28L

    /**
     * [rows]: usage of this item. [countingSince]: first day FocusGuard counted anything
     * (so an app used for the first time yesterday is not averaged over one day only).
     */
    fun of(rows: List<UsageRow>, today: LocalDate, countingSince: LocalDate?): ItemTrend {
        val perDay = rows.groupBy { it.date }.mapValues { (_, list) -> list.sumOf { it.seconds } }
        fun sum(from: LocalDate, to: LocalDate) = perDay.filterKeys { it >= from && it <= to }.values.sum()

        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val windowStart = maxOf(today.minusDays(WINDOW_DAYS - 1), countingSince ?: today)
        val days = (ChronoUnit.DAYS.between(windowStart, today) + 1).toInt().coerceIn(1, WINDOW_DAYS.toInt())
        val perDayAvg = sum(windowStart, today) / days

        val monthStart = today.withDayOfMonth(1)
        val lastMonthStart = monthStart.minusMonths(1)
        return ItemTrend(
            thisWeekSeconds = sum(weekStart, today),
            avgPerWeekSeconds = perDayAvg * 7,
            avgPerDaySeconds = perDayAvg,
            basedOnDays = days,
            thisMonthSeconds = sum(monthStart, today),
            lastMonthSeconds = sum(lastMonthStart, monthStart.minusDays(1)),
            lastMonth = YearMonth.from(lastMonthStart),
        )
    }
}
