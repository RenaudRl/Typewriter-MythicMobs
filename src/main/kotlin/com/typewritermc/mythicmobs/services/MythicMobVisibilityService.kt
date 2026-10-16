package com.typewritermc.mythicmobs.services

import com.typewritermc.mythicmobs.FoliaScheduler
import com.typewritermc.mythicmobs.MythicMobsExtension
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDeathEvent
import io.lumine.mythic.bukkit.events.MythicMobSpawnEvent
import io.lumine.mythic.bukkit.events.MythicMobDeathEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.persistence.PersistentDataType
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Owns who may see each restricted MythicMob entity.
 *
 * The cache maps an entity to the players allowed to see it. Everything that depends on visibility reads
 * it: targeting, damage and interaction ([MythicMobVisibilityGuard]), sounds and particles
 * ([MythicMobPacketFilter]). The cache is written by [MythicMobVisibilityRules], which recomputes the
 * allowed players of mobs spawned under a rule, and by the legacy fixed-set operations of this service.
 *
 * Reads happen from Netty threads, so a cached set is never mutated: it is replaced as a whole.
 */
object MythicMobVisibilityService : Listener {

    /** Fixed set of players written by versions before visibility criteria. Still read, never rewritten. */
    private val VISIBLE_TO_KEY = NamespacedKey("typewriter", "visible_to_group")
    private val plugin by lazy { Bukkit.getPluginManager().getPlugin("TypeWriter")!! }

    /**
     * In-memory cache for fast lookups. Maps entity UUID → set of allowed player UUIDs.
     * PDC is used for persistence/recovery; this cache avoids PDC reads on hot paths.
     */
    private val visibilityCache = ConcurrentHashMap<UUID, Set<UUID>>()

    /**
     * Thread-safe cache of restricted entity locations to avoid main-thread checks
     * when processing packets in Netty threads.
     */
    private val restrictedEntityLocations = ConcurrentHashMap<UUID, org.bukkit.Location>()

    /**
     * Maps Entity ID -> UUID for restricted entities.
     */
    private val restrictedIdsToUuids = ConcurrentHashMap<Int, UUID>()

    /** Inverse of [restrictedIdsToUuids], so a removal is O(1) instead of a scan of every restricted entity. */
    private val restrictedUuidsToIds = ConcurrentHashMap<UUID, Int>()

    private var locationTask: FoliaScheduler.SchedulerTask? = null

    /** Starts the periodic refresh of restricted entity locations. Paired with [stop]. */
    fun start() {
        stop()
        locationTask = FoliaScheduler.runSyncTimer(1L, 1L) {
            visibilityCache.keys.forEach { uuid ->
                val entity = Bukkit.getEntity(uuid) ?: return@forEach
                restrictedEntityLocations[uuid] = entity.location
                restrictedIdsToUuids[entity.entityId] = uuid
                restrictedUuidsToIds[uuid] = entity.entityId
            }
        }
    }

    /** Stops the refresh and forgets every cached restriction, so a reloaded extension starts clean. */
    fun stop() {
        locationTask?.cancel()
        locationTask = null
        visibilityCache.clear()
        restrictedEntityLocations.clear()
        restrictedIdsToUuids.clear()
        restrictedUuidsToIds.clear()
    }

    // ─── Public API ──────────────────────────────────────────────────────────────

    /**
     * Tags an entity as visible only to the specified players, as a fixed set.
     * Rules with criteria or live groups go through [MythicMobVisibilityRules] instead.
     */
    fun setVisibleOnlyTo(entity: Entity, players: Collection<Player>) {
        val uuids = players.mapTo(HashSet()) { it.uniqueId }
        persistGroup(entity, uuids)
        applyAllowed(entity, uuids)
    }

    /** Convenience: single-player visibility. */
    fun setVisibleOnlyTo(entity: Entity, player: Player) {
        setVisibleOnlyTo(entity, listOf(player))
    }

    /**
     * Makes exactly [allowed] able to see [entity]: shows it to the newly allowed players and hides it from
     * the ones that are not allowed any more. The first call also turns off visibility by default.
     */
    fun applyAllowed(entity: Entity, allowed: Set<UUID>) {
        val allowedCopy = allowed.toSet()
        val previous = visibilityCache.put(entity.uniqueId, allowedCopy)
        val onlineIds = if (previous == null) Bukkit.getOnlinePlayers().map { it.uniqueId } else emptyList()
        val change = diffVisibility(previous, allowedCopy, onlineIds)

        if (previous == null) entity.isVisibleByDefault = false
        change.toShow.forEach { Bukkit.getPlayer(it)?.showEntity(plugin, entity) }
        change.toHide.forEach { Bukkit.getPlayer(it)?.hideEntity(plugin, entity) }
    }

    /** Check whether [player] is allowed to see [entity]. */
    fun isVisibleTo(entity: Entity, player: Player): Boolean {
        return isVisibleTo(entity.uniqueId, player.uniqueId)
    }

    /** Returns the set of player UUIDs that may see [entity], or null if unrestricted. */
    fun getVisiblePlayers(entity: Entity): Set<UUID>? {
        return visibilityCache[entity.uniqueId]
    }

    /** Returns true if [entity] has any visibility restriction. */
    fun isRestricted(entity: Entity): Boolean {
        return visibilityCache.containsKey(entity.uniqueId)
    }

    /** Adds a player to the visibility group of an entity. */
    fun addVisiblePlayer(entity: Entity, player: Player) {
        val group = (visibilityCache[entity.uniqueId] ?: emptySet()) + player.uniqueId
        visibilityCache[entity.uniqueId] = group
        persistGroup(entity, group)
        player.showEntity(plugin, entity)
    }

    /** Removes a player from the visibility group. */
    fun removeVisiblePlayer(entity: Entity, player: Player) {
        val group = visibilityCache[entity.uniqueId] ?: return
        val remaining = group - player.uniqueId
        visibilityCache[entity.uniqueId] = remaining
        persistGroup(entity, remaining)
        player.hideEntity(plugin, entity)
    }

    /** Clears all visibility restrictions on an entity and shows it again to everybody. */
    fun clearRestriction(entity: Entity) {
        visibilityCache.remove(entity.uniqueId)
        entity.persistentDataContainer.remove(VISIBLE_TO_KEY)
        entity.isVisibleByDefault = true
        Bukkit.getOnlinePlayers().forEach { it.showEntity(plugin, entity) }
    }

    /** Called when a tracked entity is removed from the world. */
    fun onEntityRemoved(entityUuid: UUID) {
        visibilityCache.remove(entityUuid)
        restrictedEntityLocations.remove(entityUuid)
        restrictedUuidsToIds.remove(entityUuid)?.let { restrictedIdsToUuids.remove(it, entityUuid) }
    }

    /**
     * Puts back the fixed viewer set a mob saved before it unloaded, when it has one and no live rule
     * handles it. Returns true when the mob is restricted by such a set.
     */
    fun restoreLegacyRestriction(entity: Entity): Boolean {
        if (visibilityCache.containsKey(entity.uniqueId)) return true
        val saved = loadGroupFromPDC(entity) ?: return false
        applyAllowed(entity, saved)
        return true
    }

    // ─── Event Handlers: Visibility Refresh ──────────────────────────────────────

    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        refreshVisibilityForPlayer(event.player)
    }

    @EventHandler
    fun onPlayerChangedWorld(event: PlayerChangedWorldEvent) {
        refreshVisibilityForPlayer(event.player)
    }

    @EventHandler
    fun onPlayerRespawn(event: PlayerRespawnEvent) {
        refreshVisibilityForPlayer(event.player)
    }

    // ─── Event Handlers: MythicMobs Lifecycle ────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onMythicMobSpawn(event: MythicMobSpawnEvent) {
        val entity = event.entity
        val mob = event.mob

        // Check if already handled by SpawnMobAction
        if (isRestricted(entity)) return

        // Auto-isolation settings from MythicMob config
        // Example in Mob YML:
        //   Options:
        //     VisibilityGroup: nearby
        val groupOption = mob.type.config.getString("Options.VisibilityGroup")

        val reason = event.spawnReason
        val reasonName = reason.toString() // Use string to be safe with enum naming
        if (groupOption?.equals("nearby", ignoreCase = true) == true ||
            reasonName == "NATURAL" ||
            reasonName == "RANDOM" ||
            reasonName == "RANDOM_SPAWN") {

            val world = entity.world
            val nearestPlayer = world.players.minByOrNull { it.location.distanceSquared(entity.location) }

            if (nearestPlayer != null && nearestPlayer.location.distanceSquared(entity.location) < 100 * 100) {
                setVisibleOnlyTo(entity, nearestPlayer)
                MythicMobsExtension.logger.info("[MythicMobs] Auto-isolated spawn ${mob.type.internalName} to ${nearestPlayer.name} (Reason: $reason, Option: $groupOption)")
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onMythicMobDeath(event: MythicMobDeathEvent) {
        onEntityRemoved(event.entity.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onEntityDeath(event: EntityDeathEvent) {
        onEntityRemoved(event.entity.uniqueId)
    }

    // ─── Internal Helpers ────────────────────────────────────────────────────────

    /**
     * Scans for restricted entities near the player and enforces visibility.
     */
    private fun refreshVisibilityForPlayer(player: Player) {
        FoliaScheduler.runAtEntityLater(player, 20L) {
            val world = player.world

            if (FoliaScheduler.isFolia()) {
                // Folia-safe: use nearby entities within a reasonable radius
                val nearby = player.location.getNearbyEntities(100.0, 100.0, 100.0)
                nearby.forEach { entity -> enforceVisibility(player, entity) }
            } else {
                // Paper/Spigot: iterate all world entities
                world.entities.forEach { entity -> enforceVisibility(player, entity) }
            }
        }
    }

    private fun enforceVisibility(player: Player, entity: Entity) {
        // First check in-memory cache
        val cachedGroup = visibilityCache[entity.uniqueId]
        if (cachedGroup != null) {
            if (player.uniqueId in cachedGroup) {
                player.showEntity(plugin, entity)
            } else {
                player.hideEntity(plugin, entity)
            }
            return
        }

        // Fallback: check PDC (entity might have been loaded from disk)
        val pdcGroup = loadGroupFromPDC(entity)
        if (pdcGroup != null) {
            // Restore cache
            visibilityCache[entity.uniqueId] = pdcGroup
            if (player.uniqueId in pdcGroup) {
                player.showEntity(plugin, entity)
            } else {
                player.hideEntity(plugin, entity)
            }
        }
    }

    private fun persistGroup(entity: Entity, uuids: Set<UUID>) {
        val serialized = uuids.joinToString(",") { it.toString() }
        entity.persistentDataContainer.set(VISIBLE_TO_KEY, PersistentDataType.STRING, serialized)
    }

    fun loadGroupFromPDC(entity: Entity): Set<UUID>? {
        return LegacyViewers.parse(entity.persistentDataContainer.get(VISIBLE_TO_KEY, PersistentDataType.STRING))
    }

    /**
     * Finds restricted entities near the given location thread-safely.
     * Used by PacketFilter from Netty threads.
     */
    fun getNearbyRestricted(loc: org.bukkit.Location, radius: Double): List<UUID> {
        val radiusSq = radius * radius
        return restrictedEntityLocations.entries.filter { (uuid, entityLoc) ->
            entityLoc.world == loc.world && entityLoc.distanceSquared(loc) <= radiusSq
        }.map { it.key }
    }

    /**
     * Checks if an entity with the given ID is restricted.
     * Used by PacketFilter from Netty threads.
     */
    fun isRestricted(entityId: Int): Boolean {
        return restrictedIdsToUuids.containsKey(entityId)
    }

    /**
     * Checks if an entity (by UUID) is visible to a player thread-safely.
     * This uses the thread-safe visibilityCache.
     */
    fun isVisibleTo(entityUuid: UUID, playerUuid: UUID): Boolean {
        val group = visibilityCache[entityUuid] ?: return true
        return playerUuid in group
    }

    /**
     * Checks if an entity (by ID) is visible to a player thread-safely.
     */
    fun isVisibleTo(entityId: Int, playerUuid: UUID): Boolean {
        val uuid = restrictedIdsToUuids[entityId] ?: return true
        return isVisibleTo(uuid, playerUuid)
    }

    /** The allowed viewers of an entity by UUID, or null when it is not restricted. Safe from any thread. */
    fun allowedViewers(entityUuid: UUID): Set<UUID>? = visibilityCache[entityUuid]
}
