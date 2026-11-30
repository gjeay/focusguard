package app.focusguard.rules

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

data class Slot<K>(val key: K, val date: LocalDate, val hour: Int)

/** Time is kept in milliseconds so frequent updates never lose the fractions of a second. */
data class Totals(val millis: Long = 0, val opens: Int = 0) {
    val seconds: Long get() = millis / 1000
    operator fun plus(other: Totals) = Totals(millis + other.millis, opens + other.opens)
}

/**
 * Counts foreground time, opens and sessions per key (a rule id, an app or a website), per hour.
 * Pure Kotlin: the accessibility service calls [update] on every change and on a timer.
 *
 * - Time between two updates goes to the keys that were in front, unless the gap is longer than
 *   [maxStepSeconds] (phone asleep, service paused): then it is not counted.
 * - Coming back to a key within [sessionGapSeconds] continues the same session (no new open).
 */
class VisitCounter<K>(
    private val sessionGapSeconds: Long = 10,
    private val maxStepSeconds: Long = 90,
) {
    private data class Session(val millis: Long, val lastActive: LocalDateTime)

    private val slots = HashMap<Slot<K>, Totals>()
    private val dirty = HashSet<Slot<K>>()
    private val sessions = HashMap<K, Session>()
    private var active: Set<K> = emptySet()
    private var lastUpdate: LocalDateTime? = null

    fun update(nowActive: Set<K>, now: LocalDateTime) {
        lastUpdate?.let { last ->
            val elapsed = Duration.between(last, now).toMillis()
            if (elapsed in 1..maxStepSeconds * 1000) {
                for (key in active) {
                    add(Slot(key, last.toLocalDate(), last.hour), Totals(millis = elapsed))
                    sessions[key]?.let { sessions[key] = it.copy(millis = it.millis + elapsed) }
                }
            }
        }
        for (key in nowActive - active) {
            val session = sessions[key]
            if (session == null || Duration.between(session.lastActive, now).seconds > sessionGapSeconds) {
                sessions[key] = Session(millis = 0, lastActive = now)
                add(Slot(key, now.toLocalDate(), now.hour), Totals(opens = 1))
            }
        }
        for (key in active + nowActive) {
            sessions[key]?.let { sessions[key] = it.copy(lastActive = now) }
        }
        active = nowActive
        lastUpdate = now
    }

    fun dayTotals(key: K, date: LocalDate): Totals =
        (0..23).fold(Totals()) { acc, hour -> slots[Slot(key, date, hour)]?.let { acc + it } ?: acc }

    fun isActive(key: K): Boolean = key in active

    /** Length of the current session: the key is in front, or was within [sessionGapSeconds]. */
    fun sessionSeconds(key: K, now: LocalDateTime): Long {
        val session = sessions[key] ?: return 0
        val ongoing = key in active || Duration.between(session.lastActive, now).seconds <= sessionGapSeconds
        return if (ongoing) session.millis / 1000 else 0
    }

    /** After a session limit: the next visit starts a new session. */
    fun endSession(key: K) {
        sessions.remove(key)
    }

    /** Loads totals saved earlier (after the service restarts). */
    fun restore(slot: Slot<K>, totals: Totals) {
        slots[slot] = totals
    }

    /** Slots changed since the last call, with their full totals (to save). */
    fun takeDirty(): Map<Slot<K>, Totals> {
        val changed = dirty.associateWith { slots.getValue(it) }
        dirty.clear()
        return changed
    }

    /** Drops every counted slot of [key] (the user deleted its history). Sessions are kept. */
    fun forget(key: K) {
        slots.keys.removeAll { it.key == key }
        dirty.removeAll { it.key == key }
    }

    /** Frees memory: older days are already saved. */
    fun forgetBefore(date: LocalDate) {
        slots.keys.removeAll { it.date < date && it !in dirty }
    }

    private fun add(slot: Slot<K>, totals: Totals) {
        slots[slot] = (slots[slot] ?: Totals()) + totals
        dirty += slot
    }
}
