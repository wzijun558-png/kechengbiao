package com.coursetable.app.ui

import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.DailyPlan
import com.coursetable.app.engine.MoyuStats
import com.coursetable.app.model.WEEKDAY_SHORT
import com.google.android.material.button.MaterialButtonToggleGroup
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** UI-only controller: the old live sheet remains independent of the report-page calculations. */
internal class MoyuPanel(private val root: View, private val store: Store, saved: Bundle?) {
    private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val date = DateTimeFormatter.ofPattern("M/d", Locale.ROOT)
    private var showStatistics = saved?.getBoolean("moyu_stats_tab") == true
    private var selectedWeek = saved?.getInt("moyu_report_week", 0)?.takeIf { it > 0 }
    private var now: LocalDateTime? = null
    private var plan: DailyPlan? = null
    private var stats: MoyuStats? = null
    private data class RenderKey(val minute: LocalDateTime, val week: Int?, val travel: Int)
    private var lastKey: RenderKey? = null
    private var victory: MoyuStats.Week? = null
    private var lastVictory: LocalDate? = null

    init {
        val tabs = root.findViewById<MaterialButtonToggleGroup>(R.id.moyuTabs)
        tabs.addOnButtonCheckedListener { _, id, checked ->
            if (checked) {
                showStatistics = id == R.id.moyuStatsTab
                updateTab()
                now?.let { render(it) }
                (root as NestedScrollView).scrollTo(0, 0)
            }
        }
        tabs.check(if (showStatistics) R.id.moyuStatsTab else R.id.moyuTodayTab)
        updateTab()
        root.findViewById<View>(R.id.moyuPrevWeek).setOnClickListener { shift(-1) }
        root.findViewById<View>(R.id.moyuNextWeek).setOnClickListener { shift(1) }
        root.findViewById<View>(R.id.moyuCurrentWeek).setOnClickListener {
            selectedWeek = null
            now?.let { render(it) }
        }
    }

    fun save(out: Bundle) {
        out.putBoolean("moyu_stats_tab", showStatistics)
        out.putInt("moyu_report_week", selectedWeek ?: 0)
    }

    fun replacePlan(value: DailyPlan) {
        plan = value
        stats = MoyuStats(value)
        selectedWeek = selectedWeek?.takeIf { it in 1..(stats?.weekCount ?: 0) }
        lastKey = null
        lastVictory = null
    }

    private fun updateTab() {
        root.findViewById<View>(R.id.moyuTodayPanel).isVisible = !showStatistics
        root.findViewById<View>(R.id.moyuStatsPanel).isVisible = showStatistics
    }

    private fun shift(delta: Int) {
        val s = stats ?: return
        val t = now ?: return
        val week = selectedWeek ?: s.defaultWeek(t.toLocalDate()) ?: return
        val next = week + delta
        if (next in 1..s.weekCount) {
            selectedWeek = next
            render(t)
        }
    }

    private fun put(id: Int, text: String) {
        root.findViewById<TextView>(id).apply { if (this.text.toString() != text) this.text = text }
    }

    private fun bar(id: Int, value: Int?) {
        root.findViewById<ProgressBar>(id).apply {
            isVisible = value != null
            progress = value ?: 0
        }
    }

    private fun minutes(value: Long): String = when {
        value >= 60 -> "${value / 60}小时" + if (value % 60 > 0) "${value % 60}分" else ""
        else -> "${value}分钟"
    }

    private fun scoreName(score: Int): String = when {
        score == 0 -> "无课放风"
        score < 25 -> "风平浪静"
        score < 50 -> "小有波折"
        score < 75 -> "重度受难"
        else -> "地狱级课表"
    }

    fun render(time: LocalDateTime) {
        now = time
        val s = stats ?: return
        val week = selectedWeek ?: s.defaultWeek(time.toLocalDate())
        val key = RenderKey(time.truncatedTo(ChronoUnit.MINUTES), week, store.travelMinutes)
        // The surrounding countdown ticks each second; reports only need minute-level updates.
        if (key != lastKey) {
            lastKey = key
            renderToday(s.day(time.toLocalDate(), time))
            renderSemester(s, time)
            renderWeek(week?.let { s.week(it, time, store.travelMinutes) }, s, time)
            renderRank(s, time)
            val actualWeek = plan?.term?.weekOf(time.toLocalDate())
            victory = actualWeek?.let { s.week(it, time, store.travelMinutes) }?.takeIf { it.victorious(time) }
        }
        renderVictory()
    }

    private fun renderToday(day: MoyuStats.Day?) {
        val score = day?.score
        bar(R.id.moyuScoreBar, score)
        put(R.id.moyuScore, score?.let { "$it / 100" } ?: "—")
        put(R.id.moyuScoreText, when {
            day == null -> "未导入课表，或今天不在学期内。"
            day.partial -> "今天的部分周次或节次时间未确认，暂不评分。"
            else -> buildString {
                append(scoreName(score ?: 0)).append(" · 排定 ").append(minutes(day.minutes))
                if (day.early) append(" · 早八")
                if (day.late) append(" · 晚课")
                if (day.consecutive >= 2) append(" · 连续 ${day.consecutive} 组")
                if (day.full) append(" · 满课")
            }
        })
    }

    private fun renderSemester(s: MoyuStats, time: LocalDateTime) {
        val term = s.semester(time)
        // Show the remaining bar as the 'health', with explicit elapsed percentage and label.
        put(R.id.moyuTermPercent, term?.let { "${100 - it.percent}%" } ?: "—")
        bar(R.id.moyuTermBar, term?.let { 100 - it.percent })
        put(R.id.moyuTermText, term?.let {
            "剩余学期血量 · 已过 ${it.percent}%\n已过 ${it.elapsedDays} / ${it.totalDays} 天（按教学周日历）"
        } ?: "导入课表后计算学期进度。")
    }

    private fun renderWeek(week: MoyuStats.Week?, s: MoyuStats, time: LocalDateTime) {
        root.findViewById<View>(R.id.moyuWeekControls).isVisible = week != null
        root.findViewById<View>(R.id.moyuCurrentWeek).isVisible = week != null && selectedWeek != null
        root.findViewById<View>(R.id.moyuPrevWeek).isEnabled = week != null && week.number > 1
        root.findViewById<View>(R.id.moyuNextWeek).isEnabled = week != null && week.number < s.weekCount
        if (week == null) {
            put(R.id.moyuWeekSummary, "导入课表后查看教学周报告。")
            put(R.id.moyuWeekDays, "")
            put(R.id.moyuGolden, "—")
            put(R.id.moyuGoldenText, "还没有课表可供计算。")
            return
        }
        val monday = week.monday
        val sunday = monday.plusDays(6)
        val weekState = when {
            time.toLocalDate() < monday -> " · 未开始"
            time.toLocalDate() > sunday -> " · 已结束"
            else -> " · 本周"
        }
        put(R.id.moyuWeekLabel, "第 ${week.number} 周$weekState\n${monday.format(date)}–${sunday.format(date)}")
        val hardest = week.days.filter { (it.score ?: 0) > 0 }.maxByOrNull { it.score ?: 0 }
        put(R.id.moyuWeekSummary, buildString {
            append("排定课程 ").append(minutes(week.classMinutes))
            append("\n其中已过去 ").append(minutes(week.elapsedMinutes))
            append("\n校内时段空闲 ").append(minutes(week.freeMinutes))
            append("\n有课天数 ").append(week.days.count { it.minutes > 0 }).append(" / 7")
            if (hardest != null) append("\n最难熬 ").append(WEEKDAY_SHORT[hardest.date.dayOfWeek.value - 1])
                .append(" · ").append(hardest.score).append(" 分")
            if (week.partial) append("\n${week.days.count { it.partial }} 天含待确认时段，仅统计明确课程。")
        })
        put(R.id.moyuWeekDays, week.days.joinToString("\n") { d ->
            val detail = when {
                d.partial -> "待核对"
                d.minutes == 0L -> "无课"
                else -> "${minutes(d.minutes)} · 受难 ${d.score} 分"
            }
            "${WEEKDAY_SHORT[d.date.dayOfWeek.value - 1]}　$detail"
        })
        val gap = week.golden
        val travel = store.travelMinutes
        if (gap == null) {
            put(R.id.moyuGolden, if (week.partial) "待核对" else "暂无可用空档")
            put(R.id.moyuGoldenText, "按已设置的校内时段计算；不含夜间和无课的普通周末。")
        } else {
            val span = gap.span
            put(R.id.moyuGolden, minutes(gap.usableMinutes))
            put(R.id.moyuGoldenText, buildString {
                if (week.partial) append("已确认范围内最长 · ")
                append(WEEKDAY_SHORT[span.start.dayOfWeek.value - 1]).append(" ")
                append(span.start.format(date)).append(" · ").append(span.start.format(clock))
                append("–").append(span.end.format(clock))
                if (gap.allDay) append(" · 全天无课")
                if (span.minutes > gap.usableMinutes) append("\n已扣除 $travel 分钟赶路预留")
                append("\n包含课前、课间与放学前的校内空档，不含夜间和普通无课周末。")
            })
        }
    }

    private fun renderRank(s: MoyuStats, time: LocalDateTime) {
        val ranked = s.rank(time)
        put(R.id.moyuRank, buildString {
            if (ranked.isEmpty()) append(if (s.weekCount == 0) "导入课表后开始统计。" else "暂无明确时段的课程。")
            ranked.forEachIndexed { index, course ->
                if (isNotEmpty()) append("\n\n")
                append(index + 1).append(". ").append(course.name)
                if (course.teacher.isNotBlank()) append(" · ").append(course.teacher)
                append("\n排定 ").append(minutes(course.total)).append("　已过去 ").append(minutes(course.elapsed))
            }
            if (s.hasUnconfirmed) append("\n\n含待核对的周次或节次，排行仅计已确认的时段。")
        })
    }

    private fun renderVictory() {
        val card = root.findViewById<View>(R.id.moyuVictory)
        val week = victory
        card.isVisible = week != null
        if (week == null) return
        val last = week.lastEnd ?: return
        put(R.id.moyuVictoryTitle, if (last.dayOfWeek == DayOfWeek.FRIDAY) "周五胜利结算" else "本周胜利结算")
        put(R.id.moyuVictoryText, "本周已通关！最后一节课 ${last.format(date)} ${last.format(clock)} 结束。\n排定课程共 ${minutes(week.classMinutes)}，现在可以休息了。")
        if (!showStatistics && lastVictory != week.monday) {
            lastVictory = week.monday
            if (store.consumeMoyuVictory(plan?.scheduleLabel.orEmpty(), week.monday)) {
                card.alpha = 0.55f
                card.scaleX = 0.96f
                card.scaleY = 0.96f
                card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(350).start()
            }
        }
    }
}
