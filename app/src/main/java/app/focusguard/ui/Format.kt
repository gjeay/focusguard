package app.focusguard.ui

import android.content.Context
import app.focusguard.R
import app.focusguard.rules.Condition
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

// The UI is in English, whatever the phone language.
private val HOURS = DateTimeFormatter.ofPattern("HH:mm")
private val WEEKDAYS = DayOfWeek.values().toSet() - DayOfWeek.SATURDAY - DayOfWeek.SUNDAY
private val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

fun formatTime(time: LocalTime): String = time.format(HOURS)

/** "45 s", "3 min 20 s", "12 min". */
fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val min = s / 60
    val sec = s % 60
    return when {
        min == 0L -> "$sec s"
        sec == 0L || min >= 10 -> "$min min"
        else -> "$min min $sec s"
    }
}

/** "2 h 15 min", "45 min", "30 s". Negative values get a minus sign. */
fun formatHours(seconds: Long): String {
    if (seconds < 0) return "-" + formatHours(-seconds)
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return when {
        h > 0 -> "$h h $m min"
        m > 0 -> "$m min"
        else -> "$seconds s"
    }
}

/** "+25 min (+12%)", "-1 h 5 min (-30%)", "+25 min" when there is no percentage. */
fun formatChange(diffSeconds: Long, percent: Int?): String {
    val sign = if (diffSeconds > 0) "+" else ""
    val pct = percent?.let { " (${if (it > 0) "+" else ""}$it%)" }.orEmpty()
    return sign + formatHours(diffSeconds) + pct
}

/** Short text for a rule card: "Mon–Fri 22:00–07:00", "5 min a day", "3 opens a day"… */
fun describeCondition(context: Context, condition: Condition): String = when (condition) {
    Condition.Always -> context.getString(R.string.always_blocked)
    is Condition.Schedule ->
        "${describeDays(context, condition.days)} ${formatTime(condition.start)}–${formatTime(condition.end)}"
    is Condition.DailyBudget -> context.getString(R.string.cond_budget, condition.minutes)
    is Condition.OpenLimit -> context.getString(R.string.cond_opens, condition.maxOpens)
    is Condition.SessionLimit -> context.getString(R.string.cond_session, condition.maxMinutes, condition.cooldownMinutes)
}

/** Why the block screen is shown, or null when "Always blocked" already says it. */
fun describeReason(context: Context, condition: Condition): String? = when (condition) {
    Condition.Always -> null
    is Condition.Schedule -> context.getString(R.string.reason_schedule, describeCondition(context, condition))
    is Condition.DailyBudget -> context.getString(R.string.reason_budget, condition.minutes)
    is Condition.OpenLimit -> context.getString(R.string.reason_opens, condition.maxOpens)
    is Condition.SessionLimit -> context.getString(R.string.reason_session, condition.maxMinutes)
}

fun describeDays(context: Context, days: Set<DayOfWeek>): String = when {
    days.size == 7 -> context.getString(R.string.days_every_day)
    days == WEEKDAYS -> context.getString(R.string.days_weekdays)
    days == WEEKEND -> context.getString(R.string.days_weekend)
    else -> DayOfWeek.values().filter { it in days }
        .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }
}

/** "Unlocks at 07:00", "Unlocks tomorrow at 07:00", or "Always blocked". */
fun describeUntil(context: Context, until: LocalDateTime, now: LocalDateTime): String {
    if (until == LocalDateTime.MAX) return context.getString(R.string.always_blocked)
    val time = formatTime(until.toLocalTime())
    return when (ChronoUnit.DAYS.between(now.toLocalDate(), until.toLocalDate())) {
        0L -> context.getString(R.string.until_today, time)
        1L -> context.getString(R.string.until_tomorrow, time)
        else -> context.getString(
            R.string.until_day,
            until.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
            time,
        )
    }
}
