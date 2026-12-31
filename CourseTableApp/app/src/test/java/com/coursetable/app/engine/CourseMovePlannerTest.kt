package com.coursetable.app.engine

import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.Schedule
import com.coursetable.app.model.ScheduleCodec
import com.coursetable.app.model.DEFAULT_WEEKDAY_NAMES
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CourseMovePlannerTest {
    private val start = LocalDate.of(2027,3,1)
    private fun course(name: String, day: Int = 0, slot: Int = 1, span: Int = 2,
                       weeks: Set<Int> = setOf(1,3), annotated: Boolean = true) =
        CourseEntry(day,name,"模拟教师","",weeks,annotated,false,"模拟教室",slot,span,name)
    private fun schedule(vararg entries: CourseEntry) =
        Schedule(listOf("合成测试课表"), start, 4, "", DEFAULT_WEEKDAY_NAMES, entries.toList())
    private fun slots(s: Schedule, week: Int, day: Int, name: String): Set<Int> =
        s.entriesOn(week,day).filter { it.name == name }.flatMap { (it.startSlot..it.endSlot()).toList() }.toSet()

    @Test fun crossWeekTwoPeriodsPreservesThreePlusRemainderAndRepeats() {
        val a = course("甲",span=4)
        val s = schedule(a)
        val selected = CourseMovePlanner.select(1,a,2)
        assertEquals(2, selected.span)
        val moved = CourseMovePlanner.plan(s,selected,2,1,5).updated
        assertEquals(setOf(1,4),slots(moved,1,0,"甲"))
        assertEquals(setOf(5,6),slots(moved,2,1,"甲"))
        assertEquals(setOf(1,2,3,4),slots(moved,3,0,"甲"))
        assertEquals(emptySet<Int>(),slots(moved,2,0,"甲"))
        assertEquals(moved,ScheduleCodec.fromJson(ScheduleCodec.toJson(moved)))
        assertEquals(3, CourseMovePlanner.select(1,a,4).start)
    }

    @Test fun onePeriodAndTwoPeriodSwapKeepsEachLength() {
        val a = course("甲",span=1)
        val b = course("乙",day=2,slot=5,span=2,weeks=setOf(2,4))
        val s = schedule(a,b)
        val p = CourseMovePlanner.plan(s,CourseMovePlanner.select(1,a,1),2,2,5,b)
        assertEquals(setOf(1,2),slots(p.updated,1,0,"乙"))
        assertEquals(setOf(5),slots(p.updated,2,2,"甲"))
        assertEquals(setOf(1),slots(p.updated,3,0,"甲"))
        assertEquals(setOf(5,6),slots(p.updated,4,2,"乙"))
        assertEquals(emptySet<Int>(), slots(p.updated,2,2,"乙"))
    }

    @Test fun swapIntoLongBlockKeepsUnselectedPeriods() {
        val a = course("甲")
        val b = course("乙",day=1,slot=3,span=4,weeks=setOf(1,2))
        val s = schedule(a,b)
        val p = CourseMovePlanner.plan(s,CourseMovePlanner.select(1,a,1),1,1,4,b)
        assertEquals(setOf(4,5), slots(p.updated,1,1,"甲"))
        assertEquals(setOf(3,6), slots(p.updated,1,1,"乙"))
        assertEquals(setOf(1,2), slots(p.updated,1,0,"乙"))
        assertEquals(setOf(3,4,5,6), slots(p.updated,2,1,"乙"))
    }

    @Test fun conflictingDestinationIsRejectedWithoutMutation() {
        val a = course("甲")
        val b = course("乙",day=1,slot=4,span=1,weeks=setOf(1))
        val s = schedule(a,b)
        assertThrows(CourseMovePlanner.Conflict::class.java) {
            CourseMovePlanner.plan(s,CourseMovePlanner.select(1,a,1),1,1,3)
        }
        assertThrows(CourseMovePlanner.Conflict::class.java) {
            CourseMovePlanner.plan(s,CourseMovePlanner.select(1,a,1),1,1,10)
        }
        assertEquals(listOf(a,b),s.entries)
    }

    @Test fun unequalSwapCannotOverwriteAdjacentCourse() {
        val a = course("甲",slot=1,span=1)
        val b = course("乙",day=1,slot=3,weeks=setOf(1))
        val c = course("丙",slot=2,span=1,weeks=setOf(1))
        val s = schedule(a,b,c)
        assertThrows(CourseMovePlanner.Conflict::class.java) {
            CourseMovePlanner.plan(s,CourseMovePlanner.select(1,a,1),1,1,3,b)
        }
    }

    @Test fun noAnnotationSeriesKeepsEveryOtherWeekAndMovesOnlyOne() {
        val a = course("甲",weeks=emptySet(),annotated=false)
        val s = schedule(a)
        val p = CourseMovePlanner.plan(s,CourseMovePlanner.select(2,a,1),3,5,7)
        assertEquals(setOf(1,2),slots(p.updated,1,0,"甲"))
        assertEquals(emptySet<Int>(),slots(p.updated,2,0,"甲"))
        assertEquals(setOf(1,2),slots(p.updated,3,0,"甲"))
        assertEquals(setOf(7,8),slots(p.updated,3,5,"甲"))
        assertEquals(setOf(1,2),slots(p.updated,4,0,"甲"))
    }

    @Test fun notificationAndCalendarUseNewDatesOnly() {
        val a = course("甲",weeks=setOf(1,3))
        val s = schedule(a)
        val p = CourseMovePlanner.plan(s,CourseMovePlanner.select(1,a,1),2,1,5)
        val events = CalendarOccurrencePlanner.plan(p.updated).toList()
        assertEquals(listOf(start.plusDays(8).atTime(13,20),start.plusWeeks(2).atTime(8,20)),events.map { it.start })
        val oldWeek = ReminderPlanner.classAlerts(p.updated,start.atTime(0,0),10)
        assertTrue(oldWeek.isEmpty())
        val future = ReminderPlanner.classAlerts(p.updated,start.plusWeeks(1).atTime(0,0),10)
        assertEquals(start.plusDays(8).atTime(13,10),future.single().fireAt)
    }

    @Test fun swapSameRepeatingSeriesAcrossWeeksWithoutDuplicating() {
        val a = course("甲",span=4,weeks=setOf(1,2,3))
        val s = schedule(a)
        val p = CourseMovePlanner.plan(s,CourseMovePlanner.select(1,a,1),2,0,3,a)
        for (week in 1..3) {
            assertEquals(setOf(1,2,3,4),slots(p.updated,week,0,"甲"))
            assertEquals(4,p.updated.entriesOn(week,0).sumOf { it.slotSpan })
        }
    }
    @Test fun deleteSelectedPeriodsPreservesOtherWeeksAndRemainders() {
        val a = course("甲",span=4)
        val s = schedule(a)
        val edited = CourseMovePlanner.delete(s, CourseMovePlanner.select(1,a,2))
        assertEquals(setOf(1,4),slots(edited,1,0,"甲"))
        assertEquals(setOf(1,2,3,4),slots(edited,3,0,"甲"))
        assertEquals(s.courseCatalog,edited.courseCatalog)
        assertEquals(edited,ScheduleCodec.fromJson(ScheduleCodec.toJson(edited)))
    }

    @Test fun lastOccurrenceCanBeDeletedAndReaddedFromPersistedCatalog() {
        val a = course("甲",span=1,weeks=setOf(1))
        val s = schedule(a)
        val gone = CourseMovePlanner.delete(s,CourseMovePlanner.select(1,a,1))
        assertTrue(gone.entries.isEmpty())
        val loaded = ScheduleCodec.fromJson(ScheduleCodec.toJson(gone))
        val added = CourseMovePlanner.addCourse(loaded,4,6,10,1,loaded.courseCatalog.single())
        val e = added.entries.single()
        assertEquals(a.name,e.name)
        assertEquals(a.teacher,e.teacher)
        assertEquals(a.room,e.room)
        assertTrue(e.activeOn(4,6))
        assertFalse(e.activeOnWeek(1))
        assertEquals(setOf(10),slots(added,4,6,"甲"))
    }

    @Test fun addRejectsOverlapInvalidDatesAndOutOfBounds() {
        val a = course("甲",slot=4,span=1,weeks=setOf(1))
        val s = schedule(a)
        assertEquals(listOf(1), CourseMovePlanner.availableSpans(s,1,0,3))
        assertEquals(emptyList<Int>(), CourseMovePlanner.availableSpans(s,1,0,4))
        assertEquals(listOf(1),CourseMovePlanner.availableSpans(s,1,0,10))
        assertEquals(listOf(1,2),CourseMovePlanner.availableSpans(s,2,0,3))
        for ((week,day,slot) in listOf(Triple(1,0,3),Triple(1,0,10),Triple(0,0,1),Triple(1,7,1))) {
            assertThrows(CourseMovePlanner.Conflict::class.java) {
                CourseMovePlanner.addCourse(s,week,day,slot,2,s.courseCatalog.single())
            }
        }
        assertThrows(CourseMovePlanner.Conflict::class.java) {
            CourseMovePlanner.addActivity(s,2,0,1,1,"  ")
        }
        assertEquals(listOf(a),s.entries)
    }

    @Test fun activityPersistsOnlyOnSelectedWeekAndIsNotCourseTemplate() {
        val s = schedule(course("甲"))
        val added = CourseMovePlanner.addActivity(s,2,2,5,2,"  自习  ","图书馆")
        val reloaded = ScheduleCodec.fromJson(ScheduleCodec.toJson(added))
        val activity = reloaded.entriesOn(2,2).single()
        assertEquals("自习",activity.name)
        assertEquals("图书馆",activity.room)
        assertTrue(activity.isCustomActivity)
        assertEquals(s.courseCatalog,reloaded.courseCatalog)
        assertTrue(reloaded.entriesOn(1,2).isEmpty())
        val moved = CourseMovePlanner.plan(reloaded,CourseMovePlanner.select(2,activity,5),3,4,7).updated
        assertTrue(moved.entriesOn(3,4).single().isCustomActivity)
    }

    @Test fun legacyScheduleCatalogIsInferredAndChangesReachCalendarAndReminders() {
        val s = schedule(course("甲",weeks=setOf(1)))
        val legacy = ScheduleCodec.toJsonObject(s).apply { remove("courseCatalog") }
        val old = ScheduleCodec.fromJsonObject(legacy)
        assertEquals(s.courseCatalog,old.courseCatalog)
        val removed = CourseMovePlanner.delete(old,CourseMovePlanner.select(1,old.entries.single(),1))
        assertTrue(CalendarOccurrencePlanner.plan(removed).none())
        assertTrue(ReminderPlanner.classAlerts(removed,start.atTime(0,0),10).isEmpty())
        val added = CourseMovePlanner.addCourse(removed,1,1,3,2,old.courseCatalog.single())
        assertEquals(start.plusDays(1).atTime(10,20),CalendarOccurrencePlanner.plan(added).single().start)
        assertEquals(start.plusDays(1).atTime(10,10),ReminderPlanner.classAlerts(added,start.plusDays(1).atTime(0,0),10).single().fireAt)
    }
}
