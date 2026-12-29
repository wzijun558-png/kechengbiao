package com.coursetable.app.engine

import org.junit.Assert.*
import org.junit.Test

class JilongOutfitTest {
    @Test fun onlyActiveUnlockedExclusiveCanOpen() {
        for (theme in ThemeChoice.values()) {
            assertFalse(JilongOutfit.canOpen(false, theme))
            assertEquals(theme == ThemeChoice.JILONG, JilongOutfit.canOpen(true, theme))
        }
    }
    @Test fun originalAndThreeWardrobeEntriesHaveStableFallback() {
        assertEquals(4, JilongOutfit.values().size)
        assertEquals(JilongOutfit.SCHOLAR, JilongOutfit.restore(null))
        assertEquals(JilongOutfit.SCHOLAR, JilongOutfit.restore("unknown"))
        assertEquals(JilongOutfit.PREPPY, JilongOutfit.restore("PREPPY"))
    }
    @Test fun correctedOutfitTitlesPreserveStoredKeys() {
        assertEquals(JilongOutfit.SWIMWEAR, JilongOutfit.restore("SWIMWEAR"))
        assertEquals(JilongOutfit.PREPPY, JilongOutfit.restore("PREPPY"))
        assertTrue(JilongOutfit.SWIMWEAR.title.contains("比基尼"))
        assertTrue(JilongOutfit.PREPPY.title.contains("JK制服"))
        assertTrue(JilongOutfit.PREPPY.description.contains("水手领"))
    }
}
