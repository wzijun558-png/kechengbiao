package com.coursetable.app.ui

import android.graphics.Bitmap
import android.net.Uri
import com.coursetable.app.engine.JilongOutfit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[32])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class JilongAlternateFilesTest {
    @Test fun validImageIsScopedAndInvalidReplacementKeepsOldImage() {
        val context = RuntimeEnvironment.getApplication()
        val bitmap = Bitmap.createBitmap(24, 32, Bitmap.Config.ARGB_8888)
        val valid = File(context.cacheDir, "variant-test.png")
        valid.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
        assertTrue(JilongAlternateFiles.importImage(context, JilongOutfit.SCHOLAR, Uri.fromFile(valid)))
        assertNull(JilongAlternateFiles.read(context, JilongOutfit.WITCH))
        val invalid = File(context.cacheDir, "variant-invalid.png").apply { writeText("bad image") }
        assertFalse(JilongAlternateFiles.importImage(context, JilongOutfit.SCHOLAR, Uri.fromFile(invalid)))
        val retained = JilongAlternateFiles.read(context, JilongOutfit.SCHOLAR)!!
        assertEquals(24, retained.width)
        assertEquals(32, retained.height)
        retained.recycle()
        assertFalse(JilongAlternateFiles.importImage(context, JilongOutfit.TIDE, Uri.fromFile(valid)))
    }
}
