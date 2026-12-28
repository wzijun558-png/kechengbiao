package com.coursetable.app.ui

import android.view.View
import com.coursetable.app.MainActivity
import com.coursetable.app.R
import com.coursetable.app.data.Store
import com.coursetable.app.engine.ThemeChoice
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class ThemeActivityTest {
    @Test fun exclusiveBannerOnlyAfterLocalUnlock() {
        val store = Store(RuntimeEnvironment.getApplication())
        store.theme = ThemeChoice.JILONG
        assertEquals(ThemeChoice.DEFAULT, store.theme)
        val before = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertEquals(View.GONE, before.get().findViewById<View>(R.id.jilongBanner).visibility)
        before.pause().stop().destroy()
        store.unlockJilong()
        store.theme = ThemeChoice.JILONG
        val after = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertEquals(View.VISIBLE, after.get().findViewById<View>(R.id.jilongBanner).visibility)
        after.pause().stop().destroy()
    }
}
