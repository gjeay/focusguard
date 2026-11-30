package app.focusguard.rules

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * A named set of apps and websites that share one rule (and one budget).
 * [adultList]: also every site of the downloaded adult-content blocklist.
 * [keywords]: also anything whose package name, website or address contains one of them (see [Keywords]).
 */
data class TargetGroup(
    val name: String,
    val packages: Set<String>,
    val domains: Set<String> = emptySet(),
    val adultList: Boolean = false,
    val keywords: Set<String> = emptySet(),
)

/** Conditions of a rule combine with OR: the group is blocked as soon as one of them applies. */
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

    /** Blocked once the group was used [minutes] in total today. Resets at local midnight. */
    data class DailyBudget(val minutes: Int) : Condition

    /** At most [maxOpens] opens per day; the next open is blocked. Resets at local midnight. */
    data class OpenLimit(val maxOpens: Int) : Condition

    /** A session may last [maxMinutes]; then the group is blocked for [cooldownMinutes]. */
    data class SessionLimit(val maxMinutes: Int, val cooldownMinutes: Int) : Condition
}

data class Rule(
    val id: Long,
    val group: TargetGroup,
    val conditions: List<Condition>,
    val enabled: Boolean = true,
    /** Paused by the user: no blocking until then (time is still counted). */
    val pausedUntil: LocalDateTime? = null,
) {
    val name: String get() = group.name
    fun isPaused(now: LocalDateTime): Boolean = pausedUntil?.isAfter(now) == true
    val hasTimeLimits: Boolean
        get() = conditions.any { it is Condition.DailyBudget || it is Condition.OpenLimit || it is Condition.SessionLimit }
}

/** How a rule's group was used so far (app and websites together). */
data class RuleUsage(
    val secondsToday: Long = 0,
    val opensToday: Int = 0,
    /** Length of the current session (0 when none). */
    val sessionSeconds: Long = 0,
    /** The group is in front right now. */
    val inSession: Boolean = false,
    /** Set after a session limit was reached: blocked until then. */
    val cooldownUntil: LocalDateTime? = null,
)

/**
 * [until] is [LocalDateTime.MAX] when the block never ends on its own.
 * [reason] is the condition that blocks the longest.
 * [website] is the blocked host when the block comes from a website (not from the app itself).
 */
data class Block(
    val rule: Rule,
    val until: LocalDateTime,
    val reason: Condition = Condition.Always,
    val website: String? = null,
) {
    val forever: Boolean get() = until == LocalDateTime.MAX
}
