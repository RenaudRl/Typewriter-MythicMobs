package com.typewritermc.mythicmobs.entries

import com.typewritermc.core.entries.Entry
import com.typewritermc.core.entries.Ref
import com.typewritermc.engine.paper.entry.Criteria
import com.typewritermc.engine.paper.entry.entries.GroupEntry
import java.time.Duration

/**
 * The settings of an entry that decide who sees the mobs it spawns, read again on every re-evaluation so
 * that editing the entry applies to mobs already alive.
 */
data class VisibilitySettings(
    val criteria: List<Criteria>,
    val group: Ref<GroupEntry>,
    val refreshInterval: Duration,
    val collidable: Boolean,
    val abandonRange: Double,
    val abandonDelay: Duration,
)

/**
 * An entry that spawns mobs under a visibility rule. The rule stores only the entry id, and finds the
 * entry again through the engine's `Query` when it has to be rebuilt or re-evaluated.
 */
interface MobVisibilityEntry : Entry {
    fun visibilitySettings(): VisibilitySettings
}
