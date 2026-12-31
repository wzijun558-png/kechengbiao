package com.coursetable.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.ThemeChoice
import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.DEFAULT_WEEKDAY_NAMES
import com.coursetable.app.model.Schedule
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "w360dp-h780dp-xhdpi")
class DailySheetTest {
    private val monday = LocalDate.of(2027, 3, 1)
    private val course = CourseEntry(0, "示例课程", "", "", setOf(1), true, false, "", 1, 2, "")
    private val schedule = Schedule(listOf("演示课表"), monday, 2, "", DEFAULT_WEEKDAY_NAMES,
        listOf(course, course.copy(startSlot = 3, name = "线性代数"), course.copy(day = 2, name = "大学英语")))

    private fun launch(theme: ThemeChoice, unlock: Boolean, data: Boolean = true) =
        Store(RuntimeEnvironment.getApplication()).let { store ->
            if (unlock) store.unlockJilong()
            store.theme = theme
            store.notifyEnabled = false
            if (data) store.saveSchedule(schedule, "sample")
            store.selectedDate = monday.plusDays(1)
            Robolectric.buildActivity(MainActivity::class.java).setup().also {
                it.get().supportFragmentManager.executePendingTransactions()
                shadowOf(Looper.getMainLooper()).idle()
            }
        }

    private fun MainActivity.sheet() = supportFragmentManager.fragments.filterIsInstance<DailySheet>().single()

    @Test fun lockedAndOrdinaryThemesExposePublicToolsWithoutCompanion() {
        for ((theme, unlocked) in listOf(ThemeChoice.JILONG to false, ThemeChoice.ROSE to true)) {
            val controller = launch(theme, unlocked)
            val act = controller.get()
            assertNull(act.findViewById<WeekGridView>(R.id.weekGrid).visibleNest)
            DailySheet.open(act, agenda = true)
            assertTrue(act.supportFragmentManager.fragments.none { it is DailySheet })
            assertTrue(act.findViewById<View>(R.id.dailyShortcut).performClick())
            val sheet = act.sheet()
            sheet.renderAt(monday.atTime(8, 35))
            val root = sheet.requireView()
            assertEquals(0, root.findViewById<ViewGroup>(R.id.dailyCompanion).childCount)
            assertNull(root.findViewById<View>(R.id.dailyAgendaToggle))
            assertEquals("03:25:00", root.findViewById<TextView>(R.id.dailyCountdown).text.toString())
            assertTrue(root.findViewById<TextView>(R.id.dailyBreak).text.contains("00:10:00"))
            assertTrue(root.findViewById<TextView>(R.id.dailyEarly).text.contains("0 / 2"))
            val slip = root.findViewById<TextView>(R.id.dailyFortune).text.toString()
            sheet.renderAt(monday.atTime(10, 15))
            assertTrue(root.findViewById<TextView>(R.id.dailyEarly).text.contains("1 / 2"))
            assertEquals("该出发了", root.findViewById<TextView>(R.id.dailyBreak).text.toString())
            sheet.renderAt(monday.plusDays(1).atStartOfDay())
            assertNotEquals(slip, root.findViewById<TextView>(R.id.dailyFortune).text.toString())
            sheet.dismissNow()
            controller.pause().stop().destroy()
        }
    }

    @Test fun moyuStatisticsArePublicAndWeeksCanBeBrowsedWithoutChangingTimetable() {
        val controller = launch(ThemeChoice.DEFAULT, false)
        val act = controller.get()
        DailySheet.open(act)
        val sheet = act.sheet()
        sheet.renderAt(monday.atTime(9, 0))
        val root = sheet.requireView()
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.moyuTodayPanel).visibility)
        assertEquals(View.GONE, root.findViewById<View>(R.id.moyuStatsPanel).visibility)
        assertTrue(root.findViewById<TextView>(R.id.moyuScore).text.contains("/ 100"))
        root.findViewById<View>(R.id.moyuStatsTab).performClick()
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.moyuStatsPanel).visibility)
        assertEquals(View.GONE, root.findViewById<View>(R.id.moyuTodayPanel).visibility)
        assertTrue(root.findViewById<TextView>(R.id.moyuWeekLabel).text.contains("第 1 周"))
        assertTrue(root.findViewById<TextView>(R.id.moyuRank).text.contains("线性代数"))
        assertTrue(root.findViewById<TextView>(R.id.moyuTermPercent).text.contains("%"))
        assertTrue(root.findViewById<TextView>(R.id.moyuGolden).text.isNotBlank())
        root.findViewById<View>(R.id.moyuNextWeek).performClick()
        assertTrue(root.findViewById<TextView>(R.id.moyuWeekLabel).text.contains("第 2 周"))
        assertFalse(root.findViewById<View>(R.id.moyuNextWeek).isEnabled)
        root.findViewById<View>(R.id.moyuCurrentWeek).performClick()
        assertTrue(root.findViewById<TextView>(R.id.moyuWeekLabel).text.contains("第 1 周"))
        root.findViewById<View>(R.id.moyuTodayTab).performClick()
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.moyuTodayPanel).visibility)
        assertEquals(schedule, act.currentSchedule())
        assertEquals(monday.plusDays(1), act.store.selectedDate)
        assertNull(root.findViewById<View>(R.id.dailyChibi))
        sheet.dismissNow()
        controller.pause().stop().destroy()
    }

    @Test fun victoryAppearsOnlyAfterFinalScheduledBellAndDoesNotRepeat() {
        val controller = launch(ThemeChoice.DEFAULT, false)
        val act = controller.get()
        DailySheet.open(act)
        val sheet = act.sheet()
        val root = sheet.requireView()
        sheet.renderAt(monday.plusDays(2).atTime(9,59))
        assertEquals(View.GONE, root.findViewById<View>(R.id.moyuVictory).visibility)
        sheet.renderAt(monday.plusDays(2).atTime(10,0))
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.moyuVictory).visibility)
        assertTrue(root.findViewById<TextView>(R.id.moyuVictoryText).text.contains("本周已通关"))
        assertFalse(act.store.consumeMoyuVictory(schedule.termLabel, monday))
        assertTrue(act.store.consumeMoyuVictory(schedule.termLabel, monday.plusWeeks(1)))
        sheet.renderAt(monday.plusWeeks(1).atTime(20,0))
        assertEquals(View.GONE, root.findViewById<View>(R.id.moyuVictory).visibility)
        sheet.dismissNow()
        controller.pause().stop().destroy()
    }

    @Test fun noTimetableDoesNotPretendItIsAVacation() {
        val controller = launch(ThemeChoice.DEFAULT, false, data = false)
        val act = controller.get()
        DailySheet.open(act)
        val root = act.sheet().requireView()
        assertEquals("等待课表", root.findViewById<TextView>(R.id.dailyCountdown).text.toString())
        assertEquals(View.GONE, root.findViewById<View>(R.id.dailyTravelRow).visibility)
        assertTrue(root.findViewById<TextView>(R.id.dailyWish).text.isNotBlank())
        assertEquals("—", root.findViewById<TextView>(R.id.moyuScore).text.toString())
        root.findViewById<View>(R.id.moyuStatsTab).performClick()
        assertEquals("—", root.findViewById<TextView>(R.id.moyuTermPercent).text.toString())
        assertTrue(root.findViewById<TextView>(R.id.moyuWeekSummary).text.contains("导入"))
        assertEquals(View.GONE, root.findViewById<View>(R.id.moyuWeekControls).visibility)
        act.sheet().dismissNow()
        controller.pause().stop().destroy()
    }

    @Test @Config(sdk = [32], qualifiers = "w320dp-h480dp-xhdpi")
    fun shortScreenAllowsScrollingAndClosingWithIndependentTravelSetting() {
        val controller = launch(ThemeChoice.MINT, false)
        val act = controller.get()
        act.store.travelMinutes = 15
        act.store.classLeadMin = 30
        DailySheet.open(act)
        val sheet = act.sheet()
        sheet.renderAt(monday.atTime(8, 35))
        val root = sheet.requireView() as androidx.core.widget.NestedScrollView
        root.measure(View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 640, 800)
        val close = root.findViewById<TextView>(R.id.dailyClose)
        assertTrue(close.width >= 96 && close.height >= 96)
        assertEquals("关闭", close.text.toString())
        assertTrue(root.findViewById<TextView>(R.id.dailyBreak).text.contains("00:05:00"))
        assertEquals(30, act.store.classLeadMin)
        assertTrue(root.canScrollVertically(1))
        root.scrollTo(0, root.getChildAt(0).height)
        assertTrue(root.scrollY > 0)
        assertFalse(root.canScrollVertically(1))
        root.scrollTo(0, 0)
        assertTrue(close.performClick())
        act.supportFragmentManager.executePendingTransactions()
        assertTrue(act.supportFragmentManager.fragments.none { it is DailySheet })
        controller.pause().stop().destroy()
    }

    @Test fun nestTapOpensAgendaButNeverInterceptsMove() {
        val controller = launch(ThemeChoice.JILONG, true)
        val act = controller.get()
        val grid = act.findViewById<WeekGridView>(R.id.weekGrid)
        val nest = requireNotNull(grid.visibleNest)
        val density = grid.resources.displayMetrics.density
        val width = (340 * density).toInt()
        grid.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        grid.layout(0, 0, width, grid.measuredHeight)
        val x = (2f + 336f / 5 * (nest.day + .5f)) * density
        val y = (WeekMetrics.HEADER_H + (nest.first - .5f) * WeekMetrics.SLOT_H) * density
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, down + 20L * action, action, x, y, 0)
            grid.onTouchEvent(event)
            event.recycle()
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(550))
        val sheet = act.sheet()
        assertEquals(View.VISIBLE, sheet.requireView().findViewById<View>(R.id.dailyAgenda).visibility)
        sheet.dismissNow()
        grid.onCourseDoubleTap!!.invoke(monday, course, 1)
        assertNull(grid.visibleNest)
        assertNull(grid.onNestClick)
        act.findViewById<View>(R.id.btnCancelMove).performClick()
        assertNotNull(grid.visibleNest)
        assertEquals(schedule, act.currentSchedule())
        controller.pause().stop().destroy()
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun mondayAndAgendaAreGatedAndDoNotWriteIntoTheRealSchedule() {
        val controller = launch(ThemeChoice.JILONG, true)
        val act = controller.get()
        val time = monday.atTime(8, 35)
        act.refreshDailyCaption(time)
        assertTrue(act.findViewById<TextView>(R.id.jilongOutfitCaption).text.contains("周一受难日"))
        assertTrue(act.findViewById<ImageView>(R.id.jilongHeaderChibi).contentDescription.contains("周一受难日"))
        act.refreshDailyCaption(time.plusWeeks(1))
        assertFalse(act.findViewById<TextView>(R.id.jilongOutfitCaption).text.contains("周一受难日"))
        assertFalse(act.findViewById<ImageView>(R.id.jilongHeaderChibi).contentDescription.contains("周一受难日"))
        assertTrue(act.findViewById<ImageView>(R.id.jilongHeaderChibi).performLongClick())
        val sheet = act.sheet()
        sheet.renderAt(time)
        val root = sheet.requireView()
        val rows = root.findViewById<ViewGroup>(R.id.dailyAgenda)
        assertEquals(7, rows.childCount)
        assertTrue(root.findViewById<TextView>(R.id.dailyMood).text.contains("周一受难日"))
        assertNotNull(root.findViewById<ImageView>(R.id.dailyChibi).drawable)
        val content = (root as ViewGroup).getChildAt(0)
        fun preview(name: String) {
            content.measure(View.MeasureSpec.makeMeasureSpec(656, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            content.layout(0, 0, 656, content.measuredHeight)
            val image = Bitmap.createBitmap(656, content.height, Bitmap.Config.ARGB_8888)
            image.eraseColor(JilongLook.SCHOLAR.surface)
            content.draw(Canvas(image))
            val out = File("build/jilong-previews").apply { mkdirs() }
            File(out, name).outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            image.recycle()
        }
        preview("daily-agenda.png")
        root.findViewById<View>(R.id.dailyAgendaToggle).performClick()
        assertEquals(View.GONE, rows.visibility)
        preview("daily-summary.png")
        sheet.renderAt(time.plusDays(1))
        assertFalse(root.findViewById<TextView>(R.id.dailyMood).text.contains("周一受难日"))
        act.store.theme = ThemeChoice.MINT
        sheet.renderAt(time)
        assertNull(root.findViewById<View>(R.id.dailyChibi))
        assertNull(root.findViewById<View>(R.id.dailyAgenda))
        assertEquals(schedule, act.currentSchedule())
        assertEquals(monday.plusDays(1), act.store.selectedDate)
        sheet.dismissNow()
        controller.pause().stop().destroy()
    }
}
