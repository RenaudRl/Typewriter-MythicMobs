package com.typewritermc.mythicmobs.services

import com.typewritermc.core.entries.Query
import com.typewritermc.engine.paper.entry.matches
import com.typewritermc.mythicmobs.MythicMobsExtension
import com.typewritermc.mythicmobs.entries.MythicMobLevelBonusEntry
import io.lumine.mythic.bukkit.events.MythicMobPreSpawnEvent
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.entity.Player
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Level
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener

/**
 * Adds the bonus of every matching [MythicMobLevelBonusEntry] to the level of a mob about to spawn.
 *
 * Listens to the pre-spawn event, not to the spawn event: in MythicMobs 5.11 the level set on
 * [io.lumine.mythic.bukkit.events.MythicMobSpawnEvent] is ignored, whereas the active mob is created with
 * the level of the pre-spawn event, before its health and stats are computed.
 *
 * shortcut: MythicMobs fires the event on the thread that calls the spawn (normally the region's); facts are read from memory, but an exotic Var (placeholder, permission) of a player in another region is read off its thread, so keep the radius small, fix if such Vars must be supported across regions.
 */
object MythicMobLevelBonus : Listener {

    // HIGH, so the bonus lands on top of what other plugins did at the default priority.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onMythicMobPreSpawn(event: MythicMobPreSpawnEvent) {
        val location = event.location
        val world = location.world ?: return
        val mobType = event.mobType.internalName

        val applying = Query.find<MythicMobLevelBonusEntry>()
            .filter { isListed(it.mobTypes, mobType) && isListed(it.worlds, world.name) }
            .toList()
        val total = applying.sumOf { bonusOf(it, location) }
        val level = finalLevel(event.mobLevel, total, smallestCap(applying.map { it.maxLevel }))
        if (level == event.mobLevel) return

        MythicMobsExtension.logger.fine("[MythicMobs] Level of $mobType raised from ${event.mobLevel} to $level")
        event.mobLevel = level
    }

    private fun bonusOf(entry: MythicMobLevelBonusEntry, location: Location): Double {
        val candidates = location.getNearbyPlayers(entry.radius)
            .filter { !it.isDead && it.gameMode != GameMode.SPECTATOR && entry.criteria.matches(it) }
            .mapNotNull { player ->
                bonusFor(entry, player)?.let { NearbyBonus(it, player.location.distanceSquared(location)) }
            }
        return pickBonus(entry.playerPick, entry.radius, candidates)
    }

    // A variable that fails (deleted fact...) must not cost the other entries their bonus: the player counts for 0, the entry is named once.
    private fun bonusFor(entry: MythicMobLevelBonusEntry, player: Player): Double? =
        runCatching { entry.levelBonus.get(player) }
            .onFailure { error ->
                if (failed.add(entry.id)) {
                    MythicMobsExtension.logger.log(
                        Level.WARNING,
                        "[MythicMobs] Level bonus entry '${entry.id}' could not read its value; ignored",
                        error,
                    )
                }
            }
            .getOrNull()

    private val failed: MutableSet<String> = ConcurrentHashMap.newKeySet()
}
