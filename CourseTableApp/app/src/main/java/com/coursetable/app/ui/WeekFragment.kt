package com.coursetable.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.EditText
import android.widget.LinearLayout
import android.text.InputFilter
import android.text.InputType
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
        grid.onEmptyDoubleTap = { date, slot -> openAdd(date, slot) }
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
        v.findViewById<View>(R.id.btnDeleteCourse).setOnClickListener { deleteSelection() }
        v.findViewById<View>(R.id.btnUndoMove).setOnClickListener {
            val act = activity as? MainActivity ?: return@setOnClickListener
            MaterialAlertDialogBuilder(requireContext()).setTitle("撤销上次调课？")
                .setMessage("恢复上一次移动、交换、删除或添加前的课表。")
                .setNegativeButton("取消", null)
                .setPositiveButton("撤销") { _, _ ->
                    if (act.undoScheduleEdit()) { selection = null; sourceSchedule = null; refreshData() }
                }.show()
        }
        refreshData()
        return v
    }

    private fun deleteSelection() {
        val act = activity as? MainActivity ?: return
        val s = sched ?: return
        val selected = selection ?: return
        val date = TermCalendar(s.week1Monday, s.weekCount).dateOf(selected.week, selected.entry.day)
        runCatching { CourseMovePlanner.delete(s, selected) }.onSuccess { updated ->
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("删除本次课时？")
                .setMessage(courseDisplayName(selected.entry) + "\n" + date +
                    " · 第" + selected.start + "-" + selected.end + "节\n仅删除选中的课时，其他周和未选课时保留。可撤销。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除") { _, _ ->
                    if (act.applyScheduleEdit(s, updated, date, date)) {
                        selection = null; sourceSchedule = null; refreshData()
                    }
                }.show()
        }.onFailure { showEditError(it) }
    }

    private fun showEditError(error: Throwable) =
        Toast.makeText(requireContext(), error.message ?: "无法修改课表", Toast.LENGTH_LONG).show()

    private fun openAdd(date: LocalDate, slot: Int) {
        val act = activity as? MainActivity ?: return
        val s = sched ?: return
        val week = cal?.weekOf(date) ?: return
        val day = TermCalendar.indexOfDay(date.dayOfWeek)
        val spans = CourseMovePlanner.availableSpans(s, week, day, slot)
        if (spans.isEmpty()) {
            Toast.makeText(requireContext(), "此处已有课程，请选择空白小节。", Toast.LENGTH_SHORT).show()
            return
        }
        selection = null
        sourceSchedule = null
        refreshData()

        fun chooseDuration(name: String, build: (Int) -> Schedule) {
            val labels = spans.map { span ->
                if (span == 1) "添加1课时（第${slot}节）" else "添加2课时（第${slot}-${slot + 1}节）"
            }
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(name + " · " + date)
                .setItems(labels.toTypedArray()) { _, index ->
                    runCatching { build(spans[index]) }.onSuccess { updated ->
                        if (act.applyScheduleEdit(s, updated, act.store.selectedDate, date)) refreshData()
                    }.onFailure { showEditError(it) }
                }
                .setNegativeButton("取消", null).show()
        }

        val options = if (s.courseCatalog.isEmpty()) arrayOf("自定义活动")
            else arrayOf("添加本学期课程", "自定义活动")
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("添加 · " + date + " 第" + slot + "节")
            .setItems(options) { _, which ->
                if (s.courseCatalog.isNotEmpty() && which == 0) {
                    val catalog = s.courseCatalog.sortedWith(compareBy({ it.name }, { it.teacher }, { it.room }))
                    val labels = catalog.map { course ->
                        listOf(course.name, course.teacher, course.room).filter { it.isNotBlank() }.joinToString(" · ")
                    }
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("选择本学期课程")
                        .setItems(labels.toTypedArray()) { _, i ->
                            val course = catalog[i]
                            chooseDuration(course.name) { span -> CourseMovePlanner.addCourse(s, week, day, slot, span, course) }
                        }
                        .setNegativeButton("取消", null).show()
                } else {
                    val context = requireContext()
                    val fields = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        val pad = (24 * resources.displayMetrics.density).toInt()
                        setPadding(pad, 0, pad, 0)
                    }
                    val name = EditText(context).apply {
                        hint = "活动名称（必填）"
                        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                        setSingleLine(true); filters = arrayOf(InputFilter.LengthFilter(80))
                    }
                    val place = EditText(context).apply {
                        hint = "地点（选填）"
                        inputType = InputType.TYPE_CLASS_TEXT
                        setSingleLine(true); filters = arrayOf(InputFilter.LengthFilter(80))
                    }
                    fields.addView(name); fields.addView(place)
                    val dialog = MaterialAlertDialogBuilder(context).setTitle("自定义活动")
                        .setView(fields).setNegativeButton("取消", null).setPositiveButton("下一步", null).show()
                    dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                        val title = name.text.toString().trim()
                        if (title.isEmpty()) { name.error = "请输入活动名称"; return@setOnClickListener }
                        val location = place.text.toString().trim()
                        dialog.dismiss()
                        chooseDuration(title) { span -> CourseMovePlanner.addActivity(s, week, day, slot, span, title, location) }
                    }
                }
            }.setNegativeButton("取消", null).show()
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
        v.findViewById<View>(R.id.btnDeleteCourse).visibility = if (selected == null) View.GONE else View.VISIBLE
        v.findViewById<View>(R.id.btnUndoMove).visibility = if (act.store.canUndoMove()) View.VISIBLE else View.GONE
        v.findViewById<TextView>(R.id.moveHint).text = if (selected == null)
            "双击课程可调课或删除；双击空白可添加"
        else "已选：" + courseDisplayName(selected.entry) + " · 第" + selected.week + "周第" + selected.start +
            "-" + selected.end + "节。点目标可移动/交换，或删除。"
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
