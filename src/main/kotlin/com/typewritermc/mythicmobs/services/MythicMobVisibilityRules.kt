package com.typewritermc.mythicmobs.services

import com.typewritermc.core.entries.Query
import com.typewritermc.engine.paper.entry.Criteria
import com.typewritermc.engine.paper.entry.matches
import com.typewritermc.mythicmobs.FoliaScheduler
import com.typewritermc.mythicmobs.MythicMobsExtension
import com.typewritermc.mythicmobs.entries.MobVisibilityEntry
import com.typewritermc.mythicmobs.entries.VisibilitySettings
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.World
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityRemoveEvent
import org.bukkit.event.world.EntitiesLoadEvent
import org.bukkit.persistence.PersistentDataType
import java.util.Optional
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Level
import kotlin.math.max

/** The rule attached to one living mob. Only touched from the server thread. */
private class LiveRule(val entryId: String, val source: CandidateSource, val createdMillis: Long) {
    val abandon = AbandonTimer()
    var nextDueMillis = 0L
    var wasLoaded = false
    var entryResolved = false
    var failureLogged = false
}

/**
 * What one pass computes once and shares between mobs: the players of each world, and the answers to
 * "does this player meet the criteria / which group is this player in" per entry, which every mob of the
 * same entry would otherwise ask again.
 */
private class PassContext(val now: Long) {
    private val playersByWorld = HashMap<World, Map<UUID, Player>>()
    val criteriaResults = HashMap<Pair<String, UUID>, Boolean>()
    val groupIds = HashMap<Pair<String, UUID>, Optional<String>>()

    fun playersOf(world: World): Map<UUID, Player> =
        playersByWorld.getOrPut(world) { world.players.associateBy { it.uniqueId } }
}

/**
 * Keeps the visibility of mobs spawned by a [MobVisibilityEntry] up to date.
 *
 * A mob spawned under a rule is bound to its entry by id. On every pass the allowed players are recomputed
 * (candidates picked from the source, then narrowed by the entry criteria) and only the differences are
 * shown or hidden through [MythicMobVisibilityService], which stays the cache the rest of the extension
 * reads. The same pass drops the target of a mob aimed at a player who may not see it, and removes mobs
 * abandoned by every authorised player. Settings are read from the entry on each evaluation, so edits
 * made in the web editor apply to mobs already alive.
 *
 * The rule is also written in the mob's PDC (entry id, source), and rebuilt when the mob's chunk loads.
 * A mob that only carries the fixed viewer list of older versions gets that list back instead.
 */
object MythicMobVisibilityRules : Listener {

    private val RULE_KEY = NamespacedKey("typewriter", "visibility_rule")

    /**
     * Granularity of the scheduler, not a gameplay value: the real cadence of each mob is the refresh
     * interval of its entry, rounded up to a pass. It is also the shortest interval a rule can have.
     */
    private const val PASS_PERIOD_TICKS = 5L
    private const val MILLIS_PER_TICK = 50L
    private const val MIN_REFRESH_MILLIS = PASS_PERIOD_TICKS * MILLIS_PER_TICK

    /**
     * A mob is bound inside its spawn callback, a few ticks before it is in the world. A rule whose mob
     * is still absent after this technical delay is dropped, so it cannot stay for a mob that never spawned.
     */
    private const val ENTITY_APPEARANCE_GRACE_MILLIS = 5_000L

    private val rules = ConcurrentHashMap<UUID, LiveRule>()
    private var task: FoliaScheduler.SchedulerTask? = null

    fun start() {
        stop()
        task = FoliaScheduler.runSyncTimer(PASS_PERIOD_TICKS, PASS_PERIOD_TICKS) { runPass() }
        // Mobs already loaded when the extension starts (reload, late start) still carry their rule.
        FoliaScheduler.runSync {
            val context = PassContext(System.currentTimeMillis())
            Bukkit.getWorlds().forEach { world -> world.entities.forEach { restore(it, context) } }
        }
    }

    fun stop() {
        task?.cancel()
        task = null
        rules.clear()
    }

    /**
     * Attaches the rule of [entry] to a freshly spawned [entity], triggered by [trigger].
     *
     * Restricts the mob right away when the rule hides it from somebody, so it never shows up for a player
     * who may not see it. Nothing is stored when the entry neither restricts, abandons nor removes collision.
     *
     * @param restrictToTrigger true when the entry asks for the mob to be visible to the trigger only.
     */
    fun bind(entity: Entity, entry: MobVisibilityEntry, trigger: Player, restrictToTrigger: Boolean) {
        val settings = entry.visibilitySettings()
        val groupEntry = settings.group.get()
        val source = chooseSource(
            groupConfigured = groupEntry != null,
            triggerGroupId = groupEntry?.groupId(trigger)?.id,
            restrictToTrigger = restrictToTrigger,
            triggerId = trigger.uniqueId,
        )
        val restricts = shouldRestrict(source, settings.criteria.isNotEmpty())
        if (!restricts && settings.abandonRange <= 0.0 && settings.collidable) return

        val persisted = PersistedRule(entry.id, source)
        entity.persistentDataContainer.set(RULE_KEY, PersistentDataType.STRING, VisibilityRuleCodec.encode(persisted))
        if (restricts) entity.isVisibleByDefault = false

        val context = PassContext(System.currentTimeMillis())
        val rule = LiveRule(entry.id, source, context.now)
        rules[entity.uniqueId] = rule
        evaluateSafely(entity, rule, context)
    }

    /** Stops following [entityUuid]; the stored rule stays in the mob if it merely unloaded. */
    fun forget(entityUuid: UUID) {
        rules.remove(entityUuid)
    }

    @EventHandler
    fun onEntitiesLoad(event: EntitiesLoadEvent) {
        val context = PassContext(System.currentTimeMillis())
        event.entities.forEach { restore(it, context) }
    }

    @EventHandler
    fun onEntityRemove(event: EntityRemoveEvent) {
        forget(event.entity.uniqueId)
        MythicMobVisibilityService.onEntityRemoved(event.entity.uniqueId)
    }

    /**
     * Brings back the restriction of a mob loaded from disk, from its stored rule or, failing that, from
     * the fixed viewer list of older versions. The rule is kept even when its entry cannot be found yet
     * (the library may not be ready at startup): the mob is then hidden until the entry is found.
     */
    private fun restore(entity: Entity, context: PassContext) {
        if (rules.containsKey(entity.uniqueId)) return
        val persisted = entity.persistentDataContainer.get(RULE_KEY, PersistentDataType.STRING)
            ?.let(VisibilityRuleCodec::decode)
        if (persisted == null) {
            MythicMobVisibilityService.restoreLegacyRestriction(entity)
            return
        }

        val rule = LiveRule(persisted.entryId, persisted.source, context.now).also { it.wasLoaded = true }
        rules[entity.uniqueId] = rule
        evaluateSafely(entity, rule, context)
    }

    private fun findEntry(entryId: String): MobVisibilityEntry? =
        try {
            Query.findById(MobVisibilityEntry::class, entryId)
        } catch (e: Exception) {
            // The entry library is not available yet (server start) or is being reloaded.
            MythicMobsExtension.logger.log(Level.FINE, "[MythicMobs] Entry $entryId unavailable for a visibility rule", e)
            null
        }

    private fun runPass() {
        val context = PassContext(System.currentTimeMillis())
        for ((uuid, rule) in rules) {
            if (context.now < rule.nextDueMillis) continue
            val entity = Bukkit.getEntity(uuid)?.takeIf { it.isValid }
            val age = context.now - rule.createdMillis
            if (shouldForgetRule(entity != null, rule.wasLoaded, age, ENTITY_APPEARANCE_GRACE_MILLIS)) {
                forget(uuid)
                continue
            }
            if (entity == null) continue
            rule.wasLoaded = true
            evaluateSafely(entity, rule, context)
        }
    }

    private fun evaluateSafely(entity: Entity, rule: LiveRule, context: PassContext) {
        try {
            evaluate(entity, rule, context)
            rule.failureLogged = false
        } catch (e: Exception) {
            if (!rule.failureLogged) {
                rule.failureLogged = true
                MythicMobsExtension.logger.log(Level.WARNING, "[MythicMobs] Visibility rule of entry ${rule.entryId} failed", e)
            }
        }
    }

    private fun evaluate(entity: Entity, rule: LiveRule, context: PassContext) {
        val entry = findEntry(rule.entryId)
        if (entry == null) {
            if (missingEntryPolicy(rule.entryResolved) == MissingEntryPolicy.HIDE_FROM_ALL) {
                MythicMobVisibilityService.applyAllowed(entity, emptySet())
            }
            rule.nextDueMillis = context.now + MIN_REFRESH_MILLIS
            return
        }
        rule.entryResolved = true

        val settings = entry.visibilitySettings()
        rule.nextDueMillis = context.now + max(settings.refreshInterval.toMillis(), MIN_REFRESH_MILLIS)
        applyCollision(entity, settings)

        val players = context.playersOf(entity.world)
        val groupEntry = settings.group.get()
        val groupIdOf = groupEntry?.let { group ->
            { id: UUID ->
                context.groupIds.getOrPut(rule.entryId to id) {
                    Optional.ofNullable(players[id]?.let { group.groupId(it)?.id })
                }.orElse(null)
            }
        }
        val candidates = selectCandidates(rule.source, players.keys, groupIdOf)
        val allowed = candidates.filterTo(HashSet()) { id ->
            settings.criteria.isEmpty() ||
                context.criteriaResults.getOrPut(rule.entryId to id) { passes(players[id], settings.criteria) }
        }

        val restricts = shouldRestrict(rule.source, settings.criteria.isNotEmpty())
        if (restricts) {
            MythicMobVisibilityService.applyAllowed(entity, allowed)
            dropTargetHiddenFrom(entity, allowed)
        } else if (MythicMobVisibilityService.isRestricted(entity) || !entity.isVisibleByDefault) {
            // The entry was edited to stop restricting: show the mob again, even if only the flag was left.
            MythicMobVisibilityService.clearRestriction(entity)
        }

        if (settings.abandonRange > 0.0) abandonIfAlone(entity, rule, settings, if (restricts) allowed else candidates, players, context.now)
    }

    /** Not relied on to survive a chunk reload (unverified), so every evaluation makes sure collision is off. */
    private fun applyCollision(entity: Entity, settings: VisibilitySettings) {
        if (settings.collidable) return
        val living = entity as? LivingEntity ?: return
        if (living.isCollidable) living.isCollidable = false
    }

    private fun abandonIfAlone(
        entity: Entity,
        rule: LiveRule,
        settings: VisibilitySettings,
        authorized: Set<UUID>,
        players: Map<UUID, Player>,
        now: Long,
    ) {
        val rangeSquared = settings.abandonRange * settings.abandonRange
        val authorizedNear = authorized.any { id ->
            val player = players[id] ?: return@any false
            val dx = player.x - entity.x
            val dy = player.y - entity.y
            val dz = player.z - entity.z
            dx * dx + dy * dy + dz * dz <= rangeSquared
        }
        val delayMillis = settings.abandonDelay.toMillis().coerceAtLeast(0L)
        if (!rule.abandon.update(now, authorizedNear, delayMillis)) return

        MythicMobsExtension.logger.fine("[MythicMobs] Abandoned mob ${entity.uniqueId} of entry ${rule.entryId} removed")
        entity.remove()
        forget(entity.uniqueId)
        MythicMobVisibilityService.onEntityRemoved(entity.uniqueId)
    }

    private fun passes(player: Player?, criteria: List<Criteria>): Boolean =
        player != null && criteria.matches(player)

    private fun dropTargetHiddenFrom(entity: Entity, allowed: Set<UUID>) {
        val mob = entity as? Mob ?: return
        val target = mob.target as? Player ?: return
        if (target.uniqueId !in allowed) mob.target = null
    }
}
