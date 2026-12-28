package com.coursetable.app.engine

import com.coursetable.app.model.DEFAULT_TIME_PAIRS
import com.coursetable.app.model.ScheduleCodec
import com.coursetable.app.parser.GridScheduleParser
import com.coursetable.app.parser.SheetGrid
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class SmartImportTest {
    @Test fun academicTermDoesNotReuseDifferentSemester() {
        val fall = "2026-2027学年第1学期 示例课表"
        val spring = "2026-2027学年第2学期 示例课表"
        val start = LocalDate.of(2026, 8, 31)
        assertEquals(TermDates.Term(2026, 2), TermDates.termOf(spring))
        assertEquals(start, TermDates.suggest(fall, fall, start).monday)
        val next = TermDates.suggest(spring, fall, start)
        assertEquals(2027, next.monday.year)
        assertTrue(next.note.contains("估算"))
        assertEquals(LocalDate.of(2027, 3, 1), TermDates.mondayOf(LocalDate.of(2027, 3, 4)))
    }

    @Test fun mergedCellsAndCustomTimes() {
        val g = SheetGrid("合成测试")
        g.put(0, 0, "2026-2027学年第2学期")
        g.put(1, 0, "节次")
        listOf("星期一", "星期二", "星期三").forEachIndexed { i, d -> g.put(1, i+1, d) }
        g.put(2, 0, "1.0"); g.put(3, 0, "2")
        g.put(2, 1, "示例课\n教师甲【1-5(单),8周】\n教室甲")
        g.merged.add(intArrayOf(2,3,1,1))
        g.put(4,0,"备注")
        g.put(4,1,"1-2节 09:00-10:40")
        val s = GridScheduleParser.parseSheet(g, LocalDate.of(2027,3,1),18).schedule!!
        assertEquals(1, s.entries.size)
        assertEquals(2, s.entries.single().slotSpan)
        assertEquals(setOf(1,3,5,8), s.entries.single().weekSet)
        assertEquals("09:00-10:40", TimeText.timeRange(1,2,s.timePairs))
        assertEquals(s.timePairs, ScheduleCodec.fromJson(ScheduleCodec.toJson(s)).timePairs)
        assertTrue(TimeText.slotLabelAndRange(2,1,s.timePairs).second.contains("整组"))
        assertEquals("", TimeText.timeRange(9,12,DEFAULT_TIME_PAIRS))
    }

    @Test fun periodInputValidation() {
        assertEquals(1, TimeText.parsePairs("11-12节 20:00-21:20").size)
        assertTrue(TimeText.parsePairs("1-2节 25:01-27:00").isEmpty())
        assertTrue(TimeText.parsePairs("3-4节 14:00-13:00").isEmpty())
        assertTrue(TimeText.parsePairs("2-3节 10:00-11:00").isEmpty())
    }
}
