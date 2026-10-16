package com.typewritermc.mythicmobs.services

import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityCombustByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityTargetLivingEntityEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent

/**
 * Enforces the visibility border: a restricted mob and a player it is hidden from can neither target,
 * hurt nor ignite each other, their projectiles pass through, and the player cannot interact with the mob.
 *
 * Damage is read from the damage source rather than from the damager, so projectiles and the damage of
 * MythicMobs skills count as long as they name their cause.
 */
object MythicMobVisibilityGuard : Listener {

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onEntityTarget(event: EntityTargetLivingEntityEvent) {
        val target = event.target as? Player ?: return
        if (isHidden(event.entity, target)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onEntityDamage(event: EntityDamageEvent) {
        val source = event.damageSource
        if (isBlocked(event.entity, listOfNotNull(source.causingEntity, source.directEntity))) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onEntityCombust(event: EntityCombustByEntityEvent) {
        if (isBlocked(event.entity, listOf(event.combuster))) event.isCancelled = true
    }

    /** The projectile passes through instead of stopping or bouncing off. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onProjectileHit(event: ProjectileHitEvent) {
        val hit = event.hitEntity ?: return
        val projectile = event.entity
        val shooter = projectile.shooter as? Entity
        if (isBlocked(hit, listOfNotNull(shooter))) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPlayerInteractAtEntity(event: PlayerInteractAtEntityEvent) {
        if (isHidden(event.rightClicked, event.player)) event.isCancelled = true
    }

    private fun isHidden(entity: Entity, player: Player): Boolean =
        MythicMobVisibilityService.allowedViewers(entity.uniqueId)?.let { player.uniqueId !in it } == true

    private fun isBlocked(victim: Entity, actors: List<Entity>): Boolean =
        isHarmBlocked(victim.asCombatant(), actors.map { it.asCombatant() }, MythicMobVisibilityService::allowedViewers)

    private fun Entity.asCombatant() = Combatant(uniqueId, this is Player)
}
