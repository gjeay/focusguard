package app.focusguard.stats

import java.time.LocalDate
import kotlin.math.roundToInt

enum class TargetPeriod { DAY, WEEK, MONTH }

/** What a target counts: every app, distracting apps and websites only, or one app. */
enum class TargetScope { ALL, DISTRACTING, APP }

/** A screen-time target. It only tracks use: it never blocks anything (blocking is done by rules). */
data class ScreenTarget(
    val id: Long = 0,
    val period: TargetPeriod,
    val scope: TargetScope,
    /** Only for [TargetScope.APP]. */
    val packageName: String? = null,
    val minutes: Int,
) {
    val key: String? get() = packageName?.let { "app:$it" }
}

data class TargetProgress(
    val target: ScreenTarget,
    /** Today's use (Today view) or the daily average (week and month views). */
    val usedSeconds: Long,
    /** The target as a daily figure: weekly ÷ 7, monthly ÷ days in the month. */
    val limitSeconds: Long,
) {
    val diff: Long get() = usedSeconds - limitSeconds
    val percent: Int? get() = if (limitSeconds > 0) (diff * 100.0 / limitSeconds).roundToInt() else null
    val over: Boolean get() = usedSeconds > limitSeconds
    val ratio: Float get() = if (limitSeconds > 0) usedSeconds.toFloat() / limitSeconds else 0f
}

object TargetsCalc {

    /** Today view: daily targets. Week view: weekly and daily ones. Month view: monthly and daily ones. */
    fun appliesTo(target: ScreenTarget, view: Period): Boolean = when (view) {
        Period.TODAY -> target.period == TargetPeriod.DAY
        Period.WEEK -> target.period == TargetPeriod.DAY || target.period == TargetPeriod.WEEK
        Period.MONTH -> target.period == TargetPeriod.DAY || target.period == TargetPeriod.MONTH
    }

    fun dailyLimitSeconds(target: ScreenTarget, today: LocalDate): Long = when (target.period) {
        TargetPeriod.DAY -> target.minutes * 60L
        TargetPeriod.WEEK -> target.minutes * 60L / 7
        TargetPeriod.MONTH -> target.minutes * 60L / today.lengthOfMonth()
    }

    fun counts(target: ScreenTarget, key: String, categoryOf: (String) -> Category): Boolean = when (target.scope) {
        TargetScope.ALL -> true
        TargetScope.DISTRACTING -> categoryOf(key) == Category.DISTRACTING
        TargetScope.APP -> key == target.key
    }

    /**
     * [rows]: the use that counts (hidden items and, unless the setting says so, background use already
     * left out). All apps and distracting first, then the app targets from most over target to least.
     */
    fun evaluate(
        targets: List<ScreenTarget>,
        rows: List<UsageRow>,
        view: Period,
        today: LocalDate,
        categoryOf: (String) -> Category,
    ): List<TargetProgress> {
        val start = Comparisons.periodStart(view, today)
        val inPeriod = rows.filter { it.date in start..today }
        val days = Comparisons.elapsedDays(view, today).coerceAtLeast(1)
        val progress = targets.filter { appliesTo(it, view) }.map { t ->
            val total = inPeriod.filter { counts(t, it.key, categoryOf) }.sumOf { it.seconds }
            TargetProgress(t, usedSeconds = total / days, limitSeconds = dailyLimitSeconds(t, today))
        }
        val general = progress.filter { it.target.scope != TargetScope.APP }
            .sortedWith(compareBy({ it.target.scope.ordinal }, { it.target.period.ordinal }))
        val apps = progress.filter { it.target.scope == TargetScope.APP }
            .sortedWith(compareByDescending<TargetProgress> { it.ratio }.thenByDescending { it.diff })
        return general + apps
    }
}
