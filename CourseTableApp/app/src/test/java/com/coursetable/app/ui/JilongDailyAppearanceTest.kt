package com.coursetable.app.ui

import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.widget.CheckBox
import android.widget.ImageView
import androidx.appcompat.app.AlertDialog
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.JilongOutfit
import com.coursetable.app.engine.ThemeChoice
import java.time.LocalDate
import kotlin.random.Random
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
@Config(sdk = [32])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class JilongDailyAppearanceTest {
    private fun active() = Store(RuntimeEnvironment.getApplication()).apply {
        unlockJilong()
        theme = ThemeChoice.JILONG
        notifyEnabled = false
    }

    @Test fun bothModesAreGatedAndManualOverrideExpiresAtLocalMidnight() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = Store(ctx)
        assertFalse(store.dailyOutfit)
        assertFalse(store.localDailyOutfit)
        assertTrue(store.localDailyOrder(JilongOutfit.selectable()).isEmpty())
        store.dailyOutfit = false
        store.localDailyOutfit = false
        store.unlockJilong()
        assertFalse(store.dailyOutfit)
        store.theme = ThemeChoice.JILONG
        assertTrue(store.dailyOutfit)
        assertTrue(store.localDailyOutfit)
        val today = LocalDate.now()
        val before = store.publicLook()
        val tomorrow = store.publicLook(today.plusDays(1))
        assertNotEquals(before.outfit, tomorrow.outfit)
        store.selectedDate = today.plusMonths(1)
        assertEquals(before, Store(ctx).publicLook())
        assertEquals(before.alternate, store.jilongAlternate(before.outfit))
        store.setJilongAlternate(before.outfit, !before.alternate)
        assertEquals(before.copy(alternate = !before.alternate), Store(ctx).publicLook())
        store.jilongOutfit = JilongOutfit.OFFICE
        assertEquals(JilongOutfit.OFFICE, Store(ctx).jilongOutfit)
        assertEquals(tomorrow, Store(ctx).publicLook(today.plusDays(1)))
        store.theme = ThemeChoice.DEFAULT
        assertFalse(store.dailyOutfit)
        assertFalse(store.localDailyOutfit)
        assertNull(JilongLook.active(store))
    }

    @Test fun wardrobeCancelDoesNotPinAndConfirmPinsBothOutfitAndArtUntilReenabled() {
        val store = active()
        val picked = store.publicLook()
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = ctrl.get()
        val header = act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        assertEquals(picked.outfit, header.displayedOutfit)
        assertEquals(picked.alternate, header.displayedSource == JilongArtSource.ALTERNATE)
        fun toggle(button: Int) {
            act.showJilongWardrobe()
            val chooser = ShadowDialog.getLatestDialog() as AlertDialog
            val check = chooser.findViewById<CheckBox>(R.id.wardrobeDaily)!!
            assertEquals(store.dailyOutfit, check.isChecked)
            val original = check.isChecked
            check.performClick()
            assertNotEquals(original, check.isChecked)
            assertTrue(chooser.getButton(button).performClick())
            // AlertController posts the button callback and the dismissal to the main looper.
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(chooser.isShowing)
        }
        toggle(AlertDialog.BUTTON_NEGATIVE)
        assertTrue(store.dailyOutfit)
        toggle(AlertDialog.BUTTON_POSITIVE)
        assertFalse(store.dailyOutfit)
        assertTrue(store.localDailyOutfit)
        assertEquals(picked, store.publicLook())
        assertEquals(picked, Store(RuntimeEnvironment.getApplication()).publicLook(LocalDate.now().plusDays(77)))
        toggle(AlertDialog.BUTTON_POSITIVE)
        assertTrue(store.dailyOutfit)
        assertEquals(picked, store.publicLook())
        assertEquals(picked.outfit, header.displayedOutfit)
        assertEquals(picked.alternate, header.displayedSource == JilongArtSource.ALTERNATE)
        ctrl.pause().stop().destroy()
    }

    @Test fun allThirtyThreePairsAreUniqueSquareTransparentAndStayWithTheRightCostume() {
        val resources = RuntimeEnvironment.getApplication().resources
        val bases = JilongLook.values().map { it.chibiRes } + R.drawable.jilong_chibi_sleep
        val used = mutableSetOf<Int>()
        val random = Random(2517)
        for (base in bases) {
            val picks = List(64) { JilongPoses.pick(base, random) }.toSet()
            assertTrue(base in picks)
            val second = picks.single { it != base }
            assertEquals(resources.getResourceEntryName(base) + "_pose2", resources.getResourceEntryName(second))
            assertTrue(used.add(base))
            assertTrue(used.add(second))
            val bitmap = BitmapFactory.decodeResource(resources, second)
            assertEquals(512, bitmap.width)
            assertEquals(512, bitmap.height)
            assertTrue(bitmap.hasAlpha())
            assertEquals(0, bitmap.getPixel(0, 0) ushr 24)
            bitmap.recycle()
        }
        assertEquals(66, used.size)
    }

    @Test fun redrawingAndZoomingPreserveThePoseAlreadyOnScreen() {
        active().jilongOutfit = JilongOutfit.WITCH
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = ctrl.get()
        val header = act.findViewById<ImageView>(R.id.jilongHeaderChibi)
        val binding = header.getTag(R.id.jilongPose)
        assertNotNull(binding)
        repeat(4) { act.refreshDailyCaption() }
        assertSame(binding, header.getTag(R.id.jilongPose))
        assertTrue(header.performClick())
        val viewer = ShadowDialog.getLatestDialog()
        val full = viewer.findViewById<ImageView>(R.id.jilongFullArtImage)
        val original = (header.drawable as BitmapDrawable).bitmap
        assertTrue(original.sameAs((full.drawable as BitmapDrawable).bitmap))
        viewer.dismiss()
        ctrl.pause().resume()
        assertNotSame(binding, header.getTag(R.id.jilongPose))
        ctrl.pause().stop().destroy()
    }
}
