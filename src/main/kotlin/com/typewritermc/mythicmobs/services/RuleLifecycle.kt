package com.typewritermc.mythicmobs.services

import java.util.UUID

/**
 * Fixed viewer list written by versions before visibility criteria (`typewriter:visible_to_group`).
 * Still read so mobs saved by those versions stay isolated.
 */
internal object LegacyViewers {

    /** The saved viewers, or `null` when nothing usable was saved (absent, blank or damaged). */
    fun parse(raw: String?): Set<UUID>? {
        if (raw.isNullOrBlank()) return null
        return try {
            raw.split(",").map { UUID.fromString(it.trim()) }.toSet()
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

/**
 * Whether a rule stops being followed.
 *
 * A rule whose mob lived and is now gone is dropped at once. One whose mob has not appeared yet is kept
 * for [graceMillis] (the mob may be added to the world a few ticks after it is bound), then dropped so it
 * does not stay forever for a mob that never made it into the world.
 */
internal fun shouldForgetRule(entityAlive: Boolean, wasEverAlive: Boolean, ageMillis: Long, graceMillis: Long): Boolean =
    when {
        entityAlive -> false
        wasEverAlive -> true
        else -> ageMillis >= graceMillis
    }

/** What a rule does with a mob when the entry that defines it cannot be found. */
internal enum class MissingEntryPolicy {
    /** The entry was read before: keep the visibility the mob last had (a reload may be in progress). */
    KEEP_LAST,

    /** The entry was never read for this mob (just reloaded from disk): hide it rather than expose it. */
    HIDE_FROM_ALL,
}

internal fun missingEntryPolicy(entryEverResolved: Boolean): MissingEntryPolicy =
    if (entryEverResolved) MissingEntryPolicy.KEEP_LAST else MissingEntryPolicy.HIDE_FROM_ALL
