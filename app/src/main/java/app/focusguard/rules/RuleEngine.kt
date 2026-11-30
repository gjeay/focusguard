package app.focusguard.rules

import app.focusguard.web.Domains
import java.time.LocalDateTime

/** Pure logic: decides whether an app or website is blocked right now. No Android code here. */
object RuleEngine {

    /** The strongest active block for [packageName], or null if it may be used. */
    fun blockFor(packageName: String, now: LocalDateTime, rules: List<Rule>): Block? =
        blockFor(packageName, null, now, rules)

    /**
     * Same, when [host] is the website open in a browser (null outside browsers).
     * [inAdultList]: [host] is in the adult-content blocklist. [usage]: today's usage of each rule's group.
     * A rule matches the app itself or any of its websites: both share the same rule and budget.
     */
    fun blockFor(
        packageName: String,
        host: String?,
        now: LocalDateTime,
        rules: List<Rule>,
        inAdultList: Boolean = false,
        usage: (Rule) -> RuleUsage = { RuleUsage() },
    ): Block? =
        rules
            .filter { it.enabled }
            .mapNotNull { rule ->
                val byApp = packageName in rule.group.packages
                if (!byApp && !matchesWebsite(rule, host, inAdultList)) return@mapNotNull null
                activeBlock(rule, now, usage(rule))?.let { (until, reason) ->
                    Block(rule, until, reason, website = if (byApp) null else host)
                }
            }
            .maxByOrNull { it.until }

    /** The rule's group is what is in front (app or one of its websites). */
    fun matches(rule: Rule, packageName: String, host: String?, inAdultList: Boolean = false): Boolean =
        packageName in rule.group.packages || matchesWebsite(rule, host, inAdultList)

    private fun matchesWebsite(rule: Rule, host: String?, inAdultList: Boolean): Boolean =
        host != null && (rule.group.domains.any { Domains.matches(host, it) } || (rule.group.adultList && inAdultList))

    /** When the rule stops blocking, or null if it is not blocking at [now]. */
    fun activeUntil(rule: Rule, now: LocalDateTime, usage: RuleUsage = RuleUsage()): LocalDateTime? =
        activeBlock(rule, now, usage)?.first

    /** Until when, and because of which condition (the one that blocks the longest). */
    fun activeBlock(rule: Rule, now: LocalDateTime, usage: RuleUsage): Pair<LocalDateTime, Condition>? =
        if (!rule.enabled) {
            null
        } else {
            rule.conditions
                .mapNotNull { c -> activeUntil(c, now, usage)?.let { it to c } }
                .maxByOrNull { it.first }
        }

    fun activeUntil(condition: Condition, now: LocalDateTime, usage: RuleUsage = RuleUsage()): LocalDateTime? =
        when (condition) {
            Condition.Always -> LocalDateTime.MAX
            is Condition.Schedule -> scheduleUntil(condition, now)
            is Condition.DailyBudget ->
                if (usage.secondsToday >= condition.minutes * 60L) nextMidnight(now) else null
            // The open being attempted is already counted: 3 allowed opens means the 4th is blocked.
            is Condition.OpenLimit ->
                if (usage.opensToday > condition.maxOpens) nextMidnight(now) else null
            is Condition.SessionLimit -> {
                val cooldown = usage.cooldownUntil?.takeIf { it > now }
                cooldown ?: if (usage.inSession && usage.sessionSeconds >= condition.maxMinutes * 60L) {
                    now.plusMinutes(condition.cooldownMinutes.toLong())
                } else {
                    null
                }
            }
        }

    /** Seconds left before a time limit blocks the group (for the 1-minute warning), or null. */
    fun secondsLeft(rule: Rule, usage: RuleUsage): Long? =
        rule.conditions.mapNotNull { c ->
            when (c) {
                is Condition.DailyBudget -> c.minutes * 60L - usage.secondsToday
                is Condition.SessionLimit -> if (usage.inSession) c.maxMinutes * 60L - usage.sessionSeconds else null
                else -> null
            }
        }.minOrNull()

    private fun nextMidnight(now: LocalDateTime): LocalDateTime = now.toLocalDate().plusDays(1).atStartOfDay()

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
