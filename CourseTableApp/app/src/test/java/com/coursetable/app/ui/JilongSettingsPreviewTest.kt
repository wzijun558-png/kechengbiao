package com.coursetable.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[32],qualifiers="w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class JilongSettingsPreviewTest {
    @Test fun settingsShowsMatchingChibiAndAccessibleWardrobe() {
        val store = Store(RuntimeEnvironment.getApplication())
        store.unlockJilong(); store.theme = ThemeChoice.JILONG
        store.notifyEnabled=false
        for (outfit in listOf(JilongOutfit.SCHOLAR, JilongOutfit.OFFICE)) {
            store.jilongOutfit=outfit
            val controller=Robolectric.buildActivity(MainActivity::class.java).setup()
            val activity=controller.get()
            activity.openSettings()
            activity.supportFragmentManager.executePendingTransactions()
            shadowOf(android.os.Looper.getMainLooper()).idle()
            val portrait=activity.findViewById<ImageView>(R.id.settingsJilongPortrait)
            assertEquals("Q版霁珑 · "+outfit.title, portrait.contentDescription.toString())
            assertNotNull(portrait.drawable)
            val root=activity.findViewById<View>(android.R.id.content)
            val density=root.resources.displayMetrics.density
            val w=(360*density).toInt();val h=(780*density).toInt()
            root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
            root.layout(0,0,w,h)
            assertTrue(portrait.width >= (130*density).toInt())
            val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            val folder=File("build/jilong-previews").apply {mkdirs()}
            File(folder,"settings-"+outfit.name.lowercase()+".png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            bitmap.recycle()
            assertTrue(activity.findViewById<View>(R.id.settingsJilongWardrobe).performClick())
            val dialog=ShadowDialog.getLatestDialog()
            assertNotNull(dialog.findViewById<View>(R.id.wardrobeLightButton))
            dialog.dismiss()
            controller.pause().stop().destroy()
        }
    }
}
