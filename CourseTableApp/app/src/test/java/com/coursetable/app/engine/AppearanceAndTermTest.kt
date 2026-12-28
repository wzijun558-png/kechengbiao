package com.coursetable.app.engine

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class AppearanceAndTermTest {
    @Test fun paletteRequiresUnlock() {
        assertEquals(5, ThemeChoice.available(false).size)
        assertFalse(ThemeChoice.JILONG in ThemeChoice.available(false))
        assertEquals(6, ThemeChoice.available(true).size)
        assertEquals(ThemeChoice.LILAC, ThemeChoice.restore(null, true, false))
        assertEquals(ThemeChoice.LILAC, ThemeChoice.restore("JILONG", false, false))
        assertEquals(ThemeChoice.JILONG, ThemeChoice.restore("JILONG", false, true))
        assertFalse(ThemeChoice.acceptsKey("普通输入"))
        assertFalse(ThemeChoice.acceptsKey(""))
    }

    @Test fun sourceDateOnlyIfExplicitAndValidMonday() {
        assertEquals(LocalDate.of(2027,3,1), TermDates.explicitStart("第1周周一：2027年3月1日"))
        assertEquals(LocalDate.of(2027,3,1), TermDates.explicitStart("第一周星期一 2027-03-01"))
        assertNull(TermDates.explicitStart("打印日期：2027-03-01"))
        assertNull(TermDates.explicitStart("第1周周一：2027-03-02"))
        assertNull(TermDates.explicitStart("学期开始日期：2027-03-01；第1周周一：2027-03-08"))
    }

    @Test fun sameTermIsQuickButUnknownSemesterIsNot() {
        val autumn = "2026-2027学年第1学期"
        val spring = "2026-2027学年第2学期"
        val fallStart = LocalDate.of(2026,8,31)
        val springStart = LocalDate.of(2027,3,1)
        assertFalse(TermDates.suggest(autumn, autumn, fallStart).needsConfirmation)
        assertTrue(TermDates.suggest(spring, autumn, fallStart).needsConfirmation)
        assertFalse(TermDates.suggest(spring, null, fallStart, sourceText="第1周周一：2027-03-01").needsConfirmation)
        assertTrue(TermDates.suggest(spring, spring, springStart, sourceText="第1周周一：2027-03-08").needsConfirmation)
        assertEquals(springStart, TermDates.startFromKnownWeek(LocalDate.of(2027,3,17), 3))
    }
}
