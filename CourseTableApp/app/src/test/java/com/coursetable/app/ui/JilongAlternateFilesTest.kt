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
    @Test fun legacyMigrationAndDeleteStayIsolatedAndPreserveBytes() {
        val ctx=RuntimeEnvironment.getApplication()
        val old=File(File(ctx.filesDir,"wardrobe_variants").apply { mkdirs() },"SCHOLAR.img")
        val b=Bitmap.createBitmap(18,24,Bitmap.Config.ARGB_8888)
        old.outputStream().use { assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,it)) };b.recycle()
        val original=old.readBytes()
        JilongAlternateFiles.migrate(ctx)
        val migrated=File(ctx.noBackupFilesDir,"wardrobe_variants/SCHOLAR.img")
        assertTrue(migrated.exists())
        assertArrayEquals(original,migrated.readBytes())
        assertFalse(old.exists())
        assertTrue(JilongAlternateFiles.hasImage(ctx,JilongOutfit.SCHOLAR))
        assertTrue(JilongAlternateFiles.delete(ctx,JilongOutfit.SCHOLAR))
        assertFalse(JilongAlternateFiles.hasImage(ctx,JilongOutfit.SCHOLAR))
    }

    @Test fun batchChecksAllSlotsAndPreservesExistingImages() {
        val ctx = RuntimeEnvironment.getApplication()
        val file = File(ctx.cacheDir, "batch.zip")
        val bitmap = Bitmap.createBitmap(12, 10, Bitmap.Config.ARGB_8888)
        fun writePack(last: Int) {
            java.util.zip.ZipOutputStream(file.outputStream()).use { zip ->
                for (i in 0..last) {
                    zip.putNextEntry(java.util.zip.ZipEntry("set/" + i.toString().padStart(2,'0') + "_sample.png"))
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, zip))
                    zip.closeEntry()
                }
            }
        }
        JilongOutfit.selectable().forEach { JilongAlternateFiles.delete(ctx, it) }
        writePack(29)
        assertEquals(-1, JilongAlternateFiles.importBatch(ctx, Uri.fromFile(file)))
        assertFalse(JilongAlternateFiles.hasImage(ctx, JilongOutfit.SCHOLAR))
        writePack(30)
        assertEquals(31, JilongAlternateFiles.importBatch(ctx, Uri.fromFile(file)))
        assertEquals(0, JilongAlternateFiles.importBatch(ctx, Uri.fromFile(file)))
        JilongOutfit.selectable().forEach {
            assertTrue(JilongAlternateFiles.hasImage(ctx, it))
            JilongAlternateFiles.delete(ctx, it)
        }
        bitmap.recycle()
    }
}
