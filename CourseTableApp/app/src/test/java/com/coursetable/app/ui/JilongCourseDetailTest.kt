package com.coursetable.app.ui

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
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
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32],qualifiers="w320dp-h480dp")
class JilongCourseDetailTest {
    private val day=LocalDate.of(2027,3,1)
    private val course=CourseEntry(0,"示例高数","示例老师","A101",setOf(1),true,false,"",1,2,"")

    @Test fun dayCardOpensAccurateDetailAndMatchingOutfitArt() {
        val store=Store(RuntimeEnvironment.getApplication())
        store.unlockJilong();store.theme=ThemeChoice.JILONG;store.jilongOutfit=JilongOutfit.MERMAID
        store.notifyEnabled=false
        val schedule=Schedule(listOf("合成课表"),day,2,"",DEFAULT_WEEKDAY_NAMES,listOf(course))
        store.saveSchedule(schedule,"test");store.selectedDate=day
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val a=ctrl.get()
        a.findViewById<BottomNavigationView>(R.id.bottom_nav).selectedItemId=R.id.tab_day
        a.supportFragmentManager.executePendingTransactions()
        val list=a.findViewById<RecyclerView>(R.id.dayList)
        val den=a.resources.displayMetrics.density
        val w=(285*den).toInt();val h=(180*den).toInt()
        list.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
        list.layout(0,0,w,h)
        assertTrue(list.childCount>0)
        assertTrue(list.getChildAt(0).performClick())
        val dialog=ShadowDialog.getLatestDialog() as AlertDialog
        val detail=dialog.findViewById<TextView>(R.id.courseDetailInfo)!!.text.toString()
        assertTrue(detail.contains(day.toString()) && detail.contains("示例老师") && detail.contains("A101"))
        val art=dialog.findViewById<ImageView>(R.id.courseDetailJilong)!!
        assertNotNull(art.drawable)
        assertEquals(View.VISIBLE,art.visibility)
        assertTrue(art.contentDescription.toString().contains("碧波人鱼"))
        assertEquals(schedule,store.schedule())
        dialog.dismiss()
        ctrl.pause().stop().destroy()
    }

    @Test fun normalDetailAndLockedGalleryNeverLoadJilongArt() {
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val a=ctrl.get()
        a.showCourseDetail(course,day)
        val dialog=ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(dialog.findViewById<TextView>(R.id.courseDetailInfo)!!.text.contains("A101"))
        val art=dialog.findViewById<ImageView>(R.id.courseDetailJilong)!!
        assertEquals(View.GONE,art.visibility)
        assertNull(art.drawable)
        dialog.dismiss()
        ctrl.pause().stop().destroy()
    }
    @Test fun originalSceneViewerUsesZoomableImageAndFitsBounds() {
        val store=Store(RuntimeEnvironment.getApplication())
        store.unlockJilong();store.theme=ThemeChoice.JILONG;store.jilongOutfit=JilongOutfit.TIDE
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val a=ctrl.get()
        a.showJilongArt(JilongLook.TIDE.sceneRes,"碧潮沙湾")
        val dialog=ShadowDialog.getLatestDialog()
        fun find(v: View): JilongZoomImageView? {
            if(v is JilongZoomImageView)return v
            if(v is ViewGroup)for(i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        val viewer=find(dialog.findViewById<View>(android.R.id.content))!!
        assertNotNull(viewer.drawable)
        assertEquals(ImageView.ScaleType.MATRIX,viewer.scaleType)
        viewer.measure(View.MeasureSpec.makeMeasureSpec(280,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(400,View.MeasureSpec.EXACTLY))
        viewer.layout(0,0,280,400)
        viewer.resetFit()
        val bounds=android.graphics.RectF(0f,0f,viewer.drawable.intrinsicWidth.toFloat(),viewer.drawable.intrinsicHeight.toFloat())
        viewer.imageMatrix.mapRect(bounds)
        assertTrue(bounds.width()<=280.1f && bounds.height()<=400.1f)
        dialog.dismiss()
        ctrl.pause().stop().destroy()
    }
}
