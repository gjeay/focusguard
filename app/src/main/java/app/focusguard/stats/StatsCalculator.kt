package app.focusguard.stats

import java.time.LocalDate

/** One saved hour of usage. [key] is "app:<package>" or "web:<domain>". */
data class UsageRow(val key: String, val date: LocalDate, val hour: Int, val seconds: Long, val opens: Int)

data class ItemStat(val key: String, val seconds: Long, val opens: Int, val category: Category)

data class StatsSummary(
    val totalSeconds: Long,
    val totalOpens: Int,
    val byCategory: Map<Category, Long>,
    /** Most used first. */
    val items: List<ItemStat>,
    /** Every day from the start to the end of the period, in order. */
    val byDay: List<Pair<LocalDate, Long>>,
    /** 24 values, seconds per hour of the day (summed over the period). */
    val byHour: List<Long>,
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

        val items = kept.groupBy { it.key }
            .map { (key, list) -> ItemStat(key, list.sumOf { it.seconds }, list.sumOf { it.opens }, categoryOf(key)) }
            .filter { it.seconds > 0 || it.opens > 0 }
            .sortedByDescending { it.seconds }

        val byCategory = Category.values().associateWith { c -> items.filter { it.category == c }.sumOf { it.seconds } }

        val perDay = kept.groupBy { it.date }.mapValues { (_, list) -> list.sumOf { it.seconds } }
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }
            .map { it to (perDay[it] ?: 0L) }.toList()

        val perHour = LongArray(24)
        kept.forEach { if (it.hour in 0..23) perHour[it.hour] += it.seconds }

        return StatsSummary(
            totalSeconds = items.sumOf { it.seconds },
            totalOpens = items.sumOf { it.opens },
            byCategory = byCategory,
            items = items,
            byDay = days,
            byHour = perHour.toList(),
        )
    }
}
