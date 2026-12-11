package com.typewritermc.mythicmobs.services

import kotlin.math.max

/** Which of the players near a spawn point decides the level bonus of a mob. */
enum class PlayerPick {
    /** The largest bonus among the players in range: one group member using the item is enough. */
    HIGHEST,

    /** The bonus of the player closest to the spawn point. */
    NEAREST,
}

/** A player near a spawn point, reduced to what choosing the bonus needs. */
internal data class NearbyBonus(val bonus: Double, val distanceSquared: Double)

/** The lowest level MythicMobs gives a mob (its default spawn level), so a negative bonus never goes under it. */
internal const val MIN_MOB_LEVEL = 1.0

/** Whether [value] is covered by an entry filter: an empty [allowed] list covers everything, matching ignores case. */
internal fun isListed(allowed: List<String>, value: String): Boolean =
    allowed.isEmpty() || allowed.any { it.equals(value, ignoreCase = true) }

/**
 * The bonus of one entry: among the [candidates] within [radius] blocks, the one chosen by [pick].
 * No player in range means no bonus (0).
 */
internal fun pickBonus(pick: PlayerPick, radius: Double, candidates: List<NearbyBonus>): Double {
    val inRange = candidates.filter { it.distanceSquared <= radius * radius }
    val chosen = when (pick) {
        PlayerPick.HIGHEST -> inRange.maxOfOrNull { it.bonus }
        PlayerPick.NEAREST -> inRange.minByOrNull { it.distanceSquared }?.bonus
    }
    return chosen ?: 0.0
}

/**
 * The level a mob spawns with once [totalBonus] is added to its [base] level. A zero or non-finite bonus
 * (a variable that resolved to NaN) leaves the level untouched; otherwise the result is at least [MIN_MOB_LEVEL].
 */
internal fun finalLevel(base: Double, totalBonus: Double): Double =
    if (totalBonus == 0.0 || !totalBonus.isFinite()) base else max(base + totalBonus, MIN_MOB_LEVEL)
