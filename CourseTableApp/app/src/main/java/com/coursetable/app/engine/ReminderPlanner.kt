package com.coursetable.app.engine

import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.Schedule
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 透明、可重复测试的提醒规划。Android 层只负责注册闹钟、通知与权限检查。 */
object ReminderPlanner {
    data class ClassAlert(val course: CourseEntry, val date: LocalDate, val fireAt: LocalDateTime)

    fun nextDaily(now: LocalDateTime, time: LocalTime): LocalDateTime {
        val today = now.toLocalDate().atTime(time)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    fun classAlerts(schedule: Schedule, now: LocalDateTime, leadMinutes: Int, days: Int = 7): List<ClassAlert> {
        require(leadMinutes in 0..120 && days in 1..30)
        val calendar = TermCalendar(schedule.week1Monday, schedule.weekCount)
        return (0 until days).flatMap { offset ->
            val date = now.toLocalDate().plusDays(offset.toLong())
            val week = calendar.weekOf(date) ?: return@flatMap emptyList()
            val day = TermCalendar.indexOfDay(date.dayOfWeek)
            schedule.entriesOn(week, day).mapNotNull { course ->
                // 周次完全不明的课程不自动设置铃声，避免臆测。
                if (course.unparsedWeekTokens && course.weekSet.isEmpty()) return@mapNotNull null
                if (TimeText.timeRange(course.startSlot, course.endSlot(), schedule.timePairs).isEmpty()) return@mapNotNull null
                val min = TimeText.startMinutes(course.startSlot, schedule.timePairs) ?: return@mapNotNull null
                val fire = date.atTime(min / 60, min % 60).minusMinutes(leadMinutes.toLong())
                if (fire.isAfter(now)) ClassAlert(course, date, fire) else null
            }
        }.sortedBy { it.fireAt }
    }

    /** 同一时刻的多门课合成一条提醒，避免重新排程时相互取消。 */
    fun groupedAlerts(schedule: Schedule, now: LocalDateTime, leadMinutes: Int): List<List<ClassAlert>> =
        classAlerts(schedule, now, leadMinutes).groupBy { it.fireAt }.values.toList()
}
