package app.focusguard.data

import app.focusguard.rules.Condition
import app.focusguard.rules.Rule
import app.focusguard.rules.TargetGroup
import java.time.DayOfWeek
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
}

private const val KIND_ALWAYS = "ALWAYS"
private const val KIND_SCHEDULE = "SCHEDULE"

internal fun RuleEntity.toRule(): Rule {
    val condition = if (kind == KIND_SCHEDULE) {
        Condition.Schedule(daysFromMask(days), minuteToTime(startMinute), minuteToTime(endMinute))
    } else {
        Condition.Always
    }
    return Rule(id, TargetGroup(name, splitList(packages), splitList(domains)), listOf(condition), enabled)
}

private fun splitList(value: String): Set<String> =
    value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

internal fun Rule.toEntity(): RuleEntity {
    val schedule = conditions.filterIsInstance<Condition.Schedule>().firstOrNull()
    return RuleEntity(
        id = id,
        name = name,
        packages = group.packages.sorted().joinToString(","),
        domains = group.domains.sorted().joinToString(","),
        kind = if (schedule != null) KIND_SCHEDULE else KIND_ALWAYS,
        days = schedule?.let { maskFromDays(it.days) } ?: 0,
        startMinute = schedule?.start?.let { it.hour * 60 + it.minute } ?: 0,
        endMinute = schedule?.end?.let { it.hour * 60 + it.minute } ?: 0,
        enabled = enabled,
    )
}

private fun daysFromMask(mask: Int): Set<DayOfWeek> =
    DayOfWeek.values().filter { mask and (1 shl (it.value - 1)) != 0 }.toSet()

private fun maskFromDays(days: Set<DayOfWeek>): Int =
    days.fold(0) { acc, day -> acc or (1 shl (day.value - 1)) }

private fun minuteToTime(minute: Int): LocalTime = LocalTime.of(minute / 60 % 24, minute % 60)
