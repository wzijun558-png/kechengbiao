package com.coursetable.app.engine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** 学年学期能识别，但没有校历就不能确定实际开学日。推测日期只用于日期选择器。 */
object TermDates {
    data class Term(val year: Int, val semester: Int)
    data class Suggestion(val monday: LocalDate, val note: String)

    fun termOf(title: String): Term? {
        val m = Regex("(20[0-9]{2})\\s*[-—－至/]\\s*(20[0-9]{2})\\s*学年\\s*第?\\s*([12一二])\\s*学期").find(title) ?: return null
        val y = m.groupValues[1].toInt()
        if (m.groupValues[2].toInt() != y + 1) return null
        return Term(y, if (m.groupValues[3] in listOf("1", "一")) 1 else 2)
    }

    fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun suggest(title: String, previousTitle: String?, previous: LocalDate, now: LocalDate = LocalDate.now()): Suggestion {
        val term = termOf(title)
        if (term != null && previousTitle != null && term == termOf(previousTitle))
            return Suggestion(mondayOf(previous), "同一学期：沿用已保存起点，请核对")
        if (term != null) {
            // 2026 秋季已有用户确认的起点；其他学期仅给合理的选择器初值。
            if (term == Term(2026, 1)) return Suggestion(LocalDate.of(2026, 8, 31), "已知秋季学期起点，请核对")
            val anchor = if (term.semester == 1) LocalDate.of(term.year, 9, 1) else LocalDate.of(term.year + 1, 3, 1)
            return Suggestion(mondayOf(anchor), "根据学年学期估算，文件未提供开学日期，须核对校历")
        }
        return Suggestion(mondayOf(now), "未识别学期，须选择第 1 周周一")
    }
}
