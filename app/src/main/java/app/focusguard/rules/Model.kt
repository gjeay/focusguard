package app.focusguard.rules

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/** A named set of apps (and, from M3, websites) that share one rule. */
data class TargetGroup(
    val name: String,
    val packages: Set<String>,
    val domains: Set<String> = emptySet(),
)

sealed interface Condition {
    /** Always blocked (e.g. adult content). */
    data object Always : Condition

    /**
     * Blocked from [start] to [end] on [days].
     * If [end] is before [start] the window crosses midnight, and [days] are the days it starts
     * (Fri 22:00–07:00 blocks Friday night until Saturday 07:00). [start] == [end] means the whole day.
     */
    data class Schedule(
        val days: Set<DayOfWeek>,
        val start: LocalTime,
        val end: LocalTime,
    ) : Condition
}

data class Rule(
    val id: Long,
    val group: TargetGroup,
    val conditions: List<Condition>,
    val enabled: Boolean = true,
) {
    val name: String get() = group.name
}

/**
 * [until] is [LocalDateTime.MAX] when the block never ends on its own.
 * [website] is the blocked host when the block comes from a website (not from the app itself).
 */
data class Block(val rule: Rule, val until: LocalDateTime, val website: String? = null) {
    val forever: Boolean get() = until == LocalDateTime.MAX
}
