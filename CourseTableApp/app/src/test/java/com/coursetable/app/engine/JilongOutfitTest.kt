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
    @Test fun allThirtyTwoWardrobeEntriesHaveStableFallback() {
        assertEquals(32, JilongOutfit.values().size)
        for (outfit in JilongOutfit.values()) assertEquals(outfit,JilongOutfit.restore(outfit.name))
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
    @Test fun allNewNamesAndCategoryCountsPreserveExpectedOrdering() {
        val expected=listOf("TIDE","MOON","SCARLET","IVORY_QIPAO","INK_QIPAO","MORNING","WINTER","OFFICE","VELVET","SAKURA","GODDESS","WITCH","STEAMPUNK","WILD","STARSHIP","SNOW","MERMAID","JAZZ","GARDEN","SCHOLAR_NEW")
        assertEquals(expected,JilongOutfit.values().drop(12).map { it.name })
        assertEquals(32,JilongOutfit.values().count(JilongWardrobeGroup.ALL::includes))
        assertEquals(4,JilongOutfit.values().count(JilongWardrobeGroup.WEDDING::includes))
        assertEquals(32,JilongWardrobeGroup.values().filter { it!=JilongWardrobeGroup.ALL }.sumOf { group -> JilongOutfit.values().count(group::includes) })
    }
}
