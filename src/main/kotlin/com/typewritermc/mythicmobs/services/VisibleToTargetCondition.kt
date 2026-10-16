package com.typewritermc.mythicmobs.services

import io.lumine.mythic.api.adapters.AbstractEntity
import io.lumine.mythic.api.skills.conditions.IEntityComparisonCondition
import io.lumine.mythic.bukkit.events.MythicConditionLoadEvent
import org.bukkit.Bukkit
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import java.util.UUID
import java.util.function.BiPredicate
import java.util.logging.Logger

/**
 * MythicMobs target condition `typewritervisible` (alias `twvisible`): true when the target is allowed to
 * see the caster. A caster that is not restricted is seen by everybody.
 *
 * It covers the skill effects that do not go through a damage event (potions, throws, teleports...) when
 * a skill author adds it as a target condition, for example
 * `- potion{type=SLOW;duration=100} @PlayersInRadius{r=10;conditions=[  - twvisible true ]}`.
 *
 * MythicMobs keeps the condition instances it parsed across a Typewriter reload, and the reload closes the
 * class loader of this class. A kept instance therefore holds no extension state and only uses JDK and
 * MythicMobs types at check time: it asks the running extension through [VisibleToTargetBridge].
 */
class VisibleToTargetCondition(
    private val registry: MutableMap<Any, Any> = System.getProperties(),
    private val logger: Logger = Bukkit.getLogger(),
) : IEntityComparisonCondition {

    override fun check(caster: AbstractEntity, target: AbstractEntity): Boolean {
        if (!target.isPlayer) return true
        return try {
            relay(caster.uniqueId, target.uniqueId)
        } catch (e: LinkageError) {
            warnStale()
            true
        }
    }

    /** Asks the current bridge; true (after one warning) when there is none, so no skill is blocked server-wide. */
    internal fun relay(caster: UUID, target: UUID): Boolean {
        val handler = registry[VISIBLE_BRIDGE_KEY]
        if (handler !is BiPredicate<*, *>) {
            warnStale()
            return true
        }
        @Suppress("UNCHECKED_CAST")
        return (handler as BiPredicate<UUID, UUID>).test(caster, target)
    }

    private fun warnStale() {
        if (registry.putIfAbsent(VISIBLE_STALE_WARNED_KEY, true) == null) {
            logger.warning(VISIBLE_STALE_MESSAGE)
        }
    }
}

// Constants are inlined where used, so a condition kept across an extension reload needs no extension class.
internal const val VISIBLE_BRIDGE_KEY = "btc.typewriter.mythicmobs.visible-to-target-bridge"
internal const val VISIBLE_STALE_WARNED_KEY = "btc.typewriter.mythicmobs.visible-to-target-bridge.stale-warned"
private const val VISIBLE_STALE_MESSAGE =
    "twvisible: the MythicMobs condition is out of date (Typewriter was reloaded or stopped). Run /mm reload."

/**
 * The link between conditions that MythicMobs keeps and the extension that is running now: a
 * [BiPredicate] (caster UUID, target UUID) in a shared registry, so only JDK types cross it.
 */
internal object VisibleToTargetBridge {
    /** True when [target] may see [caster]; an unrestricted caster is seen by everybody. */
    fun visibilityHandler(): BiPredicate<UUID, UUID> = BiPredicate { caster, target ->
        val allowed = MythicMobVisibilityService.allowedViewers(caster) ?: return@BiPredicate true
        target in allowed
    }

    /** Makes [handler] the current bridge and re-arms the stale warning. */
    fun install(registry: MutableMap<Any, Any>, handler: BiPredicate<UUID, UUID>) {
        registry[VISIBLE_BRIDGE_KEY] = handler
        registry.remove(VISIBLE_STALE_WARNED_KEY)
    }

    /** Removes the bridge only when it is still [handler]: a newer load may already have replaced it. */
    fun remove(registry: MutableMap<Any, Any>, handler: BiPredicate<UUID, UUID>) {
        registry.remove(VISIBLE_BRIDGE_KEY, handler)
    }
}

/** Registers [VisibleToTargetCondition] when MythicMobs parses a skill line that names it. */
object VisibleToTargetConditionListener : Listener {
    @EventHandler
    fun onConditionLoad(event: MythicConditionLoadEvent) {
        if (event.conditionName.lowercase() in CONDITION_NAMES) event.register(VisibleToTargetCondition())
    }
}

internal val CONDITION_NAMES = setOf("typewritervisible", "twvisible")
