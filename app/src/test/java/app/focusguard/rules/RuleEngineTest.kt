package app.focusguard.rules

import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEngineTest {

    private val insta = "com.instagram.android"
    private val monday = LocalDate.of(2026, 11, 30)
    private val tuesday = monday.plusDays(1)
    private val friday = monday.plusDays(4)
    private val saturday = monday.plusDays(5)
    private val everyDay = DayOfWeek.values().toSet()
    private val weekdays = everyDay - SATURDAY - SUNDAY

    private fun rule(vararg conditions: Condition, enabled: Boolean = true, id: Long = 1) =
        Rule(id, TargetGroup("Instagram", setOf(insta)), conditions.toList(), enabled)

    private fun schedule(days: Set<DayOfWeek>, start: Int, end: Int) =
        Condition.Schedule(days, LocalTime.of(start, 0), LocalTime.of(end, 0))

    private fun at(date: LocalDate, hour: Int, minute: Int = 0): LocalDateTime = date.atTime(hour, minute)

    @Test
    fun `always blocks forever`() {
        val block = RuleEngine.blockFor(insta, at(monday, 10), listOf(rule(Condition.Always)))
        assertTrue(block!!.forever)
    }

    @Test
    fun `other apps are not blocked`() {
        assertNull(RuleEngine.blockFor("com.whatsapp", at(monday, 10), listOf(rule(Condition.Always))))
    }

    @Test
    fun `disabled rule does not block`() {
        assertNull(RuleEngine.blockFor(insta, at(monday, 10), listOf(rule(Condition.Always, enabled = false))))
    }

    @Test
    fun `work hours block inside the window only`() {
        val rules = listOf(rule(schedule(weekdays, 9, 17)))
        assertEquals(at(monday, 17), RuleEngine.blockFor(insta, at(monday, 10), rules)?.until)
        assertNull(RuleEngine.blockFor(insta, at(monday, 8, 59), rules))
        assertNull(RuleEngine.blockFor(insta, at(monday, 17), rules))
        assertNull(RuleEngine.blockFor(insta, at(saturday, 10), rules))
    }

    @Test
    fun `night window before midnight ends next morning`() {
        val rules = listOf(rule(schedule(everyDay, 22, 7)))
        assertEquals(at(tuesday, 7), RuleEngine.blockFor(insta, at(monday, 23), rules)?.until)
        assertNull(RuleEngine.blockFor(insta, at(monday, 21, 59), rules))
    }

    @Test
    fun `night window after midnight ends the same morning`() {
        val rules = listOf(rule(schedule(everyDay, 22, 7)))
        assertEquals(at(tuesday, 7), RuleEngine.blockFor(insta, at(tuesday, 6, 59), rules)?.until)
        assertNull(RuleEngine.blockFor(insta, at(tuesday, 7), rules))
    }

    @Test
    fun `night window follows the day it starts`() {
        val rules = listOf(rule(schedule(setOf(FRIDAY), 22, 7)))
        assertEquals(at(saturday, 7), RuleEngine.blockFor(insta, at(saturday, 3), rules)?.until)
        assertNull(RuleEngine.blockFor(insta, at(friday, 3), rules))
    }

    @Test
    fun `same start and end means the whole day`() {
        val rules = listOf(rule(schedule(setOf(MONDAY), 0, 0)))
        assertEquals(tuesday.atStartOfDay(), RuleEngine.blockFor(insta, at(monday, 15), rules)?.until)
        assertNull(RuleEngine.blockFor(insta, at(tuesday, 15), rules))
    }

    @Test
    fun `website of the group is blocked in a browser`() {
        val chrome = "com.android.chrome"
        val rules = listOf(
            Rule(1, TargetGroup("Instagram", setOf(insta), setOf("instagram.com")), listOf(Condition.Always)),
        )
        val block = RuleEngine.blockFor(chrome, "m.instagram.com", at(monday, 10), rules)
        assertEquals("m.instagram.com", block?.website)
        assertNull(RuleEngine.blockFor(chrome, "wikipedia.org", at(monday, 10), rules))
        assertNull(RuleEngine.blockFor(chrome, null, at(monday, 10), rules))
        assertNull(RuleEngine.blockFor(insta, at(monday, 10), rules)?.website)
    }

    @Test
    fun `adult list blocks listed sites only for rules that use it`() {
        val chrome = "com.android.chrome"
        val adult = Rule(1, TargetGroup("Adult", emptySet(), adultList = true), listOf(Condition.Always))
        val other = Rule(2, TargetGroup("Other", emptySet()), listOf(Condition.Always))
        assertTrue(RuleEngine.blockFor(chrome, "listed.example", at(monday, 10), listOf(adult), inAdultList = true)!!.forever)
        assertNull(RuleEngine.blockFor(chrome, "fine.example", at(monday, 10), listOf(adult), inAdultList = false))
        assertNull(RuleEngine.blockFor(chrome, "listed.example", at(monday, 10), listOf(other), inAdultList = true))
    }

    @Test
    fun `daily budget blocks until midnight once used up`() {
        val rules = listOf(rule(Condition.DailyBudget(5)))
        assertNull(RuleEngine.blockFor(insta, null, at(monday, 10), rules) { RuleUsage(secondsToday = 299) })
        val block = RuleEngine.blockFor(insta, null, at(monday, 10), rules) { RuleUsage(secondsToday = 300) }
        assertEquals(tuesday.atStartOfDay(), block?.until)
        assertEquals(Condition.DailyBudget(5), block?.reason)
    }

    @Test
    fun `open limit blocks the open after the last allowed one`() {
        val rules = listOf(rule(Condition.OpenLimit(3)))
        assertNull(RuleEngine.blockFor(insta, null, at(monday, 10), rules) { RuleUsage(opensToday = 3) })
        assertEquals(
            tuesday.atStartOfDay(),
            RuleEngine.blockFor(insta, null, at(monday, 10), rules) { RuleUsage(opensToday = 4) }?.until,
        )
    }

    @Test
    fun `session limit starts a cooldown`() {
        val rules = listOf(rule(Condition.SessionLimit(10, 30)))
        val now = at(monday, 10)
        assertNull(RuleEngine.blockFor(insta, null, now, rules) { RuleUsage(sessionSeconds = 599, inSession = true) })
        assertEquals(
            now.plusMinutes(30),
            RuleEngine.blockFor(insta, null, now, rules) { RuleUsage(sessionSeconds = 600, inSession = true) }?.until,
        )
        val cooldown = now.plusMinutes(20)
        assertEquals(cooldown, RuleEngine.blockFor(insta, null, now, rules) { RuleUsage(cooldownUntil = cooldown) }?.until)
        assertNull(RuleEngine.blockFor(insta, null, cooldown, rules) { RuleUsage(cooldownUntil = cooldown) })
    }

    @Test
    fun `seconds left takes the closest time limit`() {
        val r = rule(Condition.DailyBudget(5), Condition.SessionLimit(10, 30))
        assertEquals(60L, RuleEngine.secondsLeft(r, RuleUsage(secondsToday = 240, sessionSeconds = 100, inSession = true)))
        assertEquals(30L, RuleEngine.secondsLeft(r, RuleUsage(secondsToday = 0, sessionSeconds = 570, inSession = true)))
        assertNull(RuleEngine.secondsLeft(rule(Condition.Always), RuleUsage()))
    }

    @Test
    fun `keywords match apps, sites of any ending, and searches`() {
        val chrome = "com.android.chrome"
        val insta = Rule(1, TargetGroup("Insta", emptySet(), keywords = setOf("instagram")), listOf(Condition.Always))
        val now = at(monday, 10)
        assertNull(RuleEngine.blockFor("com.instagram.android", now, listOf(insta))?.website)
        assertTrue(RuleEngine.blockFor("com.instagram.lite", now, listOf(insta)) != null)
        assertEquals("instagram.fr", RuleEngine.blockFor(chrome, "instagram.fr", now, listOf(insta))?.website)
        assertTrue(RuleEngine.blockFor(chrome, "cdninstagram.com", now, listOf(insta)) != null)
        assertNull(RuleEngine.blockFor(chrome, "wikipedia.org", now, listOf(insta)))

        val porn = Rule(2, TargetGroup("Adult", emptySet(), keywords = setOf("porn")), listOf(Condition.Always))
        // Search words shown in the address bar (no website), or in the address itself.
        assertEquals("free porn", RuleEngine.blockFor(chrome, null, now, listOf(porn), address = "free porn")?.website)
        assertTrue(RuleEngine.blockFor(chrome, "google.com", now, listOf(porn), address = "google.com/search?q=porn") != null)
        assertNull(RuleEngine.blockFor(chrome, "google.com", now, listOf(porn), address = "google.com/search?q=cats"))
    }

    @Test
    fun `keywords are cleaned and must have 3 letters`() {
        assertEquals("porn", Keywords.normalize("  Porn "))
        assertEquals("casino", Keywords.normalize("casino!"))
        assertNull(Keywords.normalize("ab"))
    }

    @Test
    fun `a paused rule does not block until the pause ends`() {
        val now = at(monday, 10)
        val paused = rule(Condition.Always).copy(pausedUntil = now.plusMinutes(10))
        assertNull(RuleEngine.blockFor(insta, now, listOf(paused)))
        assertTrue(RuleEngine.blockFor(insta, now.plusMinutes(10), listOf(paused)) != null)
    }

    @Test
    fun `strongest block wins`() {
        val night = rule(schedule(everyDay, 22, 7), id = 1)
        val late = rule(schedule(everyDay, 20, 23), id = 2)
        assertEquals(at(tuesday, 7), RuleEngine.blockFor(insta, at(monday, 22, 30), listOf(night, late))?.until)
        val always = rule(Condition.Always, id = 3)
        assertTrue(RuleEngine.blockFor(insta, at(monday, 22, 30), listOf(night, always))!!.forever)
    }
}
