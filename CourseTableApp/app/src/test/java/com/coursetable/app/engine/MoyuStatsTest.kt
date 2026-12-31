package com.coursetable.app.engine

import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.DEFAULT_WEEKDAY_NAMES
import com.coursetable.app.model.Schedule
import com.coursetable.app.model.TimePair
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class MoyuStatsTest {
    private val monday = LocalDate.of(2027, 3, 1)
    private fun entry(day: Int = 0, first: Int = 1, span: Int = 2,
                      name: String = "线性代数", teacher: String = "", weeks: Set<Int> = setOf(1)) =
        CourseEntry(day, name, teacher, "", weeks, true, false, "", first, span, "")
    private fun schedule(vararg entries: CourseEntry) =
        Schedule(listOf("测试课表"), monday, 3, "", DEFAULT_WEEKDAY_NAMES, entries.toList())
    private fun stats(vararg entries: CourseEntry) = MoyuStats(DailyPlan(schedule(*entries)))

    @Test fun semesterClampsToCalendarAndNoTimetableIsNotVacation() {
        val s = stats()
        assertEquals(0, s.semester(monday.minusDays(1).atStartOfDay())!!.percent)
        assertEquals(50, s.semester(monday.plusDays(10).atTime(12, 0))!!.percent)
        assertEquals(100, s.semester(monday.plusWeeks(3).atStartOfDay())!!.percent)
        assertEquals(21L, s.semester(monday.atStartOfDay())!!.totalDays)
        assertEquals(1, s.defaultWeek(monday.minusDays(1)))
        assertEquals(3, s.defaultWeek(monday.plusWeeks(4)))
        val none = MoyuStats(DailyPlan(null))
        assertNull(none.semester(monday.atStartOfDay()))
        assertNull(none.week(1, monday.atStartOfDay(), 0))
        assertNull(none.day(monday, monday.atStartOfDay()))
    }

    @Test fun rankingsRespectOddEvenWeeksTeacherAndOverlap() {
        val a = entry(weeks = setOf(1,3))
        val s = stats(a, a.copy(startSlot = 2, slotSpan = 1), a.copy(teacher = "另一位教师"),
            entry(day=1, first=3, name="英语", weeks=setOf(2)))
        val rank = s.rank(monday.atTime(9,0))
        assertEquals(3, rank.size)
        assertEquals(200L, rank.first().total)
        assertEquals(40L, rank.first().elapsed)
        assertEquals(100L, rank.last().total)
        assertEquals(100L, s.day(monday, monday.atTime(9,0))!!.minutes)
        assertEquals(40L, s.day(monday, monday.atTime(9,0))!!.elapsed)
        assertEquals(0L, s.day(monday.plusWeeks(1), monday.atStartOfDay())!!.minutes)
    }

    @Test fun sufferingScoreCountsLateEarlyPassingAndFullDay() {
        val day = stats(entry(span=10)).day(monday, monday.atStartOfDay())!!
        assertTrue(day.early)
        assertTrue(day.late)
        assertTrue(day.full)
        assertEquals(2, day.consecutive) // lunch/dinner break interrupts the streak
        assertEquals(95, day.score)
        val vacant = stats().day(monday, monday.atStartOfDay())!!
        assertEquals(0, vacant.score)
        assertFalse(vacant.full)
        assertNull(stats().day(monday.minusDays(1), monday.atStartOfDay()))
    }

    @Test fun goldenGapExcludesOvernightAndOrdinaryWeekendsAndDeductsTravel() {
        // Weekdays all have morning/evening lessons; Monday has a particularly long internal gap.
        val list = (0..4).flatMap { d -> listOf(entry(day=d), entry(day=d, first=9)) +
            if (d == 0) emptyList() else listOf(entry(day=d, first=5)) }
        val s = stats(*list.toTypedArray())
        val w = s.week(1, monday.atTime(10,0), 15)!!
        val golden = w.golden!!
        assertEquals(monday.atTime(10,0), golden.span.start)
        assertEquals(monday.atTime(18,0), golden.span.end)
        assertEquals(465L, golden.usableMinutes)
        assertFalse(golden.allDay)
        assertEquals(7, w.days.size)
        assertEquals(1350L, w.classMinutes)
        assertEquals(100L, w.elapsedMinutes)
        assertEquals(2000L, w.freeMinutes)
        val allFree = stats().week(1, monday.atStartOfDay(), 60)!!.golden!!
        assertTrue(allFree.allDay)
        assertEquals(670L, allFree.usableMinutes)
    }

    @Test fun finalClassOfTheWeekControlsVictoryIncludingWeekendAndNoClassWeeks() {
        val friday = monday.plusDays(4)
        val sunday = monday.plusDays(6)
        val s = stats(entry(day=4), entry(day=6, first=9))
        val w = s.week(1, friday.atTime(10,0), 0)!!
        assertFalse(w.victorious(friday.atTime(10,0)))
        assertFalse(w.victorious(sunday.atTime(19,29)))
        assertTrue(w.victorious(sunday.atTime(19,30)))
        assertFalse(w.victorious(sunday.plusDays(1).atStartOfDay()))
        assertFalse(stats().week(1, friday.atTime(20,0), 0)!!.victorious(friday.atTime(20,0)))
        val fridayOnly = stats(entry(day=4)).week(1, friday.atTime(9,0), 0)!!
        assertTrue(fridayOnly.victorious(friday.atTime(10,0)))
    }

    @Test fun unknownTimesOrPartiallyParsedWeeksNeverPromiseFreeTimeOrVictory() {
        val unknown = entry(day=4, first=11)
        val uncertain = entry(day=2, weeks=setOf(1)).copy(unparsedWeekTokens=true)
        val s = stats(unknown, uncertain, entry(day=0))
        val today = s.day(monday.plusDays(4), monday.atStartOfDay())!!
        assertNull(today.score)
        assertTrue(today.free.isEmpty())
        val w = s.week(1, monday.atTime(20,0), 0)!!
        assertTrue(w.partial)
        assertFalse(w.victorious(monday.plusDays(5).atStartOfDay()))
        assertTrue(s.week(2, monday.plusWeeks(1).atStartOfDay(), 0)!!.partial)
        assertTrue(s.hasUnconfirmed)
    }

    @Test fun customBellsAndMovedCourseAreRecalculated() {
        val a = entry()
        val before = schedule(a).copy(timePairs=listOf(TimePair("1-2节", "09:00", "09:50", "")))
        val s = MoyuStats(DailyPlan(before))
        assertEquals(50L, s.day(monday, monday.atStartOfDay())!!.minutes)
        assertFalse(s.day(monday, monday.atStartOfDay())!!.early)
        val moved = CourseMovePlanner.plan(before, CourseMovePlanner.select(1,a,1), 2, 2, 1).updated
        val after = MoyuStats(DailyPlan(moved))
        assertEquals(0L, after.day(monday, monday.atStartOfDay())!!.minutes)
        assertEquals(50L, after.day(monday.plusDays(9), monday.atStartOfDay())!!.minutes)
        assertEquals(50L, after.rank(monday.atStartOfDay()).single().total)
        assertFalse(after.week(1,monday.atStartOfDay(),0)!!.partial)
    }
}
