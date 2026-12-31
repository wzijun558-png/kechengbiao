package com.coursetable.app.engine

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class JilongRotationTest {
    @Test fun publicDeckIsCompleteAndHasNoAdjacentOutfitEvenAtCycleBoundary() {
        val all = JilongRotation.publicPool
        assertEquals(62, all.distinct().size)
        assertEquals(JilongOutfit.selectable().toSet(), all.map { it.outfit }.toSet())
        assertEquals(31, all.count { it.alternate })
        for (seed in listOf(-111L, 0L, 72L, Long.MAX_VALUE)) {
            val days = (-62L until 248L).map { JilongRotation.publicPick(LocalDate.ofEpochDay(it), seed) }
            days.chunked(62).forEach { assertEquals(all.toSet(), it.toSet()) }
            assertTrue(days.zipWithNext().none { (a, b) -> a.outfit == b.outfit })
        }
    }

    @Test fun localOrderExcludesEmptyAndRetiredSlotsAndIgnoresInputOrder() {
        val d = LocalDate.of(2026,12,31)
        val pool = listOf(JilongOutfit.GOWN, JilongOutfit.OFFICE, JilongOutfit.SNOW)
        fun order(day: LocalDate, imported: List<JilongOutfit>) = JilongRotation.localOrder(day,23L,imported)
        assertTrue(order(d, emptyList()).isEmpty())
        assertEquals(pool.take(1), order(d, pool.take(1) + JilongOutfit.TIDE))
        for (n in 2..3) {
            val choices = pool.take(n)
            val days = (0L..50L).map { delta ->
                val day = d.plusDays(delta)
                val result = order(day, choices)
                assertEquals(choices.toSet(), result.toSet())
                assertEquals(result, order(day, choices.reversed() + choices + JilongOutfit.TIDE))
                result.first()
            }
            assertTrue(days.zipWithNext().none { (a,b) -> a == b })
        }
    }
}
