package com.coursetable.app.engine

import java.time.LocalDate
import kotlin.random.Random

/** The calendar date comes from the phone, never from the week being browsed. */
internal object JilongRotation {
    data class PublicLook(val outfit: JilongOutfit, val alternate: Boolean)

    private val outfits = JilongOutfit.selectable()
    val publicPool = outfits.flatMap { listOf(PublicLook(it, false), PublicLook(it, true)) }

    /** Shuffle both variants together. Separate matching outfits on adjacent days. */
    fun publicPick(date: LocalDate, seed: Long): PublicLook {
        val day = date.toEpochDay()
        val cycle = Math.floorDiv(day, publicPool.size.toLong())
        val index = Math.floorMod(day, publicPool.size.toLong()).toInt()
        // Choose the last card up front so that checking yesterday never recurses.
        val previous = publicPool.random(Random(seed + cycle - 1)).outfit
        val random = Random(seed + cycle)
        val last = publicPool.random(random)
        val cards = (publicPool - last).toMutableList()
        do {
            cards.shuffle(random)
        } while (cards.first().outfit == previous || cards.last().outfit == last.outfit ||
            (1 until cards.size).any { cards[it].outfit == cards[it - 1].outfit })
        return cards.getOrElse(index) { last }
    }

    /** Authenticated caller supplies only imported slots. No filename or choice is persisted. */
    fun localOrder(date: LocalDate, seed: Long, imported: Collection<JilongOutfit>): List<JilongOutfit> {
        val pool = outfits.filter { it in imported }
        if (pool.size < 2) return pool
        val n = pool.size.toLong()
        val day = date.toEpochDay()
        val cycle = Math.floorDiv(day, n)
        val index = Math.floorMod(day, n).toInt()
        val shuffled = pool.shuffled(Random(seed + if (pool.size == 2) 0L else cycle)).toMutableList()
        if (pool.size > 2 && shuffled.first() == pool.shuffled(Random(seed + cycle - 1)).last()) {
            java.util.Collections.swap(shuffled, 0, 1)
        }
        return shuffled.drop(index) + shuffled.take(index)
    }
}
