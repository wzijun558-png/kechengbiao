package com.coursetable.app.engine

import com.coursetable.app.model.CourseEntry
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Decorative only. Positions are re-derived from the visible grid after every edit or week change. */
internal data class JilongNest(val day: Int, val first: Int, val available: Int) {
    enum class Kind(val label: String) { READ("看书"), NAP("补觉"), LIBRARY("图书馆") }
    val kind = when {
        available >= 4 -> Kind.LIBRARY
        available >= 2 -> Kind.NAP
        else -> Kind.READ
    }
    // Leave the rest of a large gap available for ordinary day navigation.
    val height = minOf(available, 2)

    companion object {
        fun choose(days: List<Int>, entries: Map<Int, List<CourseEntry>>, lanes: Int,
                   weekStart: LocalDate, today: LocalDate): JilongNest? {
            val gaps = mutableListOf<JilongNest>()
            for (day in days) {
                val courses = entries[day].orEmpty()
                var first = 1
                for (slot in 1..lanes + 1) {
                    if (slot > lanes || courses.any { slot in it.startSlot..it.endSlot() }) {
                        if (slot > first) gaps.add(JilongNest(day, first, slot - first))
                        first = slot + 1
                    }
                }
            }
            // Stable within a day. Prefer positions visible before scrolling on a phone.
            val pool = gaps.filter { it.first <= 4 }.ifEmpty { gaps }
            if (pool.isEmpty()) return null
            val seed = today.toEpochDay() + weekStart.toEpochDay() / 7
            return pool[Math.floorMod(seed, pool.size.toLong()).toInt()]
        }
    }
}

/** These entries belong to the character, never to Schedule, reminders or calendar sync. */
internal object JilongDay {
    data class Lesson(val start: LocalTime, val title: String)
    fun lessons(date: LocalDate): List<Lesson> {
        val rotation = Math.floorMod(date.toEpochDay(), 3L).toInt()
        val morning = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "人类为什么要发明早八"
            DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> "自然醒与回笼觉实验"
            else -> "人类行为观察学"
        }
        return listOf(
            Lesson(LocalTime.of(8, 0), morning),
            Lesson(LocalTime.of(10, 0), listOf("古代禁咒与图书馆消防", "古籍修复与茶渍去除", "龙须笔的正确保养")[rotation]),
            Lesson(LocalTime.of(14, 0), listOf("翡翠鉴赏与归还练习", "星图测绘与迷路自救", "腾云驾雾与停车礼仪")[rotation]),
            Lesson(LocalTime.of(16, 0), "龙尾护理基础"),
            Lesson(LocalTime.of(19, 0), "如何有效监督老大"),
            Lesson(LocalTime.of(21, 0), "摸鱼实践"),
            Lesson(LocalTime.of(23, 0), "反思今天为何如此忙碌")
        )
    }

    fun mondayLine(snapshot: DailyPlan.Snapshot): String? {
        val end = snapshot.earlyEnd ?: return null
        if (!snapshot.mondayEarly) return null
        return if (snapshot.now < end)
            "周一受难日 · 老大，能把周一挪到周二吗？"
        else "周一受难日 · 早八已熬过，申请补觉。"
    }
}
