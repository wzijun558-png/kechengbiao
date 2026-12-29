package com.coursetable.app.engine

import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.Schedule
import com.coursetable.app.model.courseDisplayName

/**
 * 调课采用“仅本次发生”语义。保留其他周的原始排课和选中周未选择的小节，
 * 将选中的 1 或 2 个连续小节独立成目标周的排课。
 */
object CourseMovePlanner {
    data class Selection(val week: Int, val entry: CourseEntry, val start: Int, val span: Int) {
        val end get() = start + span - 1
    }

    data class Plan(
        val updated: Schedule,
        val from: Selection,
        val target: Selection?,
        val toWeek: Int,
        val toDay: Int,
        val toStart: Int
    )

    class Conflict(message: String) : IllegalArgumentException(message)

    private data class Placed(val week: Int, val entry: CourseEntry)

    fun select(week: Int, entry: CourseEntry, tappedSlot: Int): Selection {
        require(week > 0 && entry.slotSpan > 0)
        if (tappedSlot !in entry.startSlot..entry.endSlot()) throw Conflict("请双击课程格内的小节。")
        val span = minOf(2, entry.slotSpan)
        val anchor = tappedSlot.coerceIn(entry.startSlot, entry.endSlot() - span + 1)
        return Selection(week, entry, anchor, span)
    }

    private fun validateSelection(s: Schedule, x: Selection) {
        if (x.week !in 1..s.weekCount || x.entry.day !in 0..6 ||
            x.start < x.entry.startSlot || x.end > x.entry.endSlot() || x.span !in 1..2)
            throw Conflict("所选小节已变化，请重新选择。")
        if (s.entries.count { it == x.entry } != 1 || !x.entry.activeOnWeek(x.week))
            throw Conflict("课程已变化或存在无法区分的重复记录，请重新选择。")
        if (x.entry.unparsedWeekTokens && x.entry.weekSet.isEmpty())
            throw Conflict("该课程周次无法确认，请先核对原课表。")
    }

    private fun describeWeeks(weeks: Set<Int>): String =
        weeks.sorted().joinToString("、") + "周"

    private fun onWeeks(e: CourseEntry, weeks: Set<Int>): CourseEntry =
        e.copy(weeksText = describeWeeks(weeks), weekSet = weeks, hasWeekAnnotation = true)

    private fun piece(e: CourseEntry, week: Int, day: Int, start: Int, span: Int): CourseEntry =
        onWeeks(e, setOf(week)).copy(day = day, startSlot = start, slotSpan = span)

    private fun overlap(a: CourseEntry, b: CourseEntry) =
        a.day == b.day && a.startSlot <= b.endSlot() && b.startSlot <= a.endSlot()

    fun plan(s: Schedule, source: Selection, toWeek: Int, toDay: Int, tappedSlot: Int,
             destinationEntry: CourseEntry? = null, maxSlot: Int = maxOf(10, s.maxUsedSlot())): Plan {
        validateSelection(s, source)
        if (toWeek !in 1..s.weekCount || toDay !in 0..6 || tappedSlot !in 1..maxSlot)
            throw Conflict("目标位置超出课表范围。")

        val target = destinationEntry?.let { entry ->
            if (entry.day != toDay) throw Conflict("目标课程不在该日。")
            select(toWeek, entry, tappedSlot).also { validateSelection(s, it) }
        }
        if (target != null && target.entry == source.entry && target.week == source.week)
            throw Conflict("不能把课程交换到同一个课程块，请选择其他位置。")

        val destStart = target?.start ?: tappedSlot
        if (source.week == toWeek && source.entry.day == toDay && source.start == destStart && target == null)
            throw Conflict("目标与原位置相同。")

        val selections = listOfNotNull(source, target)
        // 对同一个重复课程跨周交换时，一次性删除选中周，避免以已改变的对象继续匹配。
        val remaining = ArrayList<CourseEntry>()
        for (entry in s.entries) {
            val removed = selections.filter { it.entry == entry }
            if (removed.isEmpty()) { remaining.add(entry); continue }
            val known = if (entry.hasWeekAnnotation && entry.weekSet.isNotEmpty()) entry.weekSet
                else (1..s.weekCount).toSet()
            val otherWeeks = known - removed.map { it.week }.toSet()
            if (otherWeeks.isNotEmpty()) remaining.add(onWeeks(entry, otherWeeks))
            for ((week, ranges) in removed.groupBy { it.week }) {
                var cursor = entry.startSlot
                for (x in ranges.sortedBy { it.start }) {
                    if (x.start < cursor) throw Conflict("两个选择重叠，无法交换。")
                    if (cursor < x.start) remaining.add(piece(entry, week, entry.day, cursor, x.start - cursor))
                    cursor = x.end + 1
                }
                if (cursor <= entry.endSlot()) remaining.add(piece(entry, week, entry.day, cursor, entry.endSlot() - cursor + 1))
            }
        }
        val moved = mutableListOf(Placed(toWeek, piece(source.entry, toWeek, toDay, destStart, source.span)))
        if (target != null) moved.add(Placed(source.week,
            piece(target.entry, source.week, source.entry.day, source.start, target.span)))

        // 只检查新落点；不去修改原来就存在的其他冲突课程。
        for ((i, placed) in moved.withIndex()) {
            val e = placed.entry
            if (e.startSlot < 1 || e.endSlot() > maxSlot) throw Conflict("所选小节不足以放下课程。")
            val clashes = remaining.filter { it.activeOnWeek(placed.week) && overlap(it, e) }
            if (clashes.isNotEmpty()) throw Conflict("目标范围仍有课程：" +
                clashes.joinToString("、") { courseDisplayName(it) } + "。请选择清晰的空位或另一课程。")
            if (moved.take(i).any { it.week == placed.week && overlap(it.entry, e) })
                throw Conflict("交换后两门课互相重叠（课时长度不同），请换一个位置。")
        }
        remaining.addAll(moved.map { it.entry })
        // 不合并来源不同的记录，以免误把两个独立课次拼在一起；序列稳定有序。
        val updated = s.copy(entries = remaining.sortedWith(compareBy({ it.day }, { it.startSlot }, { it.name }, { it.weeksText })))
        return Plan(updated, source, target, toWeek, toDay, destStart)
    }
}
