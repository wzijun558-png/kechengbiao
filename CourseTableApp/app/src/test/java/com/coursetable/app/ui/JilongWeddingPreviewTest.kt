package com.coursetable.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.ImageView
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.JilongOutfit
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Android framework native rendering of actual activity, synthetic schedule, not a physical screen capture. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class JilongWeddingPreviewTest {
    @Test fun actualWeddingActivitiesRenderFourCoursePreviews() {
        val store=Store(RuntimeEnvironment.getApplication())
        store.unlockJilong();store.theme=ThemeChoice.JILONG;store.notifyEnabled=false
        val date=LocalDate.of(2027,3,1)
        val courses=listOf(
            CourseEntry(0,"高等数学","示例教师","A101",setOf(1),true,false,"",1,2,""),
            CourseEntry(1,"英语","示例教师","B203",setOf(1),true,false,"",3,2,""),
            CourseEntry(2,"计算机基础","示例教师","C302",setOf(1),true,false,"",1,2,""),
            CourseEntry(3,"线性代数","示例教师","A106",setOf(1),true,false,"",5,2,""),
            CourseEntry(4,"经济学","示例教师","B101",setOf(1),true,false,"",3,2,"")
        )
        store.saveSchedule(Schedule(listOf("示例课表"),date,2,"",DEFAULT_WEEKDAY_NAMES,courses),"synthetic-preview")
        store.selectedDate=date
        val output=File("build/jilong-previews").apply { mkdirs() }
        File(output,"README.txt").writeText("2.2 Android framework native rendering (Robolectric SDK 32), synthetic sample courses, not a phone/emulator screenshot. Each weekly/free-day view is actual MainActivity at 360x780dp.\n")
        val outfits=listOf(JilongOutfit.WEDDING_WHITE,JilongOutfit.WEDDING_CHINESE,JilongOutfit.WEDDING_STAR,JilongOutfit.WEDDING_BLACK)
        for (outfit in outfits) {
            store.jilongOutfit=outfit
            val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
            val act=ctrl.get()
            act.supportFragmentManager.executePendingTransactions()
            shadowOf(Looper.getMainLooper()).idle()
            assertNotNull(act.findViewById<ImageView>(R.id.jilongHeaderImage).drawable)
            assertNotNull(act.findViewById<ImageView>(R.id.jilongScene).drawable)
            assertEquals(JilongLook.of(outfit),(act.findViewById<View>(R.id.jilongSceneBorder).background as JilongFrameDrawable).look)
            val root=act.findViewById<View>(android.R.id.content)
            val density=act.resources.displayMetrics.density
            val w=(360*density).toInt(); val h=(780*density).toInt()
            root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
            root.layout(0,0,w,h)
            val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            val path=File(output,outfit.name.lowercase()+".png")
            path.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
            assertTrue(path.length()>5000)
            bitmap.recycle()
            // matching chibi is loaded in the free-day state
            act.findViewById<BottomNavigationView>(R.id.bottom_nav).selectedItemId=R.id.tab_day
            act.supportFragmentManager.executePendingTransactions()
            store.selectedDate=date.plusDays(5)
            (act.supportFragmentManager.findFragmentByTag(DayFragment.TAG) as DayFragment).refreshData()
            assertNotNull(act.findViewById<ImageView>(R.id.dayJilong).drawable)
            shadowOf(Looper.getMainLooper()).idle()
            root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
            root.layout(0,0,w,h)
            val free=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            root.draw(Canvas(free))
            val freeFile=File(output,outfit.name.lowercase()+"_free.png")
            freeFile.outputStream().use { assertTrue(free.compress(Bitmap.CompressFormat.PNG,100,it)) }
            assertTrue(freeFile.length()>5000)
            free.recycle()
            store.selectedDate=date
            ctrl.pause().stop().destroy()
        }
    }

    @Test fun greetingBoundariesAndIndependentWeddingChibis() {
        assertEquals("夜深了",JilongGreeting.forHour(3))
        assertEquals("早安",JilongGreeting.forHour(5))
        assertEquals("午安",JilongGreeting.forHour(11))
        assertEquals("下午好",JilongGreeting.forHour(14))
        assertEquals("晚安",JilongGreeting.forHour(18))
        val wedding=JilongLook.values().filter { it.outfit.name.startsWith("WEDDING_") }
        assertEquals(4,wedding.map { it.chibiRes }.distinct().size)
        for (look in wedding) assertEquals(look.chibiRes,look.freeDayChibiRes)
    }
}
