package app.focusguard.stats

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

enum class Period { TODAY, WEEK, MONTH }

/** This period so far against the same stretch of the previous one. Seconds. */
data class Change(val current: Long, val previous: Long) {
    val diff: Long get() = current - previous
    /** null when there is nothing to compare with (previous = 0). */
    val percent: Int? get() = if (previous > 0) (diff * 100.0 / previous).roundToInt() else null
}

/**
 * Like-for-like comparisons: a period that is only partly over is never compared with a full one.
 * - Today until now against yesterday until the same time.
 * - This week so far against the same days last week (the last of them cut at the same time).
 * - This month so far against the same number of days last month (same cut). If last month is
 *   shorter (e.g. the 31st against February), all of last month is used.
 * Usage is saved per hour, so the hour in progress is counted pro rata on the previous day
 * (e.g. at 14:15, a quarter of yesterday's 14:00–15:00 use).
 */
object Comparisons {

    fun periodStart(period: Period, today: LocalDate): LocalDate = when (period) {
        Period.TODAY -> today
        Period.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        Period.MONTH -> today.withDayOfMonth(1)
    }

    /** Days of the period so far, today included (1 for Today). */
    fun elapsedDays(period: Period, today: LocalDate): Int =
        (ChronoUnit.DAYS.between(periodStart(period, today), today) + 1).toInt()

    /**
     * [complete]: a past period (browsed with the arrows) is over, so it is compared in full with
     * the whole period before it. [now] is then any time on its last day.
     */
    fun compare(rows: List<UsageRow>, period: Period, now: LocalDateTime, complete: Boolean = false): Change {
        val today = now.toLocalDate()
        val start = periodStart(period, today)
        val current = rows.filter { it.date in start..today }.sumOf { it.seconds }

        val previousStart = when (period) {
            Period.TODAY -> today.minusDays(1)
            Period.WEEK -> start.minusWeeks(1)
            Period.MONTH -> start.minusMonths(1)
        }
        if (complete) return Change(current, rows.filter { it.date >= previousStart && it.date < start }.sumOf { it.seconds })
        // The day of the previous period that matches today, cut at the current time.
        val cutDay = when (period) {
            Period.TODAY -> previousStart
            Period.WEEK -> today.minusWeeks(1)
            Period.MONTH -> {
                val length = previousStart.lengthOfMonth()
                if (today.dayOfMonth > length) null else previousStart.withDayOfMonth(today.dayOfMonth)
            }
        }
        val previous = if (cutDay == null) {
            rows.filter { it.date >= previousStart && it.date < start }.sumOf { it.seconds }
        } else {
            rows.filter { it.date >= previousStart && it.date < cutDay }.sumOf { it.seconds } +
                secondsUntil(rows.filter { it.date == cutDay }, now)
        }
        return Change(current, previous)
    }

    /** Use of one day up to the time of day of [now]: full hours before it, the current hour pro rata. */
    fun secondsUntil(dayRows: List<UsageRow>, now: LocalDateTime): Long {
        val fraction = (now.minute * 60 + now.second) / 3600.0
        return dayRows.sumOf { row ->
            when {
                row.hour < now.hour -> row.seconds.toDouble()
                row.hour == now.hour -> row.seconds * fraction
                else -> 0.0
            }
        }.roundToInt().toLong()
    }

    /** Average screen time per day of the period so far. */
    fun dailyAverage(totalSeconds: Long, period: Period, today: LocalDate): Long =
        totalSeconds / elapsedDays(period, today).coerceAtLeast(1)
}

/** The arrows above the chart: which day, week or month is shown. */
object PeriodNav {

    /**
     * First and last day of the period [offset] steps away from the one that holds [today]
     * (0 = current, -1 = the one before, ...). Weeks run Monday to Sunday.
     */
    fun range(period: Period, today: LocalDate, offset: Int): Pair<LocalDate, LocalDate> = when (period) {
        Period.TODAY -> today.plusDays(offset.toLong()).let { it to it }
        Period.WEEK -> Comparisons.periodStart(Period.WEEK, today).plusWeeks(offset.toLong()).let { it to it.plusDays(6) }
        Period.MONTH -> today.withDayOfMonth(1).plusMonths(offset.toLong()).let { it to it.plusMonths(1).minusDays(1) }
    }

    /**
     * The day the figures are counted "up to": today for the current period, the last day for a
     * past one (so averages, targets and comparisons use the whole period).
     */
    fun anchor(period: Period, today: LocalDate, offset: Int): LocalDate =
        if (offset >= 0) today else range(period, today, offset).second

    /** Going further back is useful only while that period ends on or after the first day counted. */
    fun canGoBack(period: Period, today: LocalDate, offset: Int, firstDay: LocalDate?): Boolean =
        firstDay != null && range(period, today, offset - 1).second >= firstDay
}
