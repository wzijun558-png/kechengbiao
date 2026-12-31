package com.coursetable.app.parser

import com.coursetable.app.model.ScheduleCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 用虚构样例(.xls 原生 BIFF8 / .xlsx / canonical JSON)验证解析链路。 */
class WorkbookParserTest {

    private val termStart = LocalDate.of(2027, 3, 1)

    private fun res(name: String): ByteArray =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)).use { it.readBytes() }

    private fun parseXls(): com.coursetable.app.model.Schedule {
        val wb = XlsReader.read(res("sample_original.xls"), "sample_original.xls")
        assertEquals("skb", wb.sheets.first().name)
        // 关键格子抽查（样例几何：首行为空，标题从第 2 行起）
        val g = wb.sheets.first()
        assertTrue(g.text(1, 0).contains("课表"))
        assertTrue(g.text(2, 1).contains("示例学生"))
        assertTrue(g.text(3, 0) == "节次")
        assertTrue(g.text(3, 1) == "星期一")
        assertEquals("1", g.text(4, 0))
        assertEquals("12", g.text(15, 0))
        assertTrue(g.text(4, 1).contains("星图绘制"))
        val sp = GridScheduleParser.parseWorkbook(wb, termStart, 18, null)
        return sp.schedule ?: error("parse failed: ${sp.note}")
    }

    @Test
    fun `xls synthetic file produces canonical schedule`() {
        val s = parseXls()
        assertEquals(18, s.weekCount)
        assertEquals(21, s.entries.size)
        assertTrue(s.entries.all { it.startSlot >= 1 })
        assertEquals(10, s.groupByCourse().size)
    }

    @Test
    fun `course distribution matches manual verification`() {
        val s = parseXls()
        // 虚构周一：合并单元格的首课、单双周交替课程。
        val mon = s.entriesOn(1, 0)
        assertEquals(2, mon.size)
        assertEquals("星图绘制", mon[0].name)
        assertEquals(1, mon[0].startSlot)
        assertEquals(2, mon[0].slotSpan)
        assertEquals("云端工坊", mon[1].name)
        assertEquals("古籍整理", s.entriesOn(2,0)[1].name)
        // 第14周的集中实践：两种长课时；与其他周的课叠在同一物理格。
        val tue14 = s.entriesOn(14,1).first { it.name == "观察实践" }
        assertEquals(3, tue14.startSlot)
        assertEquals(6, tue14.slotSpan)
        assertEquals(setOf(14),tue14.weekSet)
        val thu14 = s.entriesOn(14,3).first { it.name == "观察实践" }
        assertEquals(4,thu14.slotSpan)
        // 单小节补课与三小节补课。
        val tue16 = s.entriesOn(16,1).first { it.name == "星象实验" && it.startSlot == 10 }
        assertEquals(1,tue16.slotSpan)
        assertEquals("演示楼B203",tue16.room)
        val wed16 = s.entriesOn(16,2).first { it.name == "语言研习" }
        assertEquals(7,wed16.startSlot)
        assertEquals(3,wed16.slotSpan)
        // 间断周次、缺地点原样保留。
        val activity = s.entriesOn(3,0).first { it.name == "创意写作" }
        assertEquals(setOf(3,8,13),activity.weekSet)
        assertTrue(activity.room.isBlank())
        assertTrue(s.entriesOn(7,0).none { it.name == "星图绘制" })

    }

    @Test
    fun `xlsx twin parses identically`() {
        val wb = XlsxReader.read(res("sample_original.xlsx"), "sample_original.xlsx")
        val sp = GridScheduleParser.parseWorkbook(wb, termStart, 18, null)
        val s = sp.schedule ?: error("xlsx parse failed: ${sp.note}")
        assertEquals(21, s.entries.size)
        assertEquals(18, s.weekCount)
        // 与 xls 结果逐条一致性（排序后对比 key 序列）
        val a = parseXls()
        fun keyList(sch: com.coursetable.app.model.Schedule) = sch.entries.sortedWith(
            compareBy({ it.day }, { it.startSlot }, { it.endSlot() }, { it.name }, { it.teacher })
        ).map { "${it.day}|${it.startSlot}|${it.endSlot()}|${it.name}|${it.teacher}|${it.weekSet}" }
        assertEquals(keyList(a), keyList(s))
    }

    @Test
    fun `codec round trip`() {
        val s = parseXls()
        val json = ScheduleCodec.toJson(s)
        val back = ScheduleCodec.fromJson(json)
        assertEquals(s.entries.size, back.entries.size)
        assertEquals(s.week1Monday, back.week1Monday)
        assertEquals(s.termLabel, back.termLabel)
    }

    @Test
    fun `import engine rejects non xls xlsx`() {
        val thrown = try {
            ImportEngine.parse("{bad json}".toByteArray(), "x.json", termStart)
            null
        } catch (e: Exception) {
            e
        }
        assertTrue(thrown is ImportEngine.ImportException)
    }
}
