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
    fun `an empty filter covers everything`() {
        assertTrue(isListed(emptyList(), "SkeletonKing"))
    }

    @Test
    fun `a filter matches the name ignoring case and rejects the others`() {
        assertTrue(isListed(listOf("skeletonking"), "SkeletonKing"))
        assertFalse(isListed(listOf("Zombie"), "SkeletonKing"))
    }
}
