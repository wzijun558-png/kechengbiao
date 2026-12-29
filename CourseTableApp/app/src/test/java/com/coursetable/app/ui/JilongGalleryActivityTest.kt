package com.coursetable.app.ui

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.ThemeChoice
import com.coursetable.app.model.CourseEntry
import com.coursetable.app.model.Schedule
import com.coursetable.app.model.DEFAULT_WEEKDAY_NAMES
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "w320dp-h480dp")
class JilongGalleryActivityTest {
    private val date = LocalDate.of(2027,3,1)
    private fun storeWithSchedule(exclusive: Boolean): Store {
        val store = Store(RuntimeEnvironment.getApplication())
        val course = CourseEntry(0,"模拟课程","","",setOf(1),true,false,"",1,2,"")
        store.saveSchedule(Schedule(listOf("合成课表"),date,2,"",DEFAULT_WEEKDAY_NAMES,listOf(course)),"test")
        store.selectedDate = date
        store.notifyEnabled = false
        if (exclusive) { store.unlockJilong(); store.theme = ThemeChoice.JILONG }
        return store
    }

    private fun showDay(a: MainActivity) {
        a.findViewById<BottomNavigationView>(R.id.bottom_nav).selectedItemId = R.id.tab_day
        a.supportFragmentManager.executePendingTransactions()
    }

    @Test fun chibiOnlyDecoratesFreeDayNotCourseCardsAndFitsCompactPanel() {
        val store = storeWithSchedule(true)
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = ctrl.get()
        showDay(act)
        val panel = act.findViewById<ViewGroup>(R.id.dayEmptyPanel)
        val art = act.findViewById<ImageView>(R.id.dayJilong)
        val text = act.findViewById<TextView>(R.id.dayEmpty)
        assertEquals(View.GONE,panel.visibility)
        assertNull(art.drawable)
        act.findViewById<View>(R.id.btnNextDay).performClick()
        assertEquals(date.plusDays(1),store.selectedDate)
        assertEquals(View.VISIBLE,panel.visibility)
        assertEquals(View.VISIBLE,art.visibility)
        assertNotNull(art.drawable)
        assertEquals(View.GONE,act.findViewById<View>(R.id.dayList).visibility)
        val den = act.resources.displayMetrics.density
        val w = (320 * den).toInt()
        val h = (140 * den).toInt()
        panel.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
        panel.layout(0,0,w,h)
        assertTrue(art.width > 0 && art.height > 0)
        assertTrue(text.top >= art.bottom)
        assertTrue(text.bottom <= panel.height)
        act.findViewById<View>(R.id.btnPrevDay).performClick()
        assertEquals(View.GONE,panel.visibility)
        assertNull(art.drawable)
        assertEquals(View.VISIBLE,act.findViewById<View>(R.id.dayList).visibility)
        ctrl.pause().stop().destroy()
    }

    @Test fun ordinaryThemeDoesNotLoadGalleryOrChibi() {
        storeWithSchedule(false)
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = ctrl.get()
        showDay(act)
        act.findViewById<View>(R.id.btnNextDay).performClick()
        assertEquals(View.VISIBLE,act.findViewById<View>(R.id.dayEmptyPanel).visibility)
        val art = act.findViewById<ImageView>(R.id.dayJilong)
        assertEquals(View.GONE,art.visibility)
        assertNull(art.drawable)
        act.openOverview()
        act.supportFragmentManager.executePendingTransactions()
        val overview = act.findViewById<ImageView>(R.id.overviewJilong)
        assertNull(overview.drawable)
        assertEquals(View.GONE,overview.visibility)
        val ornament = act.findViewById<ImageView>(R.id.jilongOrnament)
        assertFalse(ornament.isClickable)
        assertEquals(View.GONE,act.findViewById<View>(R.id.jilongBanner).visibility)
        ctrl.pause().stop().destroy()
    }

    @Test fun exclusiveOverviewAndPrivateGalleryShowImagesWithoutVisibleEntryHint() {
        storeWithSchedule(true)
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = ctrl.get()
        val ornament = act.findViewById<ImageView>(R.id.jilongOrnament)
        val banner = act.findViewById<ViewGroup>(R.id.jilongBanner)
        fun textContent(v: View): List<String> = when (v) {
            is TextView -> listOf(v.text.toString())
            is ViewGroup -> (0 until v.childCount).flatMap { textContent(v.getChildAt(it)) }
            else -> emptyList()
        }
        assertFalse(textContent(banner).any { it.contains("轻触") || it.contains("衣橱") || it.contains("吊坠") })
        act.openOverview()
        act.supportFragmentManager.executePendingTransactions()
        val overview = act.findViewById<ImageView>(R.id.overviewJilong)
        assertNotNull(overview.drawable)
        assertEquals(View.VISIBLE,overview.visibility)
        assertTrue(ornament.performClick())
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        val gallery = dialog.findViewById<View>(R.id.wardrobeGallery)!!
        val portrait = dialog.findViewById<ImageView>(R.id.wardrobePortrait)!!
        val chibi = dialog.findViewById<ImageView>(R.id.wardrobeChibi)!!
        val button = dialog.findViewById<View>(R.id.wardrobeGalleryButton)!!
        assertEquals(View.GONE,gallery.visibility)
        assertNull(portrait.drawable)
        assertTrue(button.performClick())
        assertEquals(View.VISIBLE,gallery.visibility)
        assertNotNull(portrait.drawable)
        assertNotNull(chibi.drawable)
        assertTrue(button.performClick())
        assertEquals(View.GONE,gallery.visibility)
        assertNull(portrait.drawable)
        assertNull(chibi.drawable)
        dialog.dismiss()
        ctrl.pause().stop().destroy()
    }
}
