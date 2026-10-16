package com.typewritermc.mythicmobs.services

import java.util.UUID

/**
 * Where the players allowed to see a mob are picked from, before the entry criteria narrow them down.
 *
 * It is stored with the mob (see [VisibilityRuleCodec]) so the rule can be rebuilt after a reload.
 */
internal sealed interface CandidateSource {
    /** Only the player who triggered the spawn. */
    data class Trigger(val playerId: UUID) : CandidateSource

    /**
     * The online members of group [groupId]. [triggerId] is the fallback when the group entry is gone,
     * which is also what the pre-criteria behaviour did when the trigger had no group.
     */
    data class Group(val groupId: String, val triggerId: UUID) : CandidateSource

    /** Every player of the mob's world. */
    data object Everyone : CandidateSource
}

/**
 * Picks the source of a new rule. A configured group wins over [restrictToTrigger]; a group the trigger
 * does not belong to falls back to the trigger alone, as before.
 */
internal fun chooseSource(
    groupConfigured: Boolean,
    triggerGroupId: String?,
    restrictToTrigger: Boolean,
    triggerId: UUID,
): CandidateSource = when {
    groupConfigured && triggerGroupId != null -> CandidateSource.Group(triggerGroupId, triggerId)
    groupConfigured || restrictToTrigger -> CandidateSource.Trigger(triggerId)
    else -> CandidateSource.Everyone
}

/** A mob hides from somebody only when its source is narrower than everyone, or criteria apply. */
internal fun shouldRestrict(source: CandidateSource, hasCriteria: Boolean): Boolean =
    source !is CandidateSource.Everyone || hasCriteria

/**
 * The players of [onlinePlayerIds] that [source] designates, before any criteria.
 *
 * [groupIdOf] reads the group of a player; `null` means the group entry no longer exists, in which case
 * a group source degrades to its trigger.
 */
internal fun selectCandidates(
    source: CandidateSource,
    onlinePlayerIds: Collection<UUID>,
    groupIdOf: ((UUID) -> String?)?,
): Set<UUID> = when (source) {
    is CandidateSource.Everyone -> onlinePlayerIds.toSet()
    is CandidateSource.Trigger -> onlinePlayerIds.filterTo(HashSet()) { it == source.playerId }
    is CandidateSource.Group ->
        if (groupIdOf == null) onlinePlayerIds.filterTo(HashSet()) { it == source.triggerId }
        else onlinePlayerIds.filterTo(HashSet()) { groupIdOf(it) == source.groupId }
}

/** Who has to be shown or hidden the mob so that exactly [VisibilityChange.toShow] and the rest see it. */
internal data class VisibilityChange(val toShow: Set<UUID>, val toHide: Set<UUID>) {
    val isEmpty: Boolean get() = toShow.isEmpty() && toHide.isEmpty()
}

/**
 * Differences between who currently sees a mob and who [allowed] to.
 *
 * [currentlyVisible] is `null` the first time a mob is restricted: every online player may still see it
 * then, so all of [onlinePlayerIds] outside [allowed] are hidden and every allowed player is shown.
 */
internal fun diffVisibility(
    currentlyVisible: Set<UUID>?,
    allowed: Set<UUID>,
    onlinePlayerIds: Collection<UUID>,
): VisibilityChange {
    val known = currentlyVisible ?: emptySet()
    val toHide = (currentlyVisible ?: onlinePlayerIds.toSet()) - allowed
    return VisibilityChange(toShow = allowed - known, toHide = toHide)
}
