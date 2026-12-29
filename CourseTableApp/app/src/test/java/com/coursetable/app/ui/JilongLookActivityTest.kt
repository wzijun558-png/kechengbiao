package com.coursetable.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.Spinner
import com.coursetable.app.engine.JilongWardrobeGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.ColorUtils
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.JilongOutfit
import com.coursetable.app.engine.ThemeChoice
import com.google.android.material.color.MaterialColors
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], qualifiers = "w320dp-h480dp")
class JilongLookActivityTest {
    @Test fun eachLookHasIndependentThemeSceneMotifAndReadableCards() {
        val looks=JilongLook.values().toList()
        assertEquals(32,looks.size)
        assertEquals(32,looks.map { it.themeRes }.distinct().size)
        assertEquals(32,looks.map { it.bannerRes }.distinct().size)
        assertEquals(32,looks.map { it.sceneRes }.distinct().size)
        assertEquals(32,looks.map { Triple(it.frame,it.accent,it.motif) }.distinct().size)
        assertEquals(20,looks.drop(12).map { it.chibiRes }.distinct().size)
        assertEquals(31,looks.filter { it.outfit in JilongOutfit.selectable() }.map { it.chibiRes }.distinct().size)
        assertEquals(32,looks.map { CourseStyle.mainColorOf(0,it) }.distinct().size)
        for (look in looks) {
            val context=ContextThemeWrapper(RuntimeEnvironment.getApplication(),look.themeRes)
            val primary=MaterialColors.getColor(context,com.google.android.material.R.attr.colorPrimary,0)
            val onPrimary=MaterialColors.getColor(context,com.google.android.material.R.attr.colorOnPrimary,0)
            val surface=MaterialColors.getColor(context,com.google.android.material.R.attr.colorSurface,0)
            assertEquals(look.primary,primary)
            assertEquals(look.surface,surface)
            assertTrue("toolbar " + look.name,ColorUtils.calculateContrast(onPrimary,primary)>=4.5)
            for (index in 0..19) {
                val color=CourseStyle.bgColorOf(index,look)
                assertTrue("card text " + look.name,ColorUtils.calculateContrast(Color.rgb(28,36,51),color)>=4.5)
                assertTrue("card detail " + look.name,ColorUtils.calculateContrast(Color.rgb(90,100,116),color)>=4.5)
            }
            assertEquals(8,(0..7).map { CourseStyle.mainColorOf(it,look) }.distinct().size)
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun decorativeFrameHasTransparentCenterAndCompactContentInset() {
        val store=Store(RuntimeEnvironment.getApplication())
        store.unlockJilong();store.theme=ThemeChoice.JILONG;store.jilongOutfit=JilongOutfit.QIPAO
        store.notifyEnabled=false
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=ctrl.get()
        val frame=act.findViewById<View>(R.id.jilongSceneBorder)
        val container=act.findViewById<View>(R.id.container)
        val margin=(container.layoutParams as FrameLayout.LayoutParams).leftMargin
        assertTrue(margin>=8*act.resources.displayMetrics.density)
        assertFalse(frame.isClickable)
        assertEquals(View.VISIBLE,frame.visibility)
        val frameArt=frame.background as JilongFrameDrawable
        assertEquals(JilongLook.QIPAO,frameArt.look)
        val bitmap=Bitmap.createBitmap(320,220,Bitmap.Config.ARGB_8888)
        frameArt.setBounds(0,0,bitmap.width,bitmap.height)
        frameArt.draw(Canvas(bitmap))
        assertEquals(0,Color.alpha(bitmap.getPixel(160,110)))
        assertTrue(Color.alpha(bitmap.getPixel(1,10))>0)
        bitmap.recycle()
        ctrl.pause().stop().destroy()
    }

    @Test fun allThirtyTwoRadioOptionsReachableAndConfirmedLookReloadsOnNewActivity() {
        val store=Store(RuntimeEnvironment.getApplication())
        store.unlockJilong(); store.theme=ThemeChoice.JILONG;store.jilongOutfit=JilongOutfit.SCHOLAR
        store.notifyEnabled=false
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=ctrl.get()
        assertTrue(act.findViewById<View>(R.id.jilongOrnament).performClick())
        val dialog=ShadowDialog.getLatestDialog() as AlertDialog
        val radio=dialog.findViewById<RadioGroup>(R.id.wardrobeOptions)!!
        assertEquals(31,radio.childCount)
        val scroll=dialog.findViewById<ScrollView>(R.id.wardrobeScroll)!!
        // 显式测量短屏窗口，证明扩展的选项依然通过 ScrollView 到达而不是被裁掉。
        val density=act.resources.displayMetrics.density
        val width=(270*density).toInt()
        val height=(200*density).toInt()
        scroll.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY))
        scroll.layout(0,0,width,height)
        assertTrue(scroll.getChildAt(0).height>scroll.height)
        val category=dialog.findViewById<Spinner>(R.id.wardrobeCategory)!!
        category.setSelection(JilongWardrobeGroup.WEDDING.ordinal)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(4,(0 until radio.childCount).count { radio.getChildAt(it).visibility==View.VISIBLE })
        category.setSelection(JilongWardrobeGroup.ALL.ordinal)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(31,(0 until radio.childCount).count { radio.getChildAt(it).visibility==View.VISIBLE })
        val ids=(0 until radio.childCount).map { radio.getChildAt(it).id }
        val preview=dialog.findViewById<ImageView>(R.id.wardrobePreview)!!
        for((i,id) in ids.withIndex()) {
            assertEquals(JilongOutfit.selectable()[i].title,dialog.findViewById<RadioButton>(id)!!.text.toString())
            radio.check(id)
            assertTrue(preview.contentDescription.toString().contains(JilongOutfit.selectable()[i].title))
            assertNotNull(preview.drawable)
        }
        assertEquals(JilongOutfit.SCHOLAR,store.jilongOutfit)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(JilongOutfit.SCHOLAR_NEW,Store(RuntimeEnvironment.getApplication()).jilongOutfit)
        val next=Robolectric.buildActivity(MainActivity::class.java).setup()
        val a=next.get()
        assertEquals(JilongLook.SCHOLAR_NEW,(a.findViewById<View>(R.id.jilongSceneBorder).background as JilongFrameDrawable).look)
        assertEquals(JilongLook.SCHOLAR_NEW.primary,(a.findViewById<View>(R.id.toolbar).background as ColorDrawable).color)
        assertTrue(a.findViewById<ImageView>(R.id.jilongHeaderImage).contentDescription.toString().contains("白金贤者"))
        assertNotNull(a.findViewById<ImageView>(R.id.jilongScene).drawable)
        next.pause().stop().destroy()
        store.theme=ThemeChoice.MINT
        assertNull(JilongLook.active(store))
        val normal=Robolectric.buildActivity(MainActivity::class.java).setup()
        assertEquals(View.GONE,normal.get().findViewById<View>(R.id.jilongSceneBorder).visibility)
        assertNull(normal.get().findViewById<ImageView>(R.id.jilongScene).drawable)
        assertEquals(0,(normal.get().findViewById<View>(R.id.container).layoutParams as FrameLayout.LayoutParams).leftMargin)
        normal.pause().stop().destroy()
    }
}

