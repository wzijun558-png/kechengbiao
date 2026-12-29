package com.coursetable.app.engine

import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.Schedule
import java.time.LocalDateTime

/** 和周视图使用同一周次展开，确保调课同步不会残留旧周的事件。 */
object CalendarOccurrencePlanner {
    data class Event(val entry: CourseEntry, val start: LocalDateTime, val end: LocalDateTime)

    fun plan(schedule: Schedule): Sequence<Event> = sequence {
        val cal = TermCalendar(schedule.week1Monday, schedule.weekCount)
        for (week in 1..schedule.weekCount) for (day in 0..6) {
            val date = cal.dateOf(week, day)
            for (e in schedule.entriesOn(week, day)) {
                if (e.unparsedWeekTokens && e.weekSet.isEmpty()) continue
                if (TimeText.timeRange(e.startSlot, e.endSlot(), schedule.timePairs).isEmpty()) continue
                val start = TimeText.startMinutes(e.startSlot, schedule.timePairs) ?: continue
                val end = TimeText.endMinutes(e.endSlot(), schedule.timePairs) ?: continue
                if (end <= start) continue
                yield(Event(e, date.atTime(start / 60, start % 60), date.atTime(end / 60, end % 60)))
            }
        }
    }
}
