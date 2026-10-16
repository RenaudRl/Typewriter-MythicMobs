package com.typewritermc.mythicmobs.services

import java.util.UUID

/** An entity taking part in a hit, reduced to what the visibility rule needs. */
internal data class Combatant(val id: UUID, val isPlayer: Boolean)

/**
 * Whether a hit must be cancelled because it crosses the visibility border, in either direction:
 * a player the restricted mob is hidden from cannot hurt it, and a restricted mob cannot hurt a player
 * it is hidden from.
 *
 * [actors] are all entities responsible for the hit (cause, direct source, shooter of a projectile), so
 * a blocked hit is caught whichever of them is the restricted one. [allowedViewers] returns the players
 * allowed to see an entity, or `null` when the entity is not restricted.
 */
internal fun isHarmBlocked(
    victim: Combatant,
    actors: Collection<Combatant>,
    allowedViewers: (UUID) -> Set<UUID>?,
): Boolean {
    val viewersOfVictim = allowedViewers(victim.id)
    return actors.any { actor ->
        val playerHitsHiddenMob = actor.isPlayer && viewersOfVictim != null && actor.id !in viewersOfVictim
        val hiddenMobHitsPlayer = victim.isPlayer && allowedViewers(actor.id)?.let { victim.id !in it } == true
        playerHitsHiddenMob || hiddenMobHitsPlayer
    }
}
