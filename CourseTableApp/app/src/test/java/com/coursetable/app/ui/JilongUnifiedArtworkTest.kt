package com.coursetable.app.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.RadioGroup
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[32], qualifiers="w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class JilongUnifiedArtworkTest {
    private fun setupStore(): Store = Store(RuntimeEnvironment.getApplication()).apply {
        unlockJilong(); theme=ThemeChoice.JILONG; jilongOutfit=JilongOutfit.SCHOLAR; notifyEnabled=false
    }

    private fun layout(view: View, width: Int, height: Int? = null) {
        view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height ?: 0,if(height==null) View.MeasureSpec.UNSPECIFIED else View.MeasureSpec.EXACTLY))
        view.layout(0,0,view.measuredWidth,view.measuredHeight)
    }

    private fun assertGeometry(view: JilongThemeArtView, safe: Boolean) {
        val d = view.drawable
        assertNotNull(d)
        val r = view.artworkRect()
        assertTrue("complete image inside frame", r.left>=-.01f && r.top>=-.01f &&
            r.right<=view.width+.01f && r.bottom<=view.height+.01f)
        assertTrue("no distortion", abs(r.width()/r.height()-d.intrinsicWidth.toFloat()/d.intrinsicHeight)<.002f)
        if(safe) assertTrue("avoid text strip",r.left>=view.width*.5f-.01f)
    }

    @Test fun everySelectableOriginalAlternateUsesStableGeometryAndIndependentPreference() {
        val store=setupStore()
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity=controller.get()
        val header=activity.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        activity.showJilongWardrobe()
        val dialog=ShadowDialog.getLatestDialog() as AlertDialog
        val radio=dialog.findViewById<RadioGroup>(R.id.wardrobeOptions)!!
        val preview=dialog.findViewById<JilongThemeArtView>(R.id.wardrobePreview)!!
        val original=dialog.findViewById<Button>(R.id.wardrobeOriginalButton)!!
        val alternate=dialog.findViewById<Button>(R.id.wardrobeLightButton)!!
        val outfits=JilongOutfit.selectable()
        assertEquals(31,outfits.size)
        assertEquals(31,radio.childCount)
        for((index,outfit) in outfits.withIndex()) {
            val look=JilongLook.of(outfit)
            radio.check(radio.getChildAt(index).id)
            assertTrue(original.performClick())
            activity.bindJilongArtwork(header,look)
            layout(header,608); layout(preview,608)
            val height=header.height
            assertEquals(height,preview.height)
            assertEquals(JilongArtSource.ORIGINAL,header.displayedSource)
            assertEquals(look.bannerRes,header.displayedResource)
            assertEquals(outfit,preview.displayedOutfit)
            assertGeometry(header,false);assertGeometry(preview,false)
            val originalRect = header.artworkRect()
            val originalRatio = header.drawable.intrinsicWidth.toFloat()/header.drawable.intrinsicHeight
            assertTrue(alternate.performClick())
            activity.bindJilongArtwork(header,look)
            layout(header,608);layout(preview,608)
            assertEquals(JilongArtSource.ALTERNATE,header.displayedSource)
            assertEquals(JilongArtSource.ALTERNATE,preview.displayedSource)
            assertEquals(height,header.height);assertEquals(height,preview.height)
            val expandedId=look.themeAlternateBanner(activity)
            assertNotEquals("missing wide theme banner for "+outfit.name,0,expandedId)
            assertEquals(expandedId,header.displayedResource)
            assertEquals(expandedId,preview.displayedResource)
            val focus = requireNotNull(AlternateFraming.windowFor(outfit,1440,480))
            assertTrue(Rect(0,0,1440,480).contains(focus))
            assertEquals(3 * focus.height(), focus.width())
            assertTrue(focus.height() in 200..270)
            assertTrue(header.focusedAlternate && preview.focusedAlternate)
            assertEquals(header.artworkRect(),preview.artworkRect())
            assertEquals(originalRect,header.artworkRect())
            assertEquals(originalRatio,header.drawable.intrinsicWidth.toFloat()/header.drawable.intrinsicHeight,.001f)
            assertGeometry(header,false);assertGeometry(preview,false)
            assertTrue(Store(RuntimeEnvironment.getApplication()).jilongAlternate(outfit))
            assertEquals(look.sceneRes, JilongLook.of(outfit).sceneRes)
            assertEquals(look.chibiRes,JilongLook.of(outfit).chibiRes)
            // No picture capture here: this validates every actual resource without publishing it.
        }
        assertFalse(store.jilongAlternate(JilongOutfit.TIDE))
        assertEquals(0,JilongLook.TIDE.themeAlternateBanner(activity))
        store.setJilongAlternate(JilongOutfit.SCHOLAR,false)
        assertFalse(store.jilongAlternate(JilongOutfit.SCHOLAR))
        assertTrue(store.jilongAlternate(JilongOutfit.WEDDING_WHITE))
        dialog.dismiss()
        controller.pause().stop().destroy()
    }

    @Test fun all31LandscapeResourcesMatchOriginalAndKeepVerticalGalleryKeys() {
        val ctx=RuntimeEnvironment.getApplication()
        val resources=ctx.resources
        val ids=JilongOutfit.selectable().map { outfit ->
            val look=JilongLook.of(outfit)
            val expanded=look.themeAlternateBanner(ctx)
            val vertical=look.galleryAlternate(ctx)
            assertNotEquals("missing expanded asset "+outfit.name,0,expanded)
            assertNotEquals(0,vertical)
            assertNotEquals(expanded,vertical)
            val stem="jilong_"+outfit.name.lowercase(java.util.Locale.ROOT)
            assertEquals(stem+"_light_banner",resources.getResourceEntryName(expanded))
            assertEquals(stem+"_light",resources.getResourceEntryName(vertical))
            val original=ctx.getDrawable(look.bannerRes)!!
            val portrait=ctx.getDrawable(vertical)!!
            val wide=ctx.getDrawable(expanded)!!
            assertEquals(720,portrait.intrinsicWidth)
            assertEquals(960,portrait.intrinsicHeight)
            assertEquals(original.intrinsicWidth.toFloat()/original.intrinsicHeight,
                wide.intrinsicWidth.toFloat()/wide.intrinsicHeight,.001f)
            assertTrue(wide.intrinsicWidth > wide.intrinsicHeight)
            expanded
        }
        assertEquals(31,ids.distinct().size)
        assertEquals(0,JilongLook.TIDE.themeAlternateBanner(ctx))
    }

    @Test fun missingOrWrongRatioExpandedResourceFallsBackToOriginalVerticalVariant() {
        val ctx=RuntimeEnvironment.getApplication()
        val look=JilongLook.SCHOLAR
        val ratio=3f
        val expected=look.galleryAlternate(ctx)
        val absent=JilongThemeArtView.resolveThemeAlternate(ctx,look,ratio,0)!!
        assertEquals(expected,absent.first)
        assertEquals(720,absent.second.intrinsicWidth)
        assertEquals(960,absent.second.intrinsicHeight)
        val mismatched=JilongThemeArtView.resolveThemeAlternate(ctx,look,ratio,look.chibiRes)!!
        assertEquals(expected,mismatched.first)
        assertTrue(mismatched.second.intrinsicHeight>mismatched.second.intrinsicWidth)
    }

    @Test fun actualHeaderAndSettingsSwitchImmediatelyAndRestoreAfterRestart() {
        val store=setupStore()
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=ctrl.get()
        act.openSettings();act.supportFragmentManager.executePendingTransactions()
        val settings=act.findViewById<JilongThemeArtView>(R.id.settingsJilongArtwork)
        val q=act.findViewById<ImageView>(R.id.settingsJilongPortrait)
        val scene=act.findViewById<ImageView>(R.id.jilongScene)
        val beforeQ=q.drawable
        val beforeScene=scene.drawable
        act.showJilongWardrobe()
        val dialog=ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(dialog.findViewById<Button>(R.id.wardrobeLightButton)!!.performClick())
        val header=act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        assertEquals(JilongArtSource.ALTERNATE,header.displayedSource)
        assertEquals(JilongArtSource.ALTERNATE,settings.displayedSource)
        assertEquals(JilongLook.SCHOLAR.themeAlternateBanner(act),header.displayedResource)
        assertEquals(header.displayedResource,settings.displayedResource)
        assertTrue(header.focusedAlternate && settings.focusedAlternate)
        val framing = dialog.findViewById<Button>(R.id.wardrobeFraming)!!
        val preview = dialog.findViewById<JilongThemeArtView>(R.id.wardrobePreview)!!
        assertTrue(framing.performClick())
        assertFalse(header.focusedAlternate || settings.focusedAlternate || preview.focusedAlternate)
        assertTrue(store.jilongPanorama(JilongOutfit.SCHOLAR))
        assertFalse(store.jilongPanorama(JilongOutfit.OFFICE))
        assertEquals("切近景", framing.text.toString())
        assertSame(beforeQ,q.drawable);assertSame(beforeScene,scene.drawable)
        assertTrue(dialog.findViewById<JilongThemeArtView>(R.id.wardrobePreview)!!.performClick())
        val full = ShadowDialog.getLatestDialog()
        val artwork = full.findViewById<ImageView>(R.id.jilongFullArtImage)
        assertTrue(artwork.drawable.intrinsicHeight > artwork.drawable.intrinsicWidth)
        assertEquals(720,artwork.drawable.intrinsicWidth)
        assertEquals(960,artwork.drawable.intrinsicHeight)
        assertTrue(artwork.contentDescription.toString().contains("异画"))
        full.dismiss()
        dialog.dismiss();ctrl.pause().stop().destroy()
        val next=Robolectric.buildActivity(MainActivity::class.java).setup()
        assertEquals(JilongArtSource.ALTERNATE,next.get().findViewById<JilongThemeArtView>(R.id.jilongHeaderImage).displayedSource)
        assertFalse(next.get().findViewById<JilongThemeArtView>(R.id.jilongHeaderImage).focusedAlternate)
        next.pause().stop().destroy()
        assertTrue(store.jilongAlternate(JilongOutfit.SCHOLAR))
    }

    private fun fixture(width: Int,height: Int): Bitmap = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888).apply {
        val canvas=Canvas(this)
        canvas.drawColor(Color.rgb(25,93,108))
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.rgb(219,189,112) }
        canvas.drawCircle(width*.5f,height*.24f,height*.16f,paint)
        paint.color=Color.rgb(133,104,180)
        canvas.drawRoundRect(width*.18f,height*.43f,width*.82f,height*.89f,width*.05f,width*.05f,paint)
    }

    private fun importFixture(outfit: JilongOutfit) {
        val ctx=RuntimeEnvironment.getApplication()
        val f=File(ctx.cacheDir,"neutral-fixture.png")
        val b=fixture(90,120);f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG,100,it) };b.recycle()
        assertTrue(JilongAlternateFiles.importImage(ctx,outfit,Uri.fromFile(f)))
        f.delete()
    }

    @Test fun privateBannersUseTheOriginalFrameForAllOutfits() {
        setupStore()
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val header = ctrl.get().findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        val wide = fixture(1440, 480)
        for (outfit in JilongOutfit.selectable()) {
            val look = JilongLook.of(outfit)
            header.bind(look, JilongArtSource.ORIGINAL)
            layout(header, 720)
            val rect = header.artworkRect()
            val height = header.height
            header.bind(look, JilongArtSource.LOCAL, wide)
            layout(header, 720)
            assertEquals(JilongArtSource.LOCAL, header.displayedSource)
            assertEquals(rect, header.artworkRect())
            assertEquals(height, header.height)
            assertGeometry(header, false)
        }
        header.bind(JilongLook.SCHOLAR, JilongArtSource.ORIGINAL)
        wide.recycle()
        ctrl.pause().stop().destroy()
    }

    @Test fun matteIsRemovedOnlyForThemedDisplayAndOnlyWhenEmpty() {
        setupStore()
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val header = ctrl.get().findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        val look = JilongLook.SCHOLAR
        val wide = fixture(1440, 480)
        val matte = Color.rgb(30, 30, 40)
        val framed = Bitmap.createBitmap(1440, 480, Bitmap.Config.ARGB_8888)
        val bounds = Rect(86, 40, 1353, 462)
        Canvas(framed).apply {
            drawColor(matte)
            drawBitmap(wide, null, bounds, null)
        }
        assertEquals(bounds, JilongThemeArtView.bannerContent(framed, 3f))
        val portrait = fixture(90, 120)
        // Isolated view with generated geometry only; no device media in CI artifacts.
        val output = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        for ((index, bitmap) in listOf(wide, framed, portrait).withIndex()) {
            header.bind(look, JilongArtSource.LOCAL, bitmap)
            layout(header, 720, 240)
            canvas.save()
            canvas.translate(0f, index * 240f)
            header.draw(canvas)
            canvas.restore()
            if (index < 2) {
                assertEquals(720f, header.artworkRect().width(), .01f)
                assertEquals(Color.rgb(25,93,108), output.getPixel(20, index * 240 + 120))
            } else assertGeometry(header, true)
        }
        assertEquals(matte, framed.getPixel(0, 0))
        framed.setPixel(50, 15, Color.WHITE)
        assertNull(JilongThemeArtView.bannerContent(framed, 3f))
        header.bind(look, JilongArtSource.ORIGINAL)
        layout(header, 720, 240)
        assertEquals(720f, header.artworkRect().width(), .01f)
        val folder = File("build/jilong-viewer-check").apply { mkdirs() }
        File(folder, "neutral-wide-framed-portrait.png").outputStream().use {
            assertTrue(output.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        listOf(wide, framed, portrait, output).forEach { it.recycle() }
        ctrl.pause().stop().destroy()
    }

    @Test fun batchChoiceIsSecureAndClosesOnPause() {
        setupStore()
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = ctrl.get()
        authorizeForTest(act, JilongOutfit.SCHOLAR)
        val manager = ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(manager.findViewById<Button>(R.id.localBatch)!!.performClick())
        val choice = ShadowDialog.getLatestDialog() as AlertDialog
        assertNotSame(manager, choice)
        assertTrue(choice.window!!.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        assertEquals("只补空位", choice.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        assertEquals("全部替换", choice.getButton(AlertDialog.BUTTON_NEUTRAL).text.toString())
        ctrl.pause()
        assertFalse(choice.isShowing)
        assertFalse(manager.isShowing)
        ctrl.stop().destroy()
    }

    private fun awaitPreview(manager: AlertDialog): JilongThemeArtView {
        val preview = manager.findViewById<JilongThemeArtView>(R.id.localPreview)!!
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!manager.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled && System.nanoTime() < deadline) {
            Thread.sleep(10)
            shadowOf(android.os.Looper.getMainLooper()).idle()
        }
        assertTrue(manager.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled)
        assertEquals(JilongArtSource.LOCAL,preview.displayedSource)
        return preview
    }

    private fun authorizeForTest(act: MainActivity, outfit: JilongOutfit) {
        // Test the post-device-auth transition deterministically; the OS prompt itself is not simulated.
        MainActivity::class.java.getDeclaredMethod("beginLocalAccess",JilongOutfit::class.java).apply { isAccessible=true }
            .invoke(act,outfit)
        MainActivity::class.java.getDeclaredMethod("showLocalManager",JilongOutfit::class.java).apply { isAccessible=true }
            .invoke(act,outfit)
    }

    @Test fun localImageRequiresSessionAndRestoresSavedPublicChoiceOnLockAndRecreation() {
        val store=setupStore()
        store.setJilongAlternate(JilongOutfit.SCHOLAR,true)
        importFixture(JilongOutfit.SCHOLAR)
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=ctrl.get()
        val header=act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        assertEquals(JilongArtSource.ALTERNATE,header.displayedSource)
        act.openSettings();act.supportFragmentManager.executePendingTransactions()
        val settings=act.findViewById<JilongThemeArtView>(R.id.settingsJilongArtwork)
        authorizeForTest(act,JilongOutfit.SCHOLAR)
        val manager=ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(act.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        assertTrue(manager.window!!.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        awaitPreview(manager)
        assertEquals(JilongArtSource.ALTERNATE,header.displayedSource)
        manager.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertEquals(JilongArtSource.LOCAL,header.displayedSource)
        assertEquals(JilongArtSource.LOCAL,settings.displayedSource)
        act.showSelectedJilongArt(JilongOutfit.SCHOLAR)
        val viewer=ShadowDialog.getLatestDialog()
        assertTrue(viewer.window!!.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        viewer.dismiss()
        act.showJilongWardrobe()
        val wardrobe=ShadowDialog.getLatestDialog() as AlertDialog
        assertEquals(JilongArtSource.LOCAL,awaitPreview(wardrobe).displayedSource)
        assertTrue(wardrobe.window!!.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        ctrl.pause()
        assertFalse(wardrobe.isShowing)
        assertEquals(JilongArtSource.ALTERNATE,header.displayedSource)
        assertEquals(JilongArtSource.ALTERNATE,settings.displayedSource)
        assertTrue(act.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        ctrl.stop().destroy()
        val next=Robolectric.buildActivity(MainActivity::class.java).setup()
        assertEquals(JilongArtSource.ALTERNATE,next.get().findViewById<JilongThemeArtView>(R.id.jilongHeaderImage).displayedSource)
        assertTrue(JilongAlternateFiles.hasImage(RuntimeEnvironment.getApplication(), JilongOutfit.SCHOLAR))
        next.pause().stop().destroy()
    }

    @Test fun unconfiguredDeviceCredentialCannotOpenPrivateManager() {
        setupStore();importFixture(JilongOutfit.SCHOLAR)
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=ctrl.get()
        val keyguard=act.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        assertFalse(keyguard.isDeviceSecure)
        act.showJilongWardrobe()
        val wardrobe=ShadowDialog.getLatestDialog() as AlertDialog
        assertNull(wardrobe.findViewById<View>(R.id.localPreview))
        assertNull(wardrobe.findViewById<View>(R.id.localImport))
        val star = wardrobe.findViewById<View>(R.id.wardrobeStar)!!
        star.performClick()
        assertSame(wardrobe,ShadowDialog.getLatestDialog())
        assertTrue(star.performLongClick())
        val blocked=ShadowDialog.getLatestDialog() as AlertDialog
        assertNotSame(wardrobe,blocked)
        assertNull(blocked.listView)
        assertEquals(JilongArtSource.ORIGINAL,act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage).displayedSource)
        blocked.dismiss();wardrobe.dismiss();ctrl.pause().stop().destroy()
    }

    @Test fun missingLocalAndRemovedLocalReturnToOriginal() {
        setupStore()
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=ctrl.get()
        val header=act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        authorizeForTest(act,JilongOutfit.SCHOLAR)
        var manager=ShadowDialog.getLatestDialog() as AlertDialog
        assertFalse(manager.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled)
        assertFalse(manager.findViewById<View>(R.id.localNext)!!.isEnabled)
        assertEquals(JilongArtSource.ORIGINAL,header.displayedSource)
        importFixture(JilongOutfit.SCHOLAR)
        authorizeForTest(act,JilongOutfit.SCHOLAR)
        manager=ShadowDialog.getLatestDialog() as AlertDialog
        awaitPreview(manager)
        assertTrue(manager.findViewById<Button>(R.id.localDelete)!!.performClick())
        val confirm=ShadowDialog.getLatestDialog() as AlertDialog
        confirm.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertFalse(JilongAlternateFiles.hasImage(RuntimeEnvironment.getApplication(),JilongOutfit.SCHOLAR))
        assertEquals(JilongArtSource.ORIGINAL,header.displayedSource)
        ctrl.pause().stop().destroy()
    }

    @Test @Config(qualifiers="w640dp-h360dp-land-xhdpi")
    fun landscapeAndCompactFramePreserveRatioAndFit() {
        setupStore()
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=ctrl.get()
        val header=act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        act.showJilongWardrobe()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertNull(dialog.findViewById<View>(R.id.localPreview))
        val button = dialog.findViewById<View>(R.id.wardrobeStar)!!
        val list = dialog.findViewById<RadioGroup>(R.id.wardrobeOptions)!!
        assertTrue(button.visibility==View.VISIBLE && button.isLongClickable)
        assertEquals(31,list.childCount)
        val scroll = dialog.findViewById<android.widget.ScrollView>(R.id.wardrobeScroll)!!
        assertEquals(-2,scroll.layoutParams.height)
        dialog.dismiss()
        val look=JilongLook.SCHOLAR
        for(width in listOf(480,608,1200)) {
            header.bind(look,JilongArtSource.ORIGINAL);layout(header,width); val h=header.height
            assertGeometry(header,false)
            val originalRect = header.artworkRect()
            val wide = fixture(1440,480)
            header.bind(look,JilongArtSource.LOCAL,wide);layout(header,width)
            assertEquals(h,header.height)
            assertEquals(originalRect,header.artworkRect())
            header.bind(look,JilongArtSource.ALTERNATE);layout(header,width)
            wide.recycle()
            assertEquals(h,header.height);assertGeometry(header,false)
            assertEquals(look.themeAlternateBanner(act),header.displayedResource)
            assertTrue(h<=240)
            val b=fixture(800,240)
            header.bind(look,JilongArtSource.LOCAL,b);layout(header,width)
            assertEquals(h,header.height);assertGeometry(header,true)
            val frame=Bitmap.createBitmap(width,h,Bitmap.Config.ARGB_8888)
            header.draw(Canvas(frame))
            assertEquals(255,Color.alpha(frame.getPixel(width/4,h/2)))
            assertEquals(255,Color.alpha(frame.getPixel(width*3/4,h/2)))
            frame.recycle()
            header.bind(look,JilongArtSource.ORIGINAL);b.recycle()
        }
        ctrl.pause().stop().destroy()
    }

    @Test fun oneSessionCanApplyDifferentSlotsWithoutOverwritingRegularPreference() {
        val store = setupStore()
        store.localDailyOutfit = false // Exercise explicit starting slot in manual mode.
        val other = JilongOutfit.OFFICE
        importFixture(JilongOutfit.GOWN)
        importFixture(other)
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = ctrl.get()
        val header = act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        act.openSettings()
        act.supportFragmentManager.executePendingTransactions()
        val settings = act.findViewById<JilongThemeArtView>(R.id.settingsJilongArtwork)
        authorizeForTest(act, JilongOutfit.GOWN)
        val manager = ShadowDialog.getLatestDialog() as AlertDialog
        assertEquals(JilongOutfit.GOWN, awaitPreview(manager).displayedOutfit)
        assertTrue(manager.findViewById<View>(R.id.localNext)!!.performClick())
        assertEquals(other, awaitPreview(manager).displayedOutfit)
        assertTrue(manager.findViewById<View>(R.id.localPrevious)!!.performClick())
        assertTrue(manager.findViewById<View>(R.id.localNext)!!.performClick())
        assertEquals(other, awaitPreview(manager).displayedOutfit)
        manager.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertEquals(other, header.displayedOutfit)
        assertEquals(other, settings.displayedOutfit)
        assertEquals(JilongArtSource.LOCAL, settings.displayedSource)
        assertEquals(JilongOutfit.SCHOLAR, store.jilongOutfit)
        assertNull(store.sessionOutfit)
        assertEquals(other, act.store.sessionOutfit)
        assertTrue(act.findViewById<View>(R.id.jilongOrnament).performClick())
        val again = ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(again.findViewById<View>(R.id.localNext)!!.performClick())
        assertEquals(JilongOutfit.GOWN, awaitPreview(again).displayedOutfit)
        again.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertEquals(JilongOutfit.GOWN, header.displayedOutfit)
        assertTrue(header.performLongClick())
        assertNull(act.store.sessionOutfit)
        assertEquals(JilongOutfit.SCHOLAR,header.displayedOutfit)
        assertEquals(JilongArtSource.ORIGINAL,settings.displayedSource)
        assertEquals(JilongOutfit.SCHOLAR,settings.displayedOutfit)
        ctrl.pause().stop().destroy()
    }

    @Test fun localDailyOpensOnlyAfterAuthenticationAndNeverMutatesPublicChoice() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = setupStore()
        store.dailyOutfit = false
        val available = listOf(JilongOutfit.OFFICE, JilongOutfit.GOWN, JilongOutfit.KNIGHT)
        available.forEach(::importFixture)
        val order = store.localDailyOrder(available)
        assertEquals(3, order.size)
        assertEquals(order, Store(ctx).localDailyOrder(available))
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = ctrl.get()
        val header = act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        act.showJilongWardrobe()
        val public = ShadowDialog.getLatestDialog() as AlertDialog
        assertNull(public.findViewById<View>(R.id.localDaily))
        assertFalse(public.findViewById<android.widget.CheckBox>(R.id.wardrobeDaily)!!.isChecked)
        public.dismiss()
        authorizeForTest(act, JilongOutfit.SCHOLAR)
        val manager = ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(manager.findViewById<android.widget.CheckBox>(R.id.localDaily)!!.isChecked)
        assertEquals(order.first(), awaitPreview(manager).displayedOutfit)
        assertNull(act.store.sessionOutfit)
        assertEquals(JilongArtSource.ORIGINAL, header.displayedSource)
        manager.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertEquals(order.first(), act.store.sessionOutfit)
        assertEquals(JilongArtSource.LOCAL, header.displayedSource)
        ctrl.pause()
        assertNull(act.store.sessionOutfit)
        assertEquals(JilongOutfit.SCHOLAR, header.displayedOutfit)
        assertFalse(store.dailyOutfit)
        ctrl.resume()
        authorizeForTest(act, JilongOutfit.SCHOLAR)
        val reopened = ShadowDialog.getLatestDialog() as AlertDialog
        assertEquals(order.first(), awaitPreview(reopened).displayedOutfit)
        reopened.findViewById<View>(R.id.localDaily)!!.performClick()
        assertFalse(Store(ctx).localDailyOutfit)
        ctrl.pause().stop().destroy()
    }

    @Test fun midnightLocksAnAppliedSessionEvenWithPublicRotationDisabled() {
        val store = setupStore()
        store.dailyOutfit = false
        store.setJilongAlternate(JilongOutfit.SCHOLAR, true)
        importFixture(JilongOutfit.KNIGHT)
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = ctrl.get()
        authorizeForTest(act, JilongOutfit.SCHOLAR)
        val manager = ShadowDialog.getLatestDialog() as AlertDialog
        assertEquals(JilongOutfit.KNIGHT, awaitPreview(manager).displayedOutfit)
        manager.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        val header = act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        assertEquals(JilongArtSource.LOCAL, header.displayedSource)
        MainActivity::class.java.getDeclaredField("appearanceDay").apply {
            isAccessible = true
            set(act, java.time.LocalDate.now().minusDays(1))
        }
        val rollover = MainActivity::class.java.getDeclaredField("midnightRefresh").apply {
            isAccessible = true
        }.get(act) as Runnable
        rollover.run()
        assertNull(act.store.sessionOutfit)
        assertEquals(JilongOutfit.SCHOLAR, header.displayedOutfit)
        assertEquals(JilongArtSource.ALTERNATE, header.displayedSource)
        ctrl.pause().stop().destroy()
    }

    @Test fun damagedDailyCandidateFallsThroughWithoutExposingTheImage() {
        val store = setupStore()
        val available = listOf(JilongOutfit.OFFICE, JilongOutfit.GOWN)
        available.forEach(::importFixture)
        val order = store.localDailyOrder(available)
        File(RuntimeEnvironment.getApplication().noBackupFilesDir,
            "wardrobe_variants/" + order.first().name + ".img").writeText("invalid test image")
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = ctrl.get()
        authorizeForTest(act, JilongOutfit.SCHOLAR)
        assertEquals(order.last(), awaitPreview(ShadowDialog.getLatestDialog() as AlertDialog).displayedOutfit)
        assertNull(act.store.sessionOutfit)
        assertEquals(JilongArtSource.ORIGINAL, act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage).displayedSource)
        ctrl.pause().stop().destroy()
    }

    @Test fun shortcutsAndPrivatePreviewNeverCrossTheLockBoundary() {
        val store = setupStore()
        importFixture(JilongOutfit.GOWN)
        val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val act = ctrl.get()
        val header = act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        assertTrue(header.performLongClick())
        assertTrue(header.focusedAlternate)
        assertTrue(header.performLongClick())
        assertEquals(JilongArtSource.ORIGINAL,header.displayedSource)
        authorizeForTest(act, JilongOutfit.GOWN)
        val picker = ShadowDialog.getLatestDialog() as AlertDialog
        picker.findViewById<View>(R.id.localChoose)!!.performClick()
        val chooser = ShadowDialog.getLatestDialog() as AlertDialog
        assertEquals(31, chooser.listView.count)
        assertTrue(chooser.window!!.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        ctrl.pause()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertFalse(chooser.isShowing || picker.isShowing)
        assertNull(picker.findViewById<ImageView>(R.id.localPreview)!!.drawable)
        assertNull(act.store.sessionOutfit)
        assertFalse(store.jilongAlternate(JilongOutfit.SCHOLAR))
        ctrl.stop().destroy()
    }

    @Test fun pickerAndWardrobeFitNarrowScreensUsingSyntheticDataOnly() {
        setupStore()
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=ctrl.get()
        fun capture(dialog: AlertDialog, name: String) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            val root=dialog.window!!.decorView
            layout(root,640)
            val image=Bitmap.createBitmap(640,root.height,Bitmap.Config.ARGB_8888)
            image.eraseColor(Color.rgb(235,235,235))
            root.draw(Canvas(image))
            val folder=File("build/jilong-previews").apply { mkdirs() }
            File(folder,name).outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,it)) }
            image.recycle()
        }
        act.showJilongWardrobe()
        val panel=ShadowDialog.getLatestDialog() as AlertDialog
        assertNull(panel.findViewById<View>(R.id.localChoose))
        assertFalse(panel.findViewById<View>(R.id.wardrobeFraming)!!.isShown)
        capture(panel,"wardrobe-controls.png")
        panel.dismiss()
        importFixture(JilongOutfit.SCHOLAR)
        authorizeForTest(act,JilongOutfit.SCHOLAR)
        val manager=ShadowDialog.getLatestDialog() as AlertDialog
        val preview=awaitPreview(manager)
        assertEquals(90,preview.drawable.intrinsicWidth)
        assertEquals(120,preview.drawable.intrinsicHeight)
        capture(manager,"slot-controls-neutral.png")
        assertTrue(manager.findViewById<Button>(R.id.localBatch)!!.width > 0)
        assertTrue(preview.performClick())
        val viewer=ShadowDialog.getLatestDialog()
        assertTrue(viewer.window!!.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        ctrl.pause()
        assertFalse(viewer.isShowing || manager.isShowing)
        assertNull(preview.drawable)
        ctrl.stop().destroy()
    }

    @Test fun sideBySideNeutralSourceFixturesUseActualMainActivityRendering() {
        val store=setupStore()
        val date=java.time.LocalDate.of(2027,3,1)
        val courses=listOf(
            com.coursetable.app.model.CourseEntry(0,"高等数学","示例教师","A101",setOf(1),true,false,"",1,2,""),
            com.coursetable.app.model.CourseEntry(1,"英语","示例教师","B203",setOf(1),true,false,"",3,2,""),
            com.coursetable.app.model.CourseEntry(2,"计算机基础","示例教师","C302",setOf(1),true,false,"",1,2,"")
        )
        store.saveSchedule(com.coursetable.app.model.Schedule(listOf("示例课表"),date,2,"",
            com.coursetable.app.model.DEFAULT_WEEKDAY_NAMES,courses),"neutral-preview-fixture")
        store.selectedDate=date
        val ctrl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val act=ctrl.get()
        act.supportFragmentManager.executePendingTransactions()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val root=act.findViewById<View>(android.R.id.content)
        val header=act.findViewById<JilongThemeArtView>(R.id.jilongHeaderImage)
        val w=720;val h=1560
        layout(root,w,h)
        val output=Bitmap.createBitmap(w*2,h+64,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(output);canvas.drawColor(Color.WHITE)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.BLACK;textSize=28f }
        var measuredContainer: Pair<Int,Int>? = null
        canvas.drawText("ORIGINAL / neutral fixture",16f,40f,paint)
        canvas.drawText("EXPANDED ALTERNATE / neutral",w+16f,40f,paint)
        for((index,source) in listOf(JilongArtSource.ORIGINAL,JilongArtSource.ALTERNATE).withIndex()) {
            store.setJilongAlternate(JilongOutfit.SCHOLAR,source==JilongArtSource.ALTERNATE)
            act.bindJilongArtwork(header,JilongLook.SCHOLAR)
            val b=if(index==0)fixture(360,120) else Bitmap.createBitmap(1440,480,Bitmap.Config.ARGB_8888).apply {
                val back=Canvas(this)
                back.drawColor(Color.rgb(52,73,101))
                val portrait=fixture(360,480)
                back.drawBitmap(portrait,900f,0f,null)
                portrait.recycle()
            }
            // Substitute abstract geometry only for the source image, not the measured frame/UI;
            // no user-imported or bundled alternate art is captured.
            header.setImageBitmap(b)
            layout(root,w,h)
            val container = act.findViewById<View>(R.id.contentShell)
            val position = container.top to container.height
            if (measuredContainer == null) measuredContainer = position else assertEquals(measuredContainer, position)
            val page=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            root.draw(Canvas(page))
            canvas.drawBitmap(page,(index*w).toFloat(),64f,null);page.recycle()
            act.bindJilongArtwork(header,JilongLook.SCHOLAR);b.recycle()
        }
        val folder=File("build/jilong-previews").apply { mkdirs() }
        File(folder,"expanded-alternate-neutral-comparison.png").outputStream().use { assertTrue(output.compress(Bitmap.CompressFormat.PNG,100,it)) }
        output.recycle()
        ctrl.pause().stop().destroy()
    }
}
