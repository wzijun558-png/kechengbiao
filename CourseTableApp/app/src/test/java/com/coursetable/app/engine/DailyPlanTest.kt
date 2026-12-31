package com.coursetable.app.engine

import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.DEFAULT_WEEKDAY_NAMES
import com.coursetable.app.model.Schedule
import com.coursetable.app.model.TimePair
import org.junit.Assert.*
import org.junit.Test
import java.time.Duration
import java.time.LocalDate

class DailyPlanTest {
    private val monday = LocalDate.of(2027, 3, 1)
    private fun entry(first: Int, span: Int = 2, day: Int = 0, weeks: Set<Int> = setOf(1)) =
        CourseEntry(day, "示例课 $first", "", "", weeks, true, false, "", first, span, "")
    private fun schedule(vararg entries: CourseEntry) =
        Schedule(listOf("合成课表"), monday, 3, "", DEFAULT_WEEKDAY_NAMES, entries.toList())

    @Test fun bellsCountdownTravelAndMondayAreBasedOnRealTime() {
        val plan = DailyPlan(schedule(entry(1), entry(3), entry(7)))
        val before = plan.at(monday.atTime(8, 0, 1))
        assertEquals(6, before.remainingSlots)
        assertEquals(monday.atTime(17, 0), before.finish)
        assertEquals(Duration.ofSeconds(599), before.freeTime(10))
        assertEquals(Duration.ZERO, before.freeTime(20))
        assertTrue(before.mondayEarly)
        assertTrue(JilongDay.mondayLine(before)!!.contains("周一受难日"))
        val start = plan.at(monday.atTime(8, 20))
        assertEquals(monday.atTime(10, 0), start.busyUntil)
        assertEquals(Duration.ofMinutes(10), start.freeTime(10))
        assertEquals(0, start.survived)
        val bell = plan.at(monday.atTime(10, 0))
        assertNull(bell.busyUntil)
        assertEquals(1, bell.survived)
        assertEquals(4, bell.remainingSlots)
        assertTrue(JilongDay.mondayLine(bell)!!.contains("熬过"))
        val free = plan.at(monday.atTime(17, 0))
        assertEquals(0, free.remainingSlots)
        assertNull(free.next)
        assertNull(free.freeTime(5))
    }

    @Test fun earlyCountsDistinctScheduledDaysNotOverlapsOrAttendance() {
        val a = entry(1, weeks = setOf(1, 3))
        val b = a.copy(name = "冲突课")
        val plan = DailyPlan(schedule(a, b, entry(1, day = 1)))
        val first = plan.at(monday.atTime(8, 45))
        assertEquals(2, first.remainingSlots)
        assertEquals(3, first.earlyDays)
        assertEquals(1, plan.at(monday.plusDays(1).atTime(8, 21)).survived)
        assertNull(JilongDay.mondayLine(plan.at(monday.plusDays(1).atTime(8, 21))))
        val even = plan.at(monday.plusWeeks(1).atTime(9, 0))
        assertFalse(even.mondayEarly)
        assertNull(even.finish)
        assertEquals(2, even.survived)
        assertEquals(monday.plusWeeks(2).atTime(8, 20), even.next?.start)
    }

    @Test fun nextClassAcrossMidnightSemesterBoundsAndMove() {
        val course = entry(1)
        val s = schedule(course)
        val plan = DailyPlan(s)
        assertEquals(Duration.ofHours(9), plan.at(monday.minusDays(1).atTime(23, 10)).freeTime(10))
        val after = plan.at(monday.plusWeeks(3).atStartOfDay())
        assertEquals(1, after.survived)
        assertNull(after.next)
        val changed = CourseMovePlanner.plan(s, CourseMovePlanner.select(1, course, 1), 2, 2, 5).updated
        val moved = DailyPlan(changed).at(monday.atTime(8, 30))
        assertEquals(monday.plusDays(9).atTime(13, 20), moved.next?.start)
        assertEquals(0, moved.earlyDays)
        assertFalse(moved.mondayEarly)
        assertNull(DailyPlan(null).at(monday.atStartOfDay()).term)
    }

    @Test fun useCustomBellsAndKeepBreakInsideLongBlocks() {
        val s = schedule(entry(1, span = 4)).copy(timePairs = listOf(
            TimePair("1-2节", "09:00", "09:50", ""),
            TimePair("3-4节", "10:15", "11:50", "")))
        val plan = DailyPlan(s)
        val during = plan.at(monday.atTime(9, 15))
        assertFalse(during.mondayEarly)
        assertEquals(Duration.ofMinutes(15), during.freeTime(10))
        val pause = plan.at(monday.atTime(9, 55))
        assertNull(pause.busyUntil)
        assertEquals(2, pause.remainingSlots)
        assertEquals(Duration.ofMinutes(10), pause.freeTime(10))
        val joined = DailyPlan(s.copy(timePairs = s.timePairs.map { it.copy(end = "11:50") }))
        assertEquals(monday.atTime(11, 50), joined.at(monday.atTime(9, 20)).busyUntil)
    }

    @Test fun unknownSlotsOrWeeksNeverClaimFreeTime() {
        val s = schedule(entry(11), entry(1, day = 2))
        val noClock = DailyPlan(s).at(monday.atTime(12, 0))
        assertTrue(noClock.uncertainToday)
        assertNull(noClock.freeTime(0))
        val broken = s.copy(timePairs = listOf(TimePair("11-12节", "25:55", "26:15", "")))
        assertTrue(DailyPlan(broken).at(monday.atStartOfDay()).uncertainToday)
        val unknown = entry(1, day = 1, weeks = emptySet()).copy(unparsedWeekTokens = true)
        val partial = DailyPlan(schedule(unknown, entry(3, day = 2))).at(monday.atTime(17, 0))
        assertTrue(partial.nextUncertain)
        assertNull(partial.freeTime(0))
        assertEquals(0, partial.earlyDays)
    }

    @Test fun sameDaySameSlipAndIndependentCompanionSchedule() {
        assertEquals(DailyFortune.forDay(monday), DailyFortune.forDay(monday))
        assertNotEquals(DailyFortune.forDay(monday), DailyFortune.forDay(monday.plusDays(1)))
        assertEquals(7, JilongDay.lessons(monday).size)
        assertNotEquals(JilongDay.lessons(monday), JilongDay.lessons(monday.plusDays(1)))
        assertEquals(0, DailyPlan(schedule()).at(monday.atTime(8, 45)).earlyDays)
    }

    @Test fun nestsRespectVisibleColumnsAndConsecutiveVacancies() {
        fun gap(n: Int) = JilongNest.choose(listOf(0), mapOf(0 to listOf(entry(1, 2),
            entry(3 + n, 8 - n))), 10, monday, monday)
        assertNull(gap(0))
        assertEquals(JilongNest.Kind.READ, gap(1)?.kind)
        assertEquals(JilongNest.Kind.NAP, gap(2)?.kind)
        assertEquals(JilongNest.Kind.LIBRARY, gap(4)?.kind)
        assertEquals(3, gap(4)?.first)
        assertEquals(0, gap(4)?.day)
        assertEquals(2, gap(4)?.height)
        assertEquals(gap(4), gap(4))
        assertNull(JilongNest.choose(emptyList(), emptyMap(), 10, monday, monday))
    }
}
