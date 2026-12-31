package com.coursetable.app.engine

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Read-only statistics over the same real occurrences as the live countdown.
 * No attendance, location, network, real-world activity tracking or companion lessons. */
internal class MoyuStats(private val plan: DailyPlan) {
    data class Span(val start: LocalDateTime, val end: LocalDateTime) {
        val minutes: Long get() = Duration.between(start, end).toMinutes()
        fun elapsed(now: LocalDateTime): Long =
            Duration.between(start, minOf(end, maxOf(start, now))).toMinutes()
    }
    data class Semester(val percent: Int, val elapsedDays: Long, val totalDays: Long)
    data class CourseTime(val name: String, val teacher: String, val total: Long, val elapsed: Long)
    data class Day(val date: LocalDate, val minutes: Long, val elapsed: Long, val slots: Int,
                   val early: Boolean, val late: Boolean, val consecutive: Int,
                   val full: Boolean, val partial: Boolean, val free: List<Span>) {
        // A deliberately playful, transparent 0–100 score; not a health or attendance metric.
        val score: Int? get() = if (partial) null else
            ((if (minutes > 0) minOf(60, maxOf(1, (minutes / 8).toInt())) else 0) + (if (early) 15 else 0) +
                (if (late) 10 else 0) + (if (consecutive >= 3) 10 else if (consecutive == 2) 5 else 0) +
                (if (full) 5 else 0)).coerceAtMost(100)
    }
    data class Gap(val span: Span, val usableMinutes: Long, val allDay: Boolean)
    data class Week(val number: Int, val monday: LocalDate, val days: List<Day>,
                    val classMinutes: Long, val elapsedMinutes: Long, val freeMinutes: Long,
                    val partial: Boolean, val golden: Gap?, val lastEnd: LocalDateTime?) {
        fun victorious(now: LocalDateTime): Boolean = !partial && lastEnd != null &&
            now >= lastEnd && now.toLocalDate() in monday..monday.plusDays(6)
    }

    private val term = plan.term
    private val periods = plan.confirmedPeriods()
    private val byDay = periods.groupBy { it.start.toLocalDate() }
    private val uncertain = plan.uncertainDates()
    private val bells = plan.bellRanges
    private val firstBell = bells.minOfOrNull { it.first }
    private val lastBell = bells.maxOfOrNull { it.second }

    fun semester(now: LocalDateTime): Semester? {
        val t = term ?: return null
        val start = t.week1Monday.atStartOfDay()
        val end = t.lastDay().plusDays(1).atStartOfDay()
        val total = ChronoUnit.DAYS.between(t.week1Monday, t.lastDay().plusDays(1))
        val elapsed = Duration.between(start, minOf(end, maxOf(start, now))).toMinutes()
        return Semester((elapsed * 100 / (total * 1440)).toInt(), elapsed / 1440, total)
    }

    fun rank(now: LocalDateTime): List<CourseTime> = periods.groupBy { it.courseKey }.values.map { group ->
        val spans = merge(group.map { Span(it.start, it.end) })
        CourseTime(group.first().title, group.first().teacher, spans.sumOf { it.minutes },
            spans.sumOf { it.elapsed(now) })
    }.sortedWith(compareByDescending<CourseTime> { it.total }.thenBy { it.name }.thenBy { it.teacher })

    val hasUnconfirmed: Boolean get() = uncertain.isNotEmpty()
    val weekCount: Int get() = term?.weekCount ?: 0

    fun defaultWeek(date: LocalDate): Int? = term?.let {
        it.weekOf(date) ?: if (date < it.week1Monday) 1 else it.weekCount
    }

    fun day(date: LocalDate, now: LocalDateTime): Day? {
        if (term?.isInTerm(date) != true) return null
        val items = byDay[date].orEmpty()
        val busy = merge(items.map { Span(it.start, it.end) })
        val partial = date in uncertain || bells.isEmpty()
        val dayBells = bells.map { Span(date.atTime(it.first), date.atTime(it.second)) }
        val occupiedBells = dayBells.filter { bell -> busy.any { it.start < bell.end && it.end > bell.start } }
        var streak = 0
        var longest = 0
        var previous: Span? = null
        for (bell in dayBells) {
            if (bell !in occupiedBells) {
                streak = 0
                previous = null
                continue
            }
            streak = if (previous != null && Duration.between(previous.end, bell.start).toMinutes() <= 30) streak + 1 else 1
            longest = maxOf(longest, streak)
            previous = bell
        }
        // Only the configured daytime school window. Never treat overnight time as an empty lesson.
        val free = mutableListOf<Span>()
        val start = firstBell?.let { date.atTime(it) }
        val end = lastBell?.let { date.atTime(it) }
        if (!partial && start != null && end != null) {
            var cursor: LocalDateTime = requireNotNull(start)
            for (span in busy) {
                if (span.start > cursor) free += Span(cursor, minOf(span.start, end))
                cursor = maxOf(cursor, span.end)
            }
            if (cursor < end) free += Span(cursor, end)
        }
        return Day(date, busy.sumOf { it.minutes }, busy.sumOf { it.elapsed(now) },
            items.flatMap { it.slots }.distinct().size, items.any { it.start.hour == 8 },
            items.any { it.end.toLocalTime() > java.time.LocalTime.of(18, 0) },
            longest, dayBells.isNotEmpty() && occupiedBells.size == dayBells.size,
            partial, free.filter { it.minutes > 0 })
    }

    fun week(number: Int, now: LocalDateTime, reserveMinutes: Int): Week? {
        val t = term ?: return null
        if (number !in 1..t.weekCount) return null
        val monday = t.mondayOf(number)
        val days = (0..6).map { day(monday.plusDays(it.toLong()), now)!! }
        // Weekends count toward free-time totals only if they actually have scheduled/uncertain classes.
        // Otherwise a routine weekend would always win the 'golden free period' competition.
        val schoolDays = days.filter { it.date.dayOfWeek.value <= DayOfWeek.FRIDAY.value ||
            it.minutes > 0 || it.partial }
        val partial = days.any { it.partial }
        val gaps = schoolDays.flatMap { d -> d.free.map { gap ->
            val needsTravel = byDay[d.date].orEmpty().any { it.start == gap.end }
            Gap(gap, (gap.minutes - if (needsTravel) reserveMinutes.coerceAtLeast(0) else 0).coerceAtLeast(0),
                d.minutes == 0L)
        } }
        val lastEnd = (0..6).flatMap { byDay[monday.plusDays(it.toLong())].orEmpty() }.maxOfOrNull { it.end }
        return Week(number, monday, days, days.sumOf { it.minutes }, days.sumOf { it.elapsed },
            schoolDays.sumOf { it.free.sumOf { gap -> gap.minutes } }, partial,
            gaps.filter { it.usableMinutes > 0 }.maxByOrNull { it.usableMinutes }, lastEnd)
    }

    private fun merge(input: List<Span>): List<Span> {
        val result = mutableListOf<Span>()
        for (span in input.sortedBy { it.start }) {
            val last = result.lastOrNull()
            if (last == null || span.start > last.end) result += span
            else result[result.lastIndex] = Span(last.start, maxOf(last.end, span.end))
        }
        return result
    }
}
