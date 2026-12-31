package com.coursetable.app.engine

import com.coursetable.app.model.Schedule
import com.coursetable.app.model.courseDisplayName
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** A read-only expansion of the active timetable. Never include the companion's fictional classes. */
internal class DailyPlan(schedule: Schedule?) {
    data class Period(val start: LocalDateTime, val end: LocalDateTime, val title: String, val slots: Set<Int>,
                      val courseKey: String, val teacher: String)
    data class Snapshot(
        val now: LocalDateTime,
        val term: TermCalendar?,
        val uncertainToday: Boolean,
        val remainingSlots: Int,
        val finish: LocalDateTime?,
        val busyUntil: LocalDateTime?,
        val next: Period?,
        val nextUncertain: Boolean,
        val earlyEnd: LocalDateTime?,
        val survived: Int,
        val earlyDays: Int,
        val partial: Boolean
    ) {
        val mondayEarly get() = now.dayOfWeek == java.time.DayOfWeek.MONDAY && earlyEnd != null

        /** During class only report the NEXT break, never count time still spent in class. */
        fun freeTime(reserveMinutes: Int): Duration? {
            if (next == null || nextUncertain || uncertainToday) return null
            return Duration.between(busyUntil ?: now, next.start)
                .minusMinutes(reserveMinutes.coerceAtLeast(0).toLong()).coerceAtLeast(Duration.ZERO)
        }
    }

    internal val term = schedule?.let { TermCalendar(it.week1Monday, it.weekCount) }
    private val periods = mutableListOf<Period>()
    private val uncertain = sortedSetOf<LocalDate>()
    private val early = mutableMapOf<LocalDate, LocalDateTime>()
    internal val bellRanges: List<Pair<LocalTime, LocalTime>>
    internal fun confirmedPeriods(): List<Period> = periods.toList()
    internal fun uncertainDates(): Set<LocalDate> = uncertain.toSet()
    internal val scheduleLabel = schedule?.termLabel.orEmpty()

    init {
        // The import defines a clock range for each pair, never invent a mid-pair bell.
        // Split a long block at pair boundaries so lunch and passing periods stay free.
        val clock = DateTimeFormatter.ofPattern("H:mm", java.util.Locale.ROOT)
            .withResolverStyle(java.time.format.ResolverStyle.STRICT)
        val ranges = schedule?.timePairs.orEmpty().associate { pair ->
                pair.label to runCatching {
                    val start = LocalTime.parse(pair.start, clock)
                    val end = LocalTime.parse(pair.end, clock)
                    require(end > start)
                    start to end
                }.getOrNull()
        }
        bellRanges = ranges.values.filterNotNull().distinct().sortedBy { it.first }
        if (schedule != null && term != null) {
            for (entry in schedule.entries) {
                if (entry.day !in 0..6) continue
                val slots = (entry.startSlot..entry.endSlot()).groupBy { ((it - 1) / 2) * 2 + 1 }
                for (week in 1..schedule.weekCount) {
                    val date = term.dateOf(week, entry.day)
                    // A partially parsed week list cannot prove that its other weeks are free.
                    if (!entry.activeOnWeek(week)) {
                        if (entry.unparsedWeekTokens) uncertain.add(date)
                        continue
                    }
                    if (entry.unparsedWeekTokens && entry.weekSet.isEmpty()) {
                        uncertain.add(date)
                        continue
                    }
                    for ((first, group) in slots) {
                        val times = ranges["$first-${first + 1}节"]
                        if (times == null) {
                            uncertain.add(date)
                            continue
                        }
                        val start = date.atTime(times.first)
                        val end = date.atTime(times.second)
                        periods.add(Period(start, end, courseDisplayName(entry), group.toSet(),
                            Schedule.courseKey(entry.name, entry.teacher), entry.teacher.trim()))
                        if (start.hour == 8) early[date] = maxOf(early[date] ?: end, end)
                    }
                }
            }
            periods.sortBy { it.start }
        }
    }

    fun at(time: LocalDateTime): Snapshot {
        val now = time.withNano(0)
        val day = now.toLocalDate()
        val today = periods.filter { it.start.toLocalDate() == day }
        val remaining = today.filter { it.end > now }
        // Overlapping or touching courses must not manufacture a free interval.
        var until: LocalDateTime? = null
        for (period in remaining) {
            if (period.start > (until ?: now)) break
            until = maxOf(until ?: now, period.end)
        }
        val next = periods.firstOrNull { it.start > (until ?: now) }
        val unresolved = uncertain.any { it >= day && (next == null || it <= next.start.toLocalDate()) }
        return Snapshot(now, term, day in uncertain, remaining.flatMap { it.slots }.distinct().size,
            today.maxOfOrNull { it.end }, until, next, unresolved, early[day],
            early.values.count { it <= now }, early.size, uncertain.isNotEmpty())
    }
}

/** Local, repeatable for the whole calendar day, independent of timetable and personal data. */
internal object DailyFortune {
    data class Slip(val name: String, val wish: String, val lucky: String)
    private val draws = listOf(
        "大吉" to "今天翻开的那一页，恰好是老师要讲的那一页。",
        "小吉" to "去食堂时别急，最后一份糖醋里脊在等你。",
        "顺风" to "路口的绿灯和你的步速达成了默契。",
        "上上签" to "宜举手答题。今天连蒙带猜也有理有据。",
        "宜补眠" to "睡够二十分钟，醒来就能读懂刚才那行笔记。",
        "有口福" to "跟着平时最挑食的同学走，会有好事发生。",
        "稳稳当当" to "请相信昨天的自己，作业可能就在包的夹层里。",
        "灵感闪现" to "走神时记得拿笔，突然冒出来的点子值得写下来。",
        "小确幸" to "今天的插座旁边，可能刚好还有一个空位。",
        "宜散步" to "绕远一点，没准能遇到校园里最难约的那只猫。",
        "好运加餐" to "今天宜和朋友拼单，多分到一块炸鸡的机会很大。",
        "宜开工" to "先写标题。剩下的字看见有人带头，会跟上来的。",
        "柳暗花明" to "再验算一次，那个失踪的负号就快藏不住了。"
    )
    private val lucky = listOf("蓝墨水", "靠窗的座位", "热豆浆", "方格纸", "薄荷糖",
        "帆布包", "橘子", "自动铅笔", "一把晴雨伞", "保温杯", "一片落叶")

    fun forDay(date: LocalDate): Slip {
        val day = date.toEpochDay()
        val (name, wish) = draws[Math.floorMod(day * 5, draws.size.toLong()).toInt()]
        return Slip(name, wish, lucky[Math.floorMod(day * 7, lucky.size.toLong()).toInt()])
    }
}
