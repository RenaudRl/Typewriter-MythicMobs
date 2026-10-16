package com.typewritermc.mythicmobs.entries.action

import com.typewritermc.core.books.pages.Colors
import com.typewritermc.core.entries.Ref
import com.typewritermc.core.entries.emptyRef
import com.typewritermc.core.extension.annotations.Entry
import com.typewritermc.core.extension.annotations.Help
import com.typewritermc.core.extension.annotations.Min
import com.typewritermc.core.extension.annotations.Placeholder
import com.typewritermc.core.extension.annotations.WithRotation
import com.typewritermc.core.utils.point.Position
import com.typewritermc.engine.paper.entry.Criteria
import com.typewritermc.engine.paper.entry.Modifier
import com.typewritermc.engine.paper.entry.TriggerableEntry
import com.typewritermc.engine.paper.entry.entries.ActionEntry
import com.typewritermc.engine.paper.entry.entries.ActionTrigger
import com.typewritermc.engine.paper.entry.entries.ConstVar
import com.typewritermc.engine.paper.entry.entries.GroupEntry
import com.typewritermc.engine.paper.entry.entries.Var
import com.typewritermc.engine.paper.extensions.placeholderapi.parsePlaceholders
import com.typewritermc.engine.paper.utils.toBukkitLocation
import com.typewritermc.mythicmobs.FoliaScheduler
import com.typewritermc.mythicmobs.entries.MobVisibilityEntry
import com.typewritermc.mythicmobs.entries.VisibilitySettings
import com.typewritermc.mythicmobs.services.MythicMobVisibilityRules
import io.lumine.mythic.api.mobs.entities.SpawnReason
import io.lumine.mythic.bukkit.BukkitAdapter
import io.lumine.mythic.bukkit.MythicBukkit
import java.time.Duration

@Entry("spawn_mythicmobs_mob", "Spawn a mob from MythicMobs", Colors.ORANGE, "fa6-solid:dragon")
/**
 * The `Spawn Mob Action` action spawn MythicMobs mobs to the world.
 *
 * ## How could this be used?
 *
 * This action could be used in a plethora of scenarios. From simple quests requiring you to kill some spawned mobs, to complex storylines that simulate entire battles, this action knows no bounds!
 */
class SpawnMobActionEntry(
    override val id: String = "",
    override val name: String = "",
    override val criteria: List<Criteria> = emptyList(),
    override val modifiers: List<Modifier> = emptyList(),
    override val triggers: List<Ref<TriggerableEntry>> = emptyList(),
    @Placeholder
    val mobName: Var<String> = ConstVar(""),
    val level: Var<Double> = ConstVar(1.0),
    @Help("If true, the mob is visible only to the triggering player (single-player mode)")
    val onlyVisibleForPlayer: Boolean = false,
    @Help("Optional group reference. If set, the mob is visible only to the members of the triggering player's group who are online, and the membership is re-checked live. Takes priority over onlyVisibleForPlayer.")
    val visibilityGroup: Ref<GroupEntry> = emptyRef(),
    @WithRotation
    val spawnLocation: Var<Position> = ConstVar(Position.ORIGIN),
    @Help("Criteria a player must meet to see the mob, be targeted by it and be hurt by it. They are re-checked live, so a player who stops (or starts) meeting them loses (or gets) the mob. Empty = no criteria. The mob can be seen by the triggering player only (onlyVisibleForPlayer), the living members of their group (visibilityGroup), or every player of the world when neither is set.")
    val visibilityCriteria: List<Criteria> = emptyList(),
    @Help("How often who can see the mob is re-checked. Only used when the mob is restricted by criteria, by a group or by the triggering player.")
    @Min(0)
    val visibilityRefreshInterval: Duration = Duration.ofSeconds(1),
    @Help("If false, nobody collides with or is pushed by the mob, and players walk through it. This applies to every player, not only the ones who cannot see it.")
    val collidable: Boolean = true,
    @Help("The mob is removed when no player allowed to see it has been within this many blocks for the abandon delay. 0 = never removed.")
    @Min(0)
    val abandonRange: Double = 0.0,
    @Help("How long the mob may stay without an allowed player within the abandon range before it is removed.")
    @Min(0)
    val abandonDelay: Duration = Duration.ofSeconds(10),
) : ActionEntry, MobVisibilityEntry {

    override fun visibilitySettings() = VisibilitySettings(
        criteria = visibilityCriteria,
        group = visibilityGroup,
        refreshInterval = visibilityRefreshInterval,
        collidable = collidable,
        abandonRange = abandonRange,
        abandonDelay = abandonDelay,
    )

    override fun ActionTrigger.execute() {
        val mobManager = MythicBukkit.inst().mobManager
        val parsedMobName = mobName.get(player, context).parsePlaceholders(player)
        val mob = mobManager.getMythicMob(parsedMobName)

        if (!mob.isPresent) return

        val location = spawnLocation.get(player, context).toBukkitLocation()
        val trigger = player

        // Use FoliaScheduler to spawn safely on the correct thread/region
        FoliaScheduler.runAtLocation(location) {
            try {
                mob.get().spawn(
                    BukkitAdapter.adapt(location),
                    level.get(trigger, context),
                    SpawnReason.OTHER
                ) { entity ->
                    MythicMobVisibilityRules.bind(entity, this@SpawnMobActionEntry, trigger, onlyVisibleForPlayer)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
