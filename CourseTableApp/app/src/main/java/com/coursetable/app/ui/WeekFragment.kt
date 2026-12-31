package com.coursetable.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.engine.TermCalendar
import com.coursetable.app.engine.CourseMovePlanner
import com.coursetable.app.model.courseDisplayName
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.widget.Toast
import com.coursetable.app.model.Schedule
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** 周课表视图：自绘天网格（星期/日期表头 + 课程块，已取消节次·时间显示）+ 周切换。 */
class WeekFragment : Fragment() {

    companion object {
        const val TAG = "week"
    }

    private var root: View? = null
    private var curWeek = 1
    private var sched: Schedule? = null
    private var cal: TermCalendar? = null
    private var selection: CourseMovePlanner.Selection? = null
    private var sourceSchedule: Schedule? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val v = inflater.inflate(R.layout.fragment_week, container, false)
        root = v
        v.findViewById<View>(R.id.btnImportNow).setOnClickListener {
            (activity as? MainActivity)?.openImport()
        }
        v.findViewById<View>(R.id.btnPrevWeek).setOnClickListener { moveWeek(-1) }
        v.findViewById<View>(R.id.btnNextWeek).setOnClickListener { moveWeek(1) }
        v.findViewById<View>(R.id.btnGoToday).setOnClickListener {
            val act = activity as? MainActivity ?: return@setOnClickListener
            act.store.selectedDate = LocalDate.now()
            refreshData()
        }
        val grid = v.findViewById<WeekGridView>(R.id.weekGrid)
        grid.onDayClick = { date -> (activity as? MainActivity)?.openDay(date) }
        grid.onCourseClick = { date, _ -> (activity as? MainActivity)?.openDay(date) }
        grid.onCourseDoubleTap = { date, course, slot ->
            val s = sched
            val week = cal?.weekOf(date)
            if (s != null && week != null) {
                runCatching { CourseMovePlanner.select(week, course, slot) }
                    .onSuccess {
                        selection = it
                        sourceSchedule = s
                        refreshData()
                    }
                    .onFailure { Toast.makeText(requireContext(), it.message ?: "无法选中课程", Toast.LENGTH_SHORT).show() }
            }
        }
        grid.onSlotClick = { date, slot, course ->
            val selected = selection
            if (selected == null) false
            else {
                val act = activity as? MainActivity
                val s = sched
                val week = cal?.weekOf(date)
                if (act != null && s != null && week != null) {
                    runCatching { CourseMovePlanner.plan(s, selected, week,
                        TermCalendar.indexOfDay(date.dayOfWeek), slot, course) }
                        .onSuccess { plan ->
                            val oldDate = TermCalendar(s.week1Monday, s.weekCount).dateOf(selected.week, selected.entry.day)
                            val targetDate = date
                            val fromText = courseDisplayName(selected.entry) + " · " + oldDate + " 第" + selected.start + "-" + selected.end + "节"
                            val toText = targetDate.toString() + " 第" + plan.toStart + "-" + (plan.toStart + selected.span - 1) + "节"
                            val swapText = plan.target?.let { "\n交换：" + courseDisplayName(it.entry) + "（" + it.span + "课时）回到原位置" }.orEmpty()
                            MaterialAlertDialogBuilder(requireContext())
                                .setTitle(if (plan.target == null) "确认移动本次课程" else "确认交换本次课程")
                                .setMessage(fromText + "\n→ " + toText + swapText + "\n\n只修改本次选中的课时，其他周和未选小节保留。")
                                .setNegativeButton("继续选择", null)
                                .setPositiveButton("确认") { _, _ ->
                                    if (act.applyScheduleEdit(s, plan.updated, oldDate, targetDate)) {
                                        selection = null
                                        sourceSchedule = null
                                        refreshData()
                                    }
                                }.show()
                        }
                        .onFailure { Toast.makeText(requireContext(), it.message ?: "目标不可用", Toast.LENGTH_LONG).show() }
                }
                true
            }
        }
        v.findViewById<View>(R.id.btnCancelMove).setOnClickListener {
            selection = null
            sourceSchedule = null
            refreshData()
        }
        v.findViewById<View>(R.id.btnUndoMove).setOnClickListener {
            val act = activity as? MainActivity ?: return@setOnClickListener
            MaterialAlertDialogBuilder(requireContext()).setTitle("撤销上次调课？")
                .setMessage("恢复上一次移动或交换前的课表。")
                .setNegativeButton("取消", null)
                .setPositiveButton("撤销") { _, _ ->
                    if (act.undoScheduleEdit()) { selection = null; sourceSchedule = null; refreshData() }
                }.show()
        }
        refreshData()
        return v
    }

    override fun onResume() {
        super.onResume()
        refreshData()
    }

    private fun moveWeek(delta: Int) {
        val act = activity as? MainActivity ?: return
        val c = cal ?: act.currentCalendar()
        val newWeek = (curWeek + delta).coerceIn(1, c.weekCount)
        if (newWeek == curWeek) return
        curWeek = newWeek
        act.store.selectedDate = c.mondayOf(newWeek)
        refreshData()
    }

    fun refreshData() {
        val v = root ?: return
        val act = activity as? MainActivity ?: return
        sched = act.currentSchedule()
        val content = v.findViewById<View>(R.id.contentRoot)
        val empty = v.findViewById<View>(R.id.emptyState)
        val grid = v.findViewById<WeekGridView>(R.id.weekGrid)
        val schedule = sched
        if (sourceSchedule != null && sourceSchedule != schedule) {
            selection = null
            sourceSchedule = null
        }
        if (schedule == null) {
            grid.onNestClick = null
            grid.configure(null, LocalDate.now(), 1, LocalDate.now(), null, false, false)
            content.visibility = View.GONE
            empty.visibility = View.VISIBLE
            return
        }
        content.visibility = View.VISIBLE
        empty.visibility = View.GONE
        val selected = selection
        v.findViewById<View>(R.id.btnCancelMove).visibility = if (selected == null) View.GONE else View.VISIBLE
        v.findViewById<View>(R.id.btnUndoMove).visibility = if (act.store.canUndoMove()) View.VISIBLE else View.GONE
        v.findViewById<TextView>(R.id.moveHint).text = if (selected == null)
            "双击课程可调课（每次最多两课时）"
        else "已选：" + courseDisplayName(selected.entry) + " · 第" + selected.week + "周第" + selected.start +
            "-" + selected.end + "节。点目标位置，可翻周。"
        grid.showMoveSelection(selected)

        val calendar = TermCalendar(schedule.week1Monday, schedule.weekCount)
        cal = calendar
        val sel = act.store.selectedDate
        curWeek = calendar.weekOf(sel)
            ?: if (sel.isBefore(schedule.week1Monday)) 1 else calendar.weekCount
        val weekStart = calendar.mondayOf(curWeek)

        v.findViewById<TextView>(R.id.weekTitle).text = getString(R.string.week_of_term, curWeek)
        val fmt = DateTimeFormatter.ofPattern("M月d日")
        val info = v.findViewById<TextView>(R.id.termInfo)
        val rangeText = "${weekStart.format(fmt)} - ${weekStart.plusDays(6).format(fmt)}"
        info.text = buildString {
            if (schedule.termLabel.isNotEmpty()) append(schedule.termLabel).append(" · ")
            append(rangeText)
            // Personal details remain available in Settings and All Courses.
        }

        grid.configure(
            schedule = schedule,
            weekStart = weekStart,
            week = curWeek,
            today = LocalDate.now(),
            selectedDate = sel,
            showWeekend = act.store.showWeekend || selection != null,
            weekendHasCourses = schedule.hasWeekendEntries(),
            nestLook = JilongLook.active(act.store)
        )
        grid.onNestClick = if (grid.visibleNest == null) null else {
            { DailySheet.open(act, agenda = true) }
        }
    }
}
