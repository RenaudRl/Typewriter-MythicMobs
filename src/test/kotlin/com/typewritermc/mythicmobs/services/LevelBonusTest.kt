package com.typewritermc.mythicmobs.services

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LevelBonusTest {

    private val far = NearbyBonus(bonus = 3.0, distanceSquared = 30.0 * 30.0)
    private val near = NearbyBonus(bonus = 1.0, distanceSquared = 5.0 * 5.0)

    @Test
    fun `highest pick takes the largest bonus even from a farther player`() {
        assertEquals(3.0, pickBonus(PlayerPick.HIGHEST, radius = 32.0, candidates = listOf(near, far)))
    }

    @Test
    fun `nearest pick takes the bonus of the closest player`() {
        assertEquals(1.0, pickBonus(PlayerPick.NEAREST, radius = 32.0, candidates = listOf(far, near)))
    }

    @Test
    fun `a player beyond the radius is ignored`() {
        assertEquals(1.0, pickBonus(PlayerPick.HIGHEST, radius = 10.0, candidates = listOf(near, far)))
        assertEquals(3.0, pickBonus(PlayerPick.HIGHEST, radius = 30.0, candidates = listOf(far)))
    }

    @Test
    fun `nobody in range gives no bonus`() {
        assertEquals(0.0, pickBonus(PlayerPick.HIGHEST, radius = 32.0, candidates = emptyList()))
        assertEquals(0.0, pickBonus(PlayerPick.NEAREST, radius = 10.0, candidates = listOf(far)))
    }

    @Test
    fun `a bonus is added to the base level`() {
        assertEquals(7.0, finalLevel(base = 5.0, totalBonus = 2.0))
    }

    @Test
    fun `a negative bonus never goes under the minimum level`() {
        assertEquals(MIN_MOB_LEVEL, finalLevel(base = 2.0, totalBonus = -10.0))
    }

    @Test
    fun `no bonus leaves the level untouched, even below the minimum`() {
        assertEquals(0.5, finalLevel(base = 0.5, totalBonus = 0.0))
    }

    @Test
    fun `a bonus that is not a finite number leaves the level untouched`() {
        assertEquals(4.0, finalLevel(base = 4.0, totalBonus = Double.NaN))
        assertEquals(4.0, finalLevel(base = 4.0, totalBonus = Double.POSITIVE_INFINITY))
    }

    @Test
    fun `a non-finite player bonus is ignored without cancelling the others`() {
        val broken = NearbyBonus(bonus = Double.NaN, distanceSquared = 1.0)
        val infinite = NearbyBonus(bonus = Double.POSITIVE_INFINITY, distanceSquared = 1.0)
        assertEquals(1.0, pickBonus(PlayerPick.HIGHEST, radius = 32.0, candidates = listOf(broken, infinite, near)))
        assertEquals(1.0, pickBonus(PlayerPick.NEAREST, radius = 32.0, candidates = listOf(broken, near)))
    }

    @Test
    fun `the final level is capped by the max level`() {
        assertEquals(10.0, finalLevel(base = 8.0, totalBonus = 5.0, maxLevel = 10.0))
        assertEquals(9.0, finalLevel(base = 8.0, totalBonus = 1.0, maxLevel = 10.0))
    }

    @Test
    fun `the cap never lowers a level the mob already had`() {
        assertEquals(20.0, finalLevel(base = 20.0, totalBonus = 1.0, maxLevel = 10.0))
    }

    @Test
    fun `the smallest cap among the applying entries wins`() {
        assertEquals(10.0, smallestCap(listOf(100.0, 10.0, 50.0)))
        assertEquals(Double.POSITIVE_INFINITY, smallestCap(emptyList()))
        assertEquals(5.0, finalLevel(base = 1.0, totalBonus = 50.0, maxLevel = smallestCap(listOf(100.0, 5.0))))
    }

    @Test
    fun `an empty filter covers everything`() {
        assertTrue(isListed(emptyList(), "SkeletonKing"))
    }

    @Test
    fun `a filter matches the name ignoring case and rejects the others`() {
        assertTrue(isListed(listOf("skeletonking"), "SkeletonKing"))
        assertFalse(isListed(listOf("Zombie"), "SkeletonKing"))
    }
}
