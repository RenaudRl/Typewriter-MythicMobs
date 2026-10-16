package com.typewritermc.mythicmobs.services

import java.util.UUID

/** Which mobs of a type a despawn action removes. */
enum class DespawnScope {
    /** Every mob of the type, whoever can see it. */
    ALL,

    /** Only the mobs of the type that the triggering player is allowed to see (unrestricted mobs included). */
    VISIBLE_TO_PLAYER,
}

/**
 * Whether a mob is removed by a despawn of this scope.
 *
 * [allowedViewers] is the set of players allowed to see the mob, or `null` when the mob is not restricted.
 */
internal fun DespawnScope.removes(allowedViewers: Set<UUID>?, triggerId: UUID): Boolean = when (this) {
    DespawnScope.ALL -> true
    DespawnScope.VISIBLE_TO_PLAYER -> allowedViewers == null || triggerId in allowedViewers
}
