package com.coursetable.app.engine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** 学年学期能识别，但没有校历就不能确定实际开学日。推测日期只用于日期选择器。 */
object TermDates {
    data class Term(val year: Int, val semester: Int)
    data class Suggestion(val monday: LocalDate, val note: String, val needsConfirmation: Boolean = true)

    fun termOf(title: String): Term? {
        val m = Regex("(20[0-9]{2})\\s*[-—－至/]\\s*(20[0-9]{2})\\s*学年\\s*第?\\s*([12一二])\\s*学期").find(title) ?: return null
        val y = m.groupValues[1].toInt()
        if (m.groupValues[2].toInt() != y + 1) return null
        return Term(y, if (m.groupValues[3] in listOf("1", "一")) 1 else 2)
    }

    fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /**
     * 只读有明确语义的日期；考试、打印日期等一律不能当作开学日。
     * 日期必须恰好是周一。如果多个候选不一致，要求用户校对。
     */
    fun explicitStart(source: String): LocalDate? {
        val pattern = Regex("""(?:第\s*(?:1|一)\s*周\s*(?:的)?\s*(?:周一|星期一|起始(?:日期)?|开始(?:日期)?)|学期(?:起始|开始)(?:日期)?)\s*[:：为是]?\s*(20\d{2})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})(?:日)?""")
        val dates = pattern.findAll(source).mapNotNull { m ->
            runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
        }.distinct().toList()
        return dates.singleOrNull()?.takeIf { it.dayOfWeek == DayOfWeek.MONDAY }
    }

    /** 用户知道任意一日属于第几教学周时，直接反推出第 1 周周一。 */
    fun startFromKnownWeek(date: LocalDate, week: Int): LocalDate {
        require(week in 1..60)
        return mondayOf(date).minusWeeks((week - 1).toLong())
    }

    fun suggest(title: String, previousTitle: String?, previous: LocalDate, now: LocalDate = LocalDate.now(), sourceText: String = ""): Suggestion {
        val term = termOf(title)
        val sameTerm = term != null && previousTitle != null && term == termOf(previousTitle)
        val explicit = explicitStart(title + "\n" + sourceText)?.takeIf {
            term == null || it.year == if (term.semester == 1) term.year else term.year + 1
        }
        if (explicit != null) {
            if (sameTerm && explicit != mondayOf(previous)) return Suggestion(explicit, "文件日期和已保存起点不同，请核对")
            return Suggestion(explicit, "文件明确注明第 1 周周一，可直接导入或点击修改", false)
        }
        if (sameTerm)
            return Suggestion(mondayOf(previous), "同一学期：沿用已保存起点，可直接导入或点击修改", false)
        if (term != null) {
            // 2026 秋季已有用户确认的起点；其他学期仅给合理的选择器初值。
            if (term == Term(2026, 1)) return Suggestion(LocalDate.of(2026, 8, 31), "已知秋季学期起点，请核对")
            val anchor = if (term.semester == 1) LocalDate.of(term.year, 9, 1) else LocalDate.of(term.year + 1, 3, 1)
            return Suggestion(mondayOf(anchor), "根据学年学期估算，文件未提供开学日期，须核对校历")
        }
        return Suggestion(mondayOf(now), "未识别学期，须选择第 1 周周一")
    }
}
