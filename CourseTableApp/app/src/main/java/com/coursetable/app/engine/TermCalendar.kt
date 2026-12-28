package com.coursetable.app.engine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** 学期日历：把"学期第 N 周、星期几"与具体日期互转。第 1 周周一起算，共 weekCount 周。 */
class TermCalendar(val week1Monday: LocalDate, val weekCount: Int) {

    init {
        require(weekCount > 0)
    }

    /** 该周的周一日期。 */
    fun mondayOf(week: Int): LocalDate = week1Monday.plusDays((week - 1L) * 7L)

    /** 某周某天(0=周一..6=周日)的日期。 */
    fun dateOf(week: Int, dayOfWeekIndex: Int): LocalDate = mondayOf(week).plusDays(dayOfWeekIndex.toLong())

    /** 日期所在周次(1..weekCount)，不在学期内返回 null。 */
    fun weekOf(date: LocalDate): Int? {
        val days = java.time.temporal.ChronoUnit.DAYS.between(week1Monday, date)
        if (days < 0) return null
        val w = (days / 7).toInt() + 1
        return if (w in 1..weekCount) w else null
    }

    fun isInTerm(date: LocalDate): Boolean = weekOf(date) != null

    /** 学期最后一天(最后一周周日)。 */
    fun lastDay(): LocalDate = dateOf(weekCount, 6)

    /** 覆盖学期的首/末自然月（用于月视图分页）。 */
    fun monthStart(): YearMonth = YearMonth.from(week1Monday)
    fun monthEnd(): YearMonth = YearMonth.from(lastDay())

    companion object {
        fun indexOfDay(d: DayOfWeek): Int = (d.value + 6) % 7 // Mon=0
    }
}

/** 常用时间工具。 */
object TimeText {
    fun slotLabelAndRange(startSlot: Int, slotSpan: Int, pairs: List<com.coursetable.app.model.TimePair> = com.coursetable.app.model.DEFAULT_TIME_PAIRS): Pair<String, String> {
        val end = startSlot + slotSpan - 1
        val label = if (slotSpan == 1) "第${startSlot}节" else "第${startSlot}-${end}节"
        val range = timeRange(startSlot, end, pairs)
        return label to (if (range.isNotEmpty() && (startSlot % 2 == 0 || end % 2 == 1)) "$range（整组时段）" else range)
    }

    private fun pair(slot: Int, pairs: List<com.coursetable.app.model.TimePair>): com.coursetable.app.model.TimePair? {
        if (slot < 1) return null
        val start = (slot - 1) / 2 * 2 + 1
        return pairs.firstOrNull { it.label == "$start-${start + 1}节" }
    }

    fun timeRange(startSlot: Int, endSlot: Int, pairs: List<com.coursetable.app.model.TimePair> = com.coursetable.app.model.DEFAULT_TIME_PAIRS): String {
        if (endSlot < startSlot || (startSlot..endSlot).any { pair(it, pairs) == null }) return ""
        val a = pair(startSlot, pairs) ?: return ""
        val b = pair(endSlot, pairs) ?: return ""
        return a.start + "-" + b.end
    }

    fun startMinutes(slot: Int, pairs: List<com.coursetable.app.model.TimePair> = com.coursetable.app.model.DEFAULT_TIME_PAIRS): Int? =
        pair(slot, pairs)?.start?.let { toMinutes(it) }

    fun endMinutes(slot: Int, pairs: List<com.coursetable.app.model.TimePair> = com.coursetable.app.model.DEFAULT_TIME_PAIRS): Int? =
        pair(slot, pairs)?.end?.let { toMinutes(it) }

    fun toMinutes(hhmm: String): Int {
        val p = hhmm.split(":")
        return p[0].toInt() * 60 + p[1].toInt()
    }

    /** 只识别明确写出的成对节次与24小时制时间；不臆测未注明的节次。 */
    fun parsePairs(text: String): List<com.coursetable.app.model.TimePair> {
        val rx = Regex("(?:第)?([0-9]{1,2})\\s*[-–—－至]\\s*([0-9]{1,2})\\s*节?\\s*[:：]?\\s*([0-9]{1,2}[:：][0-9]{2})\\s*[-–—－至~～]\\s*([0-9]{1,2}[:：][0-9]{2})")
        return rx.findAll(text).mapNotNull { m ->
            val first = m.groupValues[1].toInt()
            val last = m.groupValues[2].toInt()
            val a = m.groupValues[3].replace('：', ':')
            val b = m.groupValues[4].replace('：', ':')
            if (first % 2 != 1 || last != first + 1 || first > 59 || !validTime(a) || !validTime(b) || toMinutes(b) <= toMinutes(a)) null
            else com.coursetable.app.model.TimePair("$first-${last}节", a, b, "$a-$b")
        }.distinctBy { it.label }.toList()
    }

    private fun validTime(t: String): Boolean {
        val p = t.split(":")
        return p.size == 2 && (p[0].toIntOrNull() ?: -1) in 0..23 && (p[1].toIntOrNull() ?: -1) in 0..59
    }

    fun displayPairs(pairs: List<com.coursetable.app.model.TimePair>): String =
        pairs.joinToString("\n") { "${it.label}  ${it.start}-${it.end}" }
}
