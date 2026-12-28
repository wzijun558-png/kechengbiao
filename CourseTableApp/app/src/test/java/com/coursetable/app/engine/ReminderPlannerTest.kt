package com.coursetable.app.engine

import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.Schedule
import com.coursetable.app.model.DEFAULT_WEEKDAY_NAMES
import com.coursetable.app.model.DEFAULT_TIME_PAIRS
import com.coursetable.app.model.TimePair
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ReminderPlannerTest {
    private val start = LocalDate.of(2027, 3, 1)
    private fun course(name: String, day: Int = 0, slot: Int = 1, weeks: Set<Int> = setOf(1,3), unknown: Boolean = false) =
        CourseEntry(day, name, "示例教师", "单周", weeks, true, unknown, "示例教室", slot, 2, name)
    private fun schedule(vararg courses: CourseEntry, pairs: List<TimePair> = DEFAULT_TIME_PAIRS) =
        Schedule(listOf("合成测试课表"), start, 4, "", DEFAULT_WEEKDAY_NAMES, courses.toList(), pairs)

    @Test fun dailyCutoffAtAndAfter() {
        assertEquals(start.atTime(7,30), ReminderPlanner.nextDaily(start.atTime(7,29), LocalTime.of(7,30)))
        assertEquals(start.plusDays(1).atTime(7,30), ReminderPlanner.nextDaily(start.atTime(7,30), LocalTime.of(7,30)))
        assertEquals(start.plusDays(1).atTime(7,30), ReminderPlanner.nextDaily(start.atTime(22,0), LocalTime.of(7,30)))
    }

    @Test fun leadTimeAndOddWeek() {
        val s = schedule(course("测试"))
        val first = ReminderPlanner.classAlerts(s, start.atTime(0,0), 10)
        assertEquals(1, first.size)
        assertEquals(start.atTime(8,10), first.single().fireAt)
        assertTrue(ReminderPlanner.classAlerts(s, start.plusWeeks(1).atTime(0,0), 10).isEmpty())
        assertTrue(ReminderPlanner.classAlerts(s, start.minusWeeks(3).atTime(0,0), 10).isEmpty())
        assertTrue(ReminderPlanner.classAlerts(s, start.plusWeeks(4).atTime(0,0), 10).isEmpty())
    }

    @Test fun crossingMidnightAndPastCutoff() {
        val s = schedule(course("午夜", day=1), pairs=listOf(TimePair("1-2节","00:10","01:00","00:10-01:00")))
        val alert = ReminderPlanner.classAlerts(s, start.atTime(23,49), 20).single()
        assertEquals(start.atTime(23,50), alert.fireAt)
        assertEquals(start.plusDays(1), alert.date)
        assertTrue(ReminderPlanner.classAlerts(s, start.atTime(23,50), 20).isEmpty())
    }

    @Test fun simultaneousCoursesGroupedAndMissingTimeSkipped() {
        val s = schedule(course("甲"), course("乙"), course("缺时刻",slot=11),
            course("未知周", weeks=emptySet(), unknown=true))
        val groups = ReminderPlanner.groupedAlerts(s, start.atTime(7,0), 10)
        assertEquals(1, groups.size)
        assertEquals(listOf("甲","乙"), groups.single().map { it.course.name })
    }
}
