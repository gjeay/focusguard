package app.focusguard.rules

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class VisitCounterTest {

    private val day = LocalDate.of(2026, 11, 30)
    private fun at(hour: Int, minute: Int, second: Int = 0): LocalDateTime = day.atTime(hour, minute, second)

    /** Simulates the service: an update every [stepMillis] while [keys] are in front. */
    private fun VisitCounter<String>.stay(
        keys: Set<String>,
        from: LocalDateTime,
        seconds: Long,
        stepMillis: Long = 5_000,
    ): LocalDateTime {
        var t = from
        update(keys, t)
        repeat((seconds * 1000 / stepMillis).toInt()) {
            t = t.plusNanos(stepMillis * 1_000_000)
            update(keys, t)
        }
        return t
    }

    @Test
    fun `counts time and one open per visit`() {
        val c = VisitCounter<String>()
        val end = c.stay(setOf("insta"), at(10, 0), 120)
        c.update(emptySet(), end)
        assertEquals(120L, c.dayTotals("insta", day).seconds)
        assertEquals(1, c.dayTotals("insta", day).opens)
    }

    @Test
    fun `frequent updates do not lose time`() {
        val c = VisitCounter<String>()
        val end = c.stay(setOf("insta"), at(10, 0), 60, stepMillis = 300)
        c.update(emptySet(), end)
        assertEquals(60L, c.dayTotals("insta", day).seconds)
    }

    @Test
    fun `coming back quickly continues the session`() {
        val c = VisitCounter<String>(sessionGapSeconds = 10)
        var t = c.stay(setOf("insta"), at(10, 0), 60)
        t = c.stay(emptySet(), t, 5)
        t = c.stay(setOf("insta"), t, 60)
        assertEquals(1, c.dayTotals("insta", day).opens)
        assertEquals(120L, c.sessionSeconds("insta", t))
        t = c.stay(emptySet(), t, 15)
        c.stay(setOf("insta"), t, 10)
        assertEquals(2, c.dayTotals("insta", day).opens)
    }

    @Test
    fun `long gaps are not counted`() {
        val c = VisitCounter<String>(maxStepSeconds = 90)
        c.update(setOf("insta"), at(10, 0))
        c.update(setOf("insta"), at(11, 0))
        assertEquals(0L, c.dayTotals("insta", day).seconds)
    }

    @Test
    fun `app and website of one rule share the same counter`() {
        // The service passes the rule id for both the app and its websites.
        val c = VisitCounter<String>()
        var t = c.stay(setOf("rule-1"), at(10, 0), 120) // Instagram app
        t = c.stay(setOf("rule-1"), t, 180) // instagram.com in Chrome, right after
        c.update(emptySet(), t)
        assertEquals(300L, c.dayTotals("rule-1", day).seconds)
        assertEquals(1, c.dayTotals("rule-1", day).opens)
    }

    @Test
    fun `days are counted separately`() {
        val c = VisitCounter<String>()
        val end = c.stay(setOf("insta"), day.atTime(23, 59, 0), 120)
        c.update(emptySet(), end)
        assertEquals(60L, c.dayTotals("insta", day).seconds)
        assertEquals(60L, c.dayTotals("insta", day.plusDays(1)).seconds)
    }

    @Test
    fun `forget drops the counted time of one key only`() {
        val c = VisitCounter<String>()
        val end = c.stay(setOf("insta", "web"), at(10, 0), 60)
        c.update(emptySet(), end)
        c.forget("insta")
        assertEquals(0L, c.dayTotals("insta", day).seconds)
        assertEquals(60L, c.dayTotals("web", day).seconds)
        assertEquals(setOf("web"), c.takeDirty().keys.map { it.key }.toSet())
    }
}
