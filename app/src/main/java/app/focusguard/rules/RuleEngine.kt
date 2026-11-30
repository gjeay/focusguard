package app.focusguard.rules

import java.time.LocalDateTime

/** Pure logic: decides whether an app is blocked right now. No Android code here. */
object RuleEngine {

    /** The strongest active block for [packageName], or null if it may be used. */
    fun blockFor(packageName: String, now: LocalDateTime, rules: List<Rule>): Block? =
        rules
            .filter { it.enabled && packageName in it.group.packages }
            .mapNotNull { rule -> activeUntil(rule, now)?.let { Block(rule, it) } }
            .maxByOrNull { it.until }

    /** When the rule stops blocking, or null if it is not blocking at [now]. Conditions combine with OR. */
    fun activeUntil(rule: Rule, now: LocalDateTime): LocalDateTime? =
        if (!rule.enabled) null else rule.conditions.mapNotNull { activeUntil(it, now) }.maxOrNull()

    fun activeUntil(condition: Condition, now: LocalDateTime): LocalDateTime? = when (condition) {
        Condition.Always -> LocalDateTime.MAX
        is Condition.Schedule -> scheduleUntil(condition, now)
    }

    private fun scheduleUntil(s: Condition.Schedule, now: LocalDateTime): LocalDateTime? {
        val time = now.toLocalTime()
        val today = now.toLocalDate()
        val todayOn = now.dayOfWeek in s.days
        return when {
            s.start == s.end ->
                if (todayOn) today.plusDays(1).atStartOfDay() else null
            s.start < s.end ->
                if (todayOn && time >= s.start && time < s.end) today.atTime(s.end) else null
            // Crosses midnight: either the window started today, or it started yesterday and is still running.
            todayOn && time >= s.start -> today.plusDays(1).atTime(s.end)
            now.dayOfWeek.minus(1) in s.days && time < s.end -> today.atTime(s.end)
            else -> null
        }
    }
}
