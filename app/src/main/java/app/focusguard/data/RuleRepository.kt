package app.focusguard.data

import app.focusguard.rules.Condition
import app.focusguard.rules.Rule
import app.focusguard.rules.TargetGroup
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class RuleRepository @Inject constructor(private val dao: RuleDao) {

    fun observeRules(): Flow<List<Rule>> = dao.observeAll().map { list -> list.map { it.toRule() } }

    suspend fun get(id: Long): Rule? = dao.get(id)?.toRule()

    suspend fun save(rule: Rule): Long = dao.save(rule.toEntity())

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)

    /** null = resume now. */
    suspend fun setPausedUntil(id: Long, until: LocalDateTime?) = dao.setPausedUntil(id, until?.toString().orEmpty())
}

private const val KIND_ALWAYS = "ALWAYS"
private const val KIND_LIMITS = "LIMITS"

internal fun RuleEntity.toRule(): Rule {
    val conditions: List<Condition> = if (kind == KIND_ALWAYS) {
        listOf(Condition.Always)
    } else {
        buildList {
            if (scheduleOn) add(Condition.Schedule(daysFromMask(days), minuteToTime(startMinute), minuteToTime(endMinute)))
            if (budgetMinutes > 0) add(Condition.DailyBudget(budgetMinutes))
            if (openLimit > 0) add(Condition.OpenLimit(openLimit))
            if (sessionMinutes > 0) add(Condition.SessionLimit(sessionMinutes, cooldownMinutes))
        }
    }
    val group = TargetGroup(name, splitList(packages), splitList(domains), adultList, splitList(keywords))
    val paused = pausedUntil.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
    return Rule(id, group, conditions, enabled, paused)
}

private fun splitList(value: String): Set<String> =
    value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

internal fun Rule.toEntity(): RuleEntity {
    val schedule = conditions.filterIsInstance<Condition.Schedule>().firstOrNull()
    val budget = conditions.filterIsInstance<Condition.DailyBudget>().firstOrNull()
    val opens = conditions.filterIsInstance<Condition.OpenLimit>().firstOrNull()
    val session = conditions.filterIsInstance<Condition.SessionLimit>().firstOrNull()
    return RuleEntity(
        id = id,
        name = name,
        packages = group.packages.sorted().joinToString(","),
        domains = group.domains.sorted().joinToString(","),
        adultList = group.adultList,
        kind = if (conditions.any { it is Condition.Always }) KIND_ALWAYS else KIND_LIMITS,
        scheduleOn = schedule != null,
        days = schedule?.let { maskFromDays(it.days) } ?: 0,
        startMinute = schedule?.start?.let { it.hour * 60 + it.minute } ?: 0,
        endMinute = schedule?.end?.let { it.hour * 60 + it.minute } ?: 0,
        budgetMinutes = budget?.minutes ?: 0,
        openLimit = opens?.maxOpens ?: 0,
        sessionMinutes = session?.maxMinutes ?: 0,
        cooldownMinutes = session?.cooldownMinutes ?: 0,
        enabled = enabled,
        keywords = group.keywords.sorted().joinToString(","),
        pausedUntil = pausedUntil?.toString().orEmpty(),
    )
}

private fun daysFromMask(mask: Int): Set<DayOfWeek> =
    DayOfWeek.values().filter { mask and (1 shl (it.value - 1)) != 0 }.toSet()

private fun maskFromDays(days: Set<DayOfWeek>): Int =
    days.fold(0) { acc, day -> acc or (1 shl (day.value - 1)) }

private fun minuteToTime(minute: Int): LocalTime = LocalTime.of(minute / 60 % 24, minute % 60)
