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
    @Test fun retiredDuplicateKeepsLegacyKeyButIsNotSelectable() {
        assertEquals(31,JilongOutfit.selectable().size)
        assertFalse(JilongOutfit.TIDE in JilongOutfit.selectable())
        assertEquals(JilongOutfit.SWIMWEAR,JilongOutfit.current(JilongOutfit.TIDE))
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
        val titles=listOf("盛夏潮汐","月下微醺","绯夜流金","玉骨凝香","墨染芳华","晨曦慵懒","冬日暖意","都市丽人","星夜魅影","樱雨和风","白龙神女","午夜魔女","蒸汽蔷薇","荒野蔷薇","星海航行","霜雪精灵","碧波人鱼","爵士之夜","午后甜心","白金贤者")
        assertEquals(titles,JilongOutfit.values().drop(12).map { it.subtitle })
        JilongOutfit.values().drop(12).forEach { assertTrue(it.title.startsWith(it.subtitle)) }
        assertEquals(32,JilongOutfit.values().count(JilongWardrobeGroup.ALL::includes))
        assertEquals(4,JilongOutfit.values().count(JilongWardrobeGroup.WEDDING::includes))
        assertEquals(32,JilongWardrobeGroup.values().filter { it!=JilongWardrobeGroup.ALL }.sumOf { group -> JilongOutfit.values().count(group::includes) })
    }
}

