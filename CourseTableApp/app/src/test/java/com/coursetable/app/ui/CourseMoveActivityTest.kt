package com.coursetable.app.ui

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.app.AlertDialog
import org.robolectric.shadows.ShadowDialog
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.CourseMovePlanner
import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.Schedule
import com.coursetable.app.model.DEFAULT_WEEKDAY_NAMES
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class CourseMoveActivityTest {
    private val start = LocalDate.of(2027,3,1)
    private val course = CourseEntry(0,"模拟课程","","",setOf(1,3),true,false,"",1,2,"")
    private fun schedule() = Schedule(listOf("合成课表"),start,4,"",DEFAULT_WEEKDAY_NAMES,listOf(course))

    @Test fun persistedUndoRestoresExactlyTheBeforeSchedule() {
        val s = schedule()
        val store = Store(RuntimeEnvironment.getApplication())
        store.saveSchedule(s,"test")
        store.selectedDate = start
        store.notifyEnabled = false
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        val changed = CourseMovePlanner.plan(s,CourseMovePlanner.select(1,course,1),2,1,3).updated
        assertTrue(a.applyScheduleEdit(s,changed,start,start.plusDays(8)))
        assertEquals(changed,Store(RuntimeEnvironment.getApplication()).schedule())
        assertTrue(Store(RuntimeEnvironment.getApplication()).canUndoMove())
        assertFalse(a.applyScheduleEdit(s,changed,start,start.plusDays(8)))
        assertTrue(a.undoScheduleEdit())
        assertEquals(s,Store(RuntimeEnvironment.getApplication()).schedule())
        assertFalse(Store(RuntimeEnvironment.getApplication()).canUndoMove())
        ctrl.pause().stop().destroy()
    }

    @Test fun doubleTapSelectsWithoutOpeningSingleTapDay() {
        val ctx = RuntimeEnvironment.getApplication()
        val view = WeekGridView(ctx)
        val density = ctx.resources.displayMetrics.density
        view.configure(schedule(),start,1,start,start,false,false)
        val width = (360*density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
        view.layout(0,0,width,view.measuredHeight)
        var doubleSlot = 0
        var singles = 0
        view.onCourseDoubleTap = { _, _, slot -> doubleSlot = slot }
        view.onCourseClick = { _, _ -> singles++ }
        val x = 30*density
        val y = (WeekMetrics.HEADER_H + 15)*density
        val now = SystemClock.uptimeMillis()
        fun event(down: Long, at: Long, action: Int) {
            val e = MotionEvent.obtain(down,at,action,x,y,0)
            view.onTouchEvent(e)
            e.recycle()
        }
        event(now,now,MotionEvent.ACTION_DOWN)
        event(now,now+30,MotionEvent.ACTION_UP)
        event(now+120,now+120,MotionEvent.ACTION_DOWN)
        event(now+120,now+150,MotionEvent.ACTION_UP)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        assertEquals(1,doubleSlot)
        assertEquals(0,singles)
    }
    @Test fun doubleTapEmptyCellOpensAddWithoutOpeningDay() {
        val ctx = RuntimeEnvironment.getApplication()
        val view = WeekGridView(ctx)
        val density = ctx.resources.displayMetrics.density
        view.configure(schedule(),start,1,start,start,false,false)
        val width = (360*density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
        view.layout(0,0,width,view.measuredHeight)
        var result: Pair<LocalDate,Int>? = null
        var singles = 0
        view.onEmptyDoubleTap = { date,slot -> result = date to slot }
        view.onDayClick = { singles++ }
        val x = 100*density
        val y = (WeekMetrics.HEADER_H + 15)*density
        val now = SystemClock.uptimeMillis()
        fun event(down: Long, at: Long, action: Int) {
            val e = MotionEvent.obtain(down,at,action,x,y,0)
            view.onTouchEvent(e); e.recycle()
        }
        event(now,now,MotionEvent.ACTION_DOWN)
        event(now,now+30,MotionEvent.ACTION_UP)
        event(now+120,now+120,MotionEvent.ACTION_DOWN)
        event(now+120,now+150,MotionEvent.ACTION_UP)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        assertEquals(start.plusDays(1) to 1,result)
        assertEquals(0,singles)
    }

    @Test fun weekDeleteAndAddCourseDialogsPersistAndUndo() {
        val s = schedule()
        val store = Store(RuntimeEnvironment.getApplication())
        store.saveSchedule(s,"test")
        store.selectedDate = start
        store.notifyEnabled = false
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        val grid = a.findViewById<WeekGridView>(R.id.weekGrid)
        grid.onCourseDoubleTap!!.invoke(start,course,1)
        val delete = a.findViewById<View>(R.id.btnDeleteCourse)
        assertEquals(View.VISIBLE,delete.visibility)
        delete.performClick()
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(a.currentSchedule()!!.entriesOn(1,0).isEmpty())
        assertEquals(1,a.currentSchedule()!!.entriesOn(3,0).size)
        assertTrue(a.undoScheduleEdit())
        assertEquals(s,a.currentSchedule())
        grid.onEmptyDoubleTap!!.invoke(start.plusDays(1),3)
        fun choose(index: Int) {
            val dialog = ShadowDialog.getLatestDialog() as AlertDialog
            val list = dialog.listView!!
            list.performItemClick(list.adapter.getView(index,null,list),index,list.adapter.getItemId(index))
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
        choose(0); choose(0); choose(1)
        assertEquals(2,a.currentSchedule()!!.entriesOn(1,1).single().slotSpan)
        assertTrue(a.undoScheduleEdit())
        assertEquals(s,a.currentSchedule())
        ctrl.pause().stop().destroy()
    }
    @Test fun customActivityDialogRequiresNameAndSupportsOnePeriodAtBoundary() {
        val s = schedule()
        val store = Store(RuntimeEnvironment.getApplication())
        store.saveSchedule(s,"test")
        store.selectedDate = start
        store.notifyEnabled = false
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctrl.get()
        val grid = a.findViewById<WeekGridView>(R.id.weekGrid)
        grid.onEmptyDoubleTap!!.invoke(start.plusDays(2),10)
        fun choose(index: Int) {
            val dialog = ShadowDialog.getLatestDialog() as AlertDialog
            val list = dialog.listView!!
            list.performItemClick(list.adapter.getView(index,null,list),index,list.adapter.getItemId(index))
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
        choose(1)
        val form = ShadowDialog.getLatestDialog() as AlertDialog
        fun inputs(v: View): List<android.widget.EditText> = when (v) {
            is android.widget.EditText -> listOf(v)
            is android.view.ViewGroup -> (0 until v.childCount).flatMap { inputs(v.getChildAt(it)) }
            else -> emptyList()
        }
        val fields = inputs(form.window!!.decorView)
        assertEquals(2,fields.size)
        form.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertNotNull(fields[0].error)
        fields[0].setText("自习")
        fields[1].setText("图书馆")
        form.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1,(ShadowDialog.getLatestDialog() as AlertDialog).listView!!.adapter.count)
        choose(0)
        val e = a.currentSchedule()!!.entriesOn(1,2).single()
        assertTrue(e.isCustomActivity)
        assertEquals("自习",e.name)
        assertEquals("图书馆",e.room)
        assertEquals(1,e.slotSpan)
        assertTrue(a.undoScheduleEdit())
        assertEquals(s,a.currentSchedule())
        ctrl.pause().stop().destroy()
    }
}
