package com.coursetable.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.isVisible
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.DailyFortune
import com.coursetable.app.engine.DailyPlan
import com.coursetable.app.engine.JilongDay
import com.coursetable.app.model.WEEKDAY_SHORT
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.color.MaterialColors
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The panel follows the phone clock, not the date the user browsed on the week grid. */
class DailySheet : BottomSheetDialogFragment() {
    companion object {
        private const val TAG = "daily_sheet"
        private const val AGENDA = "show_agenda"
        private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        private val dateLabel = DateTimeFormatter.ofPattern("M月d日", Locale.ROOT)

        fun open(activity: MainActivity, agenda: Boolean = false) {
            if (agenda && JilongLook.active(activity.store) == null) return
            val fm = activity.supportFragmentManager
            if (fm.isStateSaved || fm.findFragmentByTag(TAG) != null) return
            DailySheet().apply {
                arguments = Bundle().apply { putBoolean(AGENDA, agenda) }
            }.showNow(fm, TAG)
        }
    }

    private val store: Store get() = (requireActivity() as MainActivity).store
    private lateinit var plan: DailyPlan
    private var moyuPanel: MoyuPanel? = null
    private var expanded = false
    private data class AgendaKey(val date: LocalDate, val hour: Int, val look: JilongLook, val line: String?)
    private var agendaKey: AgendaKey? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, saved: Bundle?): View =
        inflater.inflate(R.layout.sheet_daily, container, false)

    override fun onViewCreated(view: View, saved: Bundle?) {
        expanded = (saved ?: arguments)?.getBoolean(AGENDA) == true
        moyuPanel = MoyuPanel(view, store, saved)
        view.findViewById<View>(R.id.dailyClose).setOnClickListener { dismiss() }
        view.findViewById<SeekBar>(R.id.dailyTravel).apply {
            progress = store.travelMinutes / 5
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    store.travelMinutes = value * 5
                    renderAt(LocalDateTime.now())
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(AGENDA, expanded)
        moyuPanel?.save(outState)
        super.onSaveInstanceState(outState)
    }

    private val tick = object : Runnable {
        override fun run() {
            val root = view ?: return
            if (!isResumed) return
            renderAt(LocalDateTime.now())
            root.postDelayed(this, 1000L - System.currentTimeMillis() % 1000L)
        }
    }

    override fun onResume() {
        super.onResume()
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
        }
        plan = DailyPlan(store.schedule())
        moyuPanel?.replacePlan(plan)
        agendaKey = null
        tick.run()
    }

    override fun onPause() {
        view?.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroyView() {
        moyuPanel = null
        super.onDestroyView()
    }

    private fun View.put(id: Int, value: String) {
        val textView = findViewById<TextView>(id)
        if (textView.text.toString() != value) textView.text = value
    }

    private fun duration(value: Duration): String {
        val seconds = value.seconds.coerceAtLeast(0)
        val days = seconds / 86400
        val prefix = if (days == 0L) "" else "$days 天 "
        return prefix + String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600 % 24,
            seconds / 60 % 60, seconds % 60)
    }

    internal fun renderAt(time: LocalDateTime) {
        val root = view ?: return
        val s = plan.at(time)
        val day = s.now.toLocalDate()
        root.put(R.id.dailyDate, day.format(dateLabel) + "  " + WEEKDAY_SHORT[day.dayOfWeek.value - 1])
        renderCountdown(root, s)
        renderBreak(root, s)
        root.put(R.id.dailyEarly, if (s.term == null) "—" else "${s.survived} / ${s.earlyDays} 天")
        root.findViewById<ProgressBar>(R.id.dailyEarlyBar).apply {
            isVisible = s.earlyDays > 0
            max = s.earlyDays.coerceAtLeast(1)
            progress = s.survived
        }
        val earlyText = when {
            s.term == null -> "导入后统计本学期的早八"
            s.partial && s.earlyDays == 0 -> "暂未找到时间明确的早八"
            s.earlyDays == 0 -> "没有排到早八，闹钟可以松口气了。"
            s.survived == s.earlyDays -> "本学期的早八，全部熬过去了！"
            else -> "已熬过 ${s.survived} 天，还有 ${s.earlyDays - s.survived} 天"
        }
        root.put(R.id.dailyEarlySummary, earlyText + when {
            s.term == null -> ""
            s.partial -> "\n仅统计已确认的 8 点时段，按天计"
            else -> "\n08:00–08:59 开课，按天计，结束后计入"
        })
        val slip = DailyFortune.forDay(day)
        root.put(R.id.dailyFortune, slip.name)
        root.put(R.id.dailyWish, slip.wish)
        root.put(R.id.dailyLucky, "幸运物 · ${slip.lucky}    仅供娱乐")
        root.findViewById<View>(R.id.dailyNote).isVisible = s.term != null
        renderCompanion(root.findViewById(R.id.dailyCompanion), s)
        moyuPanel?.render(s.now)
    }

    private fun renderCountdown(root: View, s: DailyPlan.Snapshot) {
        val term = s.term
        val day = s.now.toLocalDate()
        val end = s.finish
        val (title, text) = when {
            term == null -> "等待课表" to "导入课表后就能看到放学倒计时"
            day < term.week1Monday -> "还没开学" to "${term.week1Monday.format(dateLabel)} 开学"
            day > term.lastDay() -> "学期已结束" to "本学期的课已经全部结束"
            s.uncertainToday -> "时间待确认" to "今天有课程缺少明确的周次或时间"
            end == null -> "今天没课" to "一整天都归你了。"
            end <= s.now -> "今日已解放" to "最后一节课已于 ${end.format(clock)} 结束"
            else -> duration(Duration.between(s.now, end)) to
                "还剩 ${s.remainingSlots} 节 · ${end.format(clock)} 放学" +
                (s.busyUntil?.let { "\n距下课 " + duration(Duration.between(s.now, it)) } ?: "")
        }
        root.put(R.id.dailyCountdown, title)
        root.put(R.id.dailyRemaining, text)
        val untilBreak = term?.takeIf { it.isInTerm(day) }?.let {
            val days = ChronoUnit.DAYS.between(day, it.lastDay().plusDays(1))
            "距放假约 $days 天 · 按第 ${it.weekCount} 周结束估算"
        }
        root.findViewById<View>(R.id.dailyTerm).isVisible = untilBreak != null
        root.put(R.id.dailyTerm, untilBreak.orEmpty())
    }

    private fun renderBreak(root: View, s: DailyPlan.Snapshot) {
        val travel = store.travelMinutes
        root.put(R.id.dailyTravelLabel, "赶路预留 $travel 分钟")
        val next = s.next
        val free = s.freeTime(travel)
        val busy = s.busyUntil != null
        val (estimate, detail) = when {
            s.term == null -> "还没有课表" to "导入后计算下一次上课前的空闲时间"
            s.nextUncertain -> "下一节时间待确认" to "请先核对课表的周次和时段"
            free == null || next == null -> (if (busy) "下课就自由了" else "自由时间") to "本学期没有后续课程"
            else -> {
                val nextDate = next.start.toLocalDate()
                val prefix = when (nextDate) {
                    s.now.toLocalDate() -> ""
                    s.now.toLocalDate().plusDays(1) -> "明天 "
                    else -> nextDate.format(dateLabel) + " "
                }
                val label = when {
                    free.isZero && busy -> "下课就该出发了"
                    free.isZero -> "该出发了"
                    busy -> "下课后能摸 " + duration(free)
                    else -> "还能摸 " + duration(free)
                }
                label to "下一节 · $prefix${next.start.format(clock)}  ${next.title}"
            }
        }
        root.put(R.id.dailyBreak, estimate)
        root.put(R.id.dailyNext, detail)
        root.findViewById<View>(R.id.dailyTravelRow).isVisible = s.term != null
    }

    private fun renderCompanion(host: FrameLayout, snapshot: DailyPlan.Snapshot) {
        // Never inflate themed views or build the fictional plan for a locked/ordinary theme.
        val look = JilongLook.active(store)
        if (look == null) {
            if (host.childCount > 0) host.removeAllViews()
            agendaKey = null
            expanded = false
            return
        }
        val now = snapshot.now
        val line = JilongDay.mondayLine(snapshot)
        val key = AgendaKey(now.toLocalDate(), now.hour, look, line)
        if (key == agendaKey && host.childCount != 0) return
        val entering = agendaKey == null
        agendaKey = key
        if (host.childCount == 0) layoutInflater.inflate(R.layout.daily_companion, host, true)
        val rows = host.findViewById<LinearLayout>(R.id.dailyAgenda)
        val lessons = JilongDay.lessons(now.toLocalDate())
        val current = lessons.indexOfLast { it.start <= now.toLocalTime() }
        host.put(R.id.dailyMood, line ?: lessons.getOrNull(current)?.let { "正在学 · " + it.title }
            ?: "还在睡，八点才开课。")
        JilongPoses.bind(host.findViewById(R.id.dailyChibi),
            if (line != null || current == -1) look.freeDayChibiRes else look.chibiRes,
            newAppearance = entering)
        fun updateToggle() {
            rows.isVisible = expanded
            host.put(R.id.dailyExpand, if (expanded) "收起" else "展开")
        }
        host.findViewById<View>(R.id.dailyAgendaToggle).setOnClickListener {
            if (JilongLook.active(store) == null) return@setOnClickListener
            expanded = !expanded
            updateToggle()
        }
        rows.removeAllViews()
        lessons.forEachIndexed { index, lesson ->
            val row = layoutInflater.inflate(R.layout.daily_lesson, rows, false)
            row.put(R.id.lessonTime, lesson.start.format(clock))
            row.put(R.id.lessonName, lesson.title)
            row.findViewById<View>(R.id.lessonNow).isVisible = index == current
            if (index == current) {
                row.setBackgroundResource(R.drawable.bg_card)
                row.backgroundTintList = android.content.res.ColorStateList.valueOf(
                    MaterialColors.getColor(requireContext(), com.google.android.material.R.attr.colorPrimaryContainer, look.surface))
                for (id in listOf(R.id.lessonTime, R.id.lessonName)) {
                    row.findViewById<TextView>(id).setTextColor(
                        MaterialColors.getColor(requireContext(), com.google.android.material.R.attr.colorOnPrimaryContainer, look.primary))
                }
            }
            rows.addView(row)
        }
        updateToggle()
    }
}
