package com.coursetable.app.ui

import android.content.DialogInterface
import android.os.Looper
import org.robolectric.Shadows.shadowOf
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.RadioButton
import androidx.appcompat.app.AlertDialog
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
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class WardrobeActivityTest {
    @Test fun wardrobeIsLockedAndOnlyExclusiveThemeCanChangePreference() {
        val store=Store(RuntimeEnvironment.getApplication())
        store.jilongOutfit=JilongOutfit.GOWN
        assertEquals(JilongOutfit.SCHOLAR,store.jilongOutfit)
        store.unlockJilong()
        store.theme=ThemeChoice.LILAC
        store.jilongOutfit=JilongOutfit.GOWN
        assertEquals(JilongOutfit.SCHOLAR,store.jilongOutfit)
        val normal=Robolectric.buildActivity(MainActivity::class.java).setup()
        val ornament=normal.get().findViewById<ImageView>(R.id.jilongOrnament)
        assertFalse(ornament.isClickable)
        assertNull(ornament.drawable)
        normal.pause().stop().destroy()
        store.theme=ThemeChoice.JILONG
        store.jilongOutfit=JilongOutfit.SWIMWEAR
        assertEquals(JilongOutfit.SWIMWEAR,Store(RuntimeEnvironment.getApplication()).jilongOutfit)
        store.theme=ThemeChoice.DEFAULT
        store.jilongOutfit=JilongOutfit.GOWN
        assertEquals(JilongOutfit.SWIMWEAR,store.jilongOutfit)
    }

    @Test fun starOpensPreviewCancelDoesNotChangeConfirmPersists() {
        val store=Store(RuntimeEnvironment.getApplication())
        store.unlockJilong()
        store.theme=ThemeChoice.JILONG
        store.jilongOutfit=JilongOutfit.SCHOLAR
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=controller.get()
        val ornament=act.findViewById<ImageView>(R.id.jilongOrnament)
        val header=act.findViewById<ImageView>(R.id.jilongHeaderImage)
        assertTrue(ornament.isClickable)
        assertTrue(header.contentDescription.toString().contains("原装"))
        assertTrue(ornament.performClick())
        var dialog=ShadowDialog.getLatestDialog() as AlertDialog
        assertEquals(JilongOutfit.SWIMWEAR.title,dialog.findViewById<RadioButton>(R.id.wardrobeSwimwear)!!.text.toString())
        assertEquals(JilongOutfit.PREPPY.title,dialog.findViewById<RadioButton>(R.id.wardrobePreppy)!!.text.toString())
        dialog.findViewById<RadioGroup>(R.id.wardrobeOptions)!!.check(R.id.wardrobeGown)
        val preview=dialog.findViewById<ImageView>(R.id.wardrobePreview)!!
        assertNotNull(preview.drawable)
        assertTrue(preview.contentDescription.toString().contains("礼服"))
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(JilongOutfit.SCHOLAR,store.jilongOutfit)
        assertTrue(ornament.performClick())
        dialog=ShadowDialog.getLatestDialog() as AlertDialog
        dialog.findViewById<RadioGroup>(R.id.wardrobeOptions)!!.check(R.id.wardrobeGown)
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(JilongOutfit.GOWN,Store(RuntimeEnvironment.getApplication()).jilongOutfit)
        assertTrue(header.contentDescription.toString().contains("礼服"))
        assertNotNull(header.drawable)
        // 换装会重建全局 Material 主题；旧实例上的图片也已立即更新。
        val resumed=Robolectric.buildActivity(MainActivity::class.java).setup()
        val scene=JilongLook.of(JilongOutfit.GOWN)
        assertEquals(scene,resumed.get().findViewById<android.view.View>(R.id.jilongSceneBorder).background.let { (it as JilongFrameDrawable).look })
        resumed.pause().stop().destroy()
    }
}
