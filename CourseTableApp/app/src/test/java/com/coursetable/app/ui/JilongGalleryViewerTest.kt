package com.coursetable.app.ui

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.JilongOutfit
import com.coursetable.app.engine.ThemeChoice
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
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[32],qualifiers="w360dp-h780dp-xhdpi")
class JilongGalleryViewerTest {
    private fun touch(view:View,action:Int,x:Float=8f,y:Float=8f) {
        val now=SystemClock.uptimeMillis()
        val e=MotionEvent.obtain(now,now,action,x,y,0)
        view.dispatchTouchEvent(e);e.recycle()
    }
    private fun waitMs(ms:Long)=shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun original(image:ImageView)=image.drawable.intrinsicWidth>image.drawable.intrinsicHeight
    private fun capture(dialog:Dialog,name:String) {
        val output=File("build/jilong-viewer-check").apply{mkdirs()}
        val root=dialog.findViewById<View>(android.R.id.content)
        val density=root.resources.displayMetrics.density
        val w=(360*density).toInt();val h=(780*density).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
        root.layout(0,0,w,h)
        val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File(output,name).outputStream().use{assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}
        bitmap.recycle()
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun viewerContinuousActionTogglesOnlyAfterThresholdAndRestoresEveryOpen() {
        val store=Store(RuntimeEnvironment.getApplication())
        store.unlockJilong();store.theme=ThemeChoice.JILONG;store.jilongOutfit=JilongOutfit.WEDDING_CHINESE
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=ctrl.get()
        act.showJilongArt(JilongLook.WEDDING_CHINESE.bannerRes,"凤栖·中式嫁衣")
        val dialog=ShadowDialog.getLatestDialog()
        val jade=dialog.findViewById<View>(R.id.jilongGalleryJade)
        val full=dialog.findViewById<ImageView>(R.id.jilongFullArtImage)
        assertNotNull(jade);assertTrue(original(full))
        val toggle=dialog.findViewById<View>(R.id.jilongArtVariant)
        assertTrue(toggle.performClick());assertFalse(original(full))
        assertTrue(toggle.performClick());assertTrue(original(full))
        capture(dialog,"viewer-chinese-a.png")
        touch(jade,MotionEvent.ACTION_DOWN);waitMs(1800);assertTrue(original(full))
        touch(jade,MotionEvent.ACTION_UP);waitMs(2500);assertTrue(original(full))
        touch(jade,MotionEvent.ACTION_DOWN);waitMs(900)
        touch(jade,MotionEvent.ACTION_MOVE,140f,140f);waitMs(1600);assertTrue(original(full))
        touch(jade,MotionEvent.ACTION_UP)
        touch(jade,MotionEvent.ACTION_DOWN);waitMs(1999);assertTrue(original(full))
        waitMs(1);assertFalse(original(full))
        waitMs(2500);assertFalse(original(full))
        touch(jade,MotionEvent.ACTION_UP)
        capture(dialog,"viewer-chinese-b.png")
        touch(jade,MotionEvent.ACTION_DOWN);waitMs(2000);assertTrue(original(full))
        touch(jade,MotionEvent.ACTION_UP)
        touch(jade,MotionEvent.ACTION_DOWN);waitMs(2000);assertFalse(original(full))
        touch(jade,MotionEvent.ACTION_UP)
        assertEquals(JilongOutfit.WEDDING_CHINESE,store.jilongOutfit)
        dialog.dismiss()
        act.showJilongArt(JilongLook.WEDDING_CHINESE.bannerRes,"凤栖·中式嫁衣")
        val reopened=ShadowDialog.getLatestDialog()
        assertTrue(original(reopened.findViewById<ImageView>(R.id.jilongFullArtImage)))
        reopened.dismiss()
        ctrl.pause().stop().destroy()
    }

    @Test fun previewedOutfitCanSwitchButSceneArtHasNoVariantControl() {
        val store=Store(RuntimeEnvironment.getApplication())
        val ordinary=Robolectric.buildActivity(MainActivity::class.java).setup()
        assertFalse(ordinary.get().findViewById<View>(R.id.jilongOrnament).isClickable)
        ordinary.pause().stop().destroy()
        store.unlockJilong();store.theme=ThemeChoice.JILONG;store.jilongOutfit=JilongOutfit.WEDDING_WHITE
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=ctrl.get()
        act.showJilongArt(JilongLook.WEDDING_CHINESE.bannerRes,"普通预览")
        var dialog=ShadowDialog.getLatestDialog()
        assertNotNull(dialog.findViewById<View>(R.id.jilongArtVariant));dialog.dismiss()
        store.jilongOutfit=JilongOutfit.WEDDING_CHINESE
        act.showJilongArt(JilongLook.WEDDING_CHINESE.sceneRes,"普通场景")
        dialog=ShadowDialog.getLatestDialog()
        assertNull(dialog.findViewById<View>(R.id.jilongGalleryJade));dialog.dismiss()
        ctrl.pause().stop().destroy()
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun allAvailableViewerAlternatesRemainScopedToTheirOwnOriginalArt() {
        val ctx=RuntimeEnvironment.getApplication()
        val store=Store(ctx)
        store.unlockJilong();store.theme=ThemeChoice.JILONG
        val looks=JilongLook.values()
        assertEquals(32,looks.map { it.outfit.name }.distinct().size)
        val available=looks.filter { it.galleryAlternate(ctx)!=0 }
        assertEquals(ctx.resources.getInteger(R.integer.jilong_gallery_count),available.size)
        assertTrue(available.containsAll(listOf(JilongLook.WEDDING_WHITE,JilongLook.WEDDING_CHINESE,JilongLook.WEDDING_STAR,JilongLook.WEDDING_BLACK)))
        store.jilongOutfit=JilongOutfit.WEDDING_CHINESE
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val a=ctrl.get()
        for (look in looks.filter { it.outfit in JilongOutfit.selectable() }) {
            store.jilongOutfit=look.outfit
            a.showJilongArt(look.bannerRes,look.outfit.title)
            val dialog=ShadowDialog.getLatestDialog()
            val full=dialog.findViewById<ImageView>(R.id.jilongFullArtImage)
            assertTrue(original(full))
            val jade=dialog.findViewById<View>(R.id.jilongGalleryJade)
            if(look in available) {
                assertNotNull(jade)
                val name=look.outfit.name.lowercase()
                val sample=(look.outfit.name.startsWith("WEDDING_") && look!=JilongLook.WEDDING_CHINESE) || look in listOf(JilongLook.IVORY_QIPAO,JilongLook.INK_QIPAO,JilongLook.STARSHIP,JilongLook.SCHOLAR_NEW)
                if(sample) capture(dialog,"viewer-"+name+"-a.png")
                touch(jade,MotionEvent.ACTION_DOWN);waitMs(2000);assertFalse(original(full))
                touch(jade,MotionEvent.ACTION_UP)
                if(sample) capture(dialog,"viewer-"+name+"-b.png")
                touch(jade,MotionEvent.ACTION_DOWN);waitMs(2000);assertTrue(original(full))
                touch(jade,MotionEvent.ACTION_UP)
                assertEquals(look.outfit,store.jilongOutfit)
            } else assertNull(jade)
            dialog.dismiss()
        }
        ctrl.pause().stop().destroy()
    }
}

