package app.focusguard.stats

import java.time.LocalDate

/**
 * One saved hour of usage. [key] is "app:<package>" or "web:<domain>".
 * [background]: audio or mini player while the app was not on screen (never counted twice:
 * the service does not record background time for the app that is on screen).
 */
data class UsageRow(
    val key: String,
    val date: LocalDate,
    val hour: Int,
    val seconds: Long,
    val opens: Int,
    val background: Boolean = false,
)

data class ItemStat(
    val key: String,
    /** On screen. */
    val seconds: Long,
    val opens: Int,
    val category: Category,
    val backgroundSeconds: Long = 0,
) {
    val totalSeconds: Long get() = seconds + backgroundSeconds
}

data class StatsSummary(
    /** Screen time only. */
    val totalSeconds: Long,
    val totalOpens: Int,
    /** Screen time per category. */
    val byCategory: Map<Category, Long>,
    /** Most used first (screen + background). */
    val items: List<ItemStat>,
    /** Every day from the start to the end of the period, in order (screen time). */
    val byDay: List<Pair<LocalDate, Long>>,
    /** 24 values, screen seconds per hour of the day (summed over the period). */
    val byHour: List<Long>,
    /** Same days as [byDay], screen time split by category (for stacked columns). */
    val byDayCategory: List<Map<Category, Long>> = emptyList(),
    /** Same 24 hours as [byHour], screen time split by category. */
    val byHourCategory: List<Map<Category, Long>> = emptyList(),
    /** Background use (audio, mini player). */
    val totalBackgroundSeconds: Long = 0,
    val byDayBackground: List<Map<Category, Long>> = emptyList(),
    val byHourBackground: List<Map<Category, Long>> = emptyList(),
)

/** Pure: turns the saved usage rows into what the dashboard shows. */
object StatsCalculator {

    fun compute(
        rows: List<UsageRow>,
        from: LocalDate,
        to: LocalDate,
        categoryOf: (String) -> Category,
        exclude: Set<String> = emptySet(),
    ): StatsSummary {
        val kept = rows.filter { it.key !in exclude && it.date >= from && it.date <= to }
        val screen = kept.filter { !it.background }
        val background = kept.filter { it.background }

        val items = kept.groupBy { it.key }
            .map { (key, list) ->
                ItemStat(
                    key = key,
                    seconds = list.filter { !it.background }.sumOf { it.seconds },
                    opens = list.filter { !it.background }.sumOf { it.opens },
                    category = categoryOf(key),
                    backgroundSeconds = list.filter { it.background }.sumOf { it.seconds },
                )
            }
            .filter { it.totalSeconds > 0 || it.opens > 0 }
            .sortedByDescending { it.totalSeconds }

        val byCategory = Category.values().associateWith { c -> items.filter { it.category == c }.sumOf { it.seconds } }

        val perDay = screen.groupBy { it.date }.mapValues { (_, list) -> list.sumOf { it.seconds } }
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }
            .map { it to (perDay[it] ?: 0L) }.toList()

        val perHour = LongArray(24)
        screen.forEach { if (it.hour in 0..23) perHour[it.hour] += it.seconds }

        val categoryByKey = items.associate { it.key to it.category }
        fun split(list: List<UsageRow>): Map<Category, Long> =
            Category.values().associateWith { c -> list.filter { categoryByKey[it.key] == c }.sumOf { it.seconds } }
        val screenByDay = screen.groupBy { it.date }
        val screenByHour = screen.groupBy { it.hour }
        val backgroundByDay = background.groupBy { it.date }
        val backgroundByHour = background.groupBy { it.hour }

        return StatsSummary(
            totalSeconds = items.sumOf { it.seconds },
            totalOpens = items.sumOf { it.opens },
            byCategory = byCategory,
            items = items,
            byDay = days,
            byHour = perHour.toList(),
            byDayCategory = days.map { (day, _) -> split(screenByDay[day].orEmpty()) },
            byHourCategory = (0..23).map { split(screenByHour[it].orEmpty()) },
            totalBackgroundSeconds = items.sumOf { it.backgroundSeconds },
            byDayBackground = days.map { (day, _) -> split(backgroundByDay[day].orEmpty()) },
            byHourBackground = (0..23).map { split(backgroundByHour[it].orEmpty()) },
        )
    }
}
