package com.typewritermc.mythicmobs.services

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

/** The rule stored in a mob's persistent data: the entry it reads its settings from, and its source. */
internal data class PersistedRule(val entryId: String, val source: CandidateSource)

/**
 * Text form of a [PersistedRule], stored in the mob's PDC so the rule survives chunk reloads and restarts.
 *
 * Fields are URL-encoded because entry and group ids are free text. [decode] returns `null` on anything it
 * does not recognise, so a damaged value just leaves the mob unrestricted instead of failing a chunk load.
 */
internal object VisibilityRuleCodec {

    private const val VERSION = "v1"
    private const val SEPARATOR = "|"
    private const val KIND_TRIGGER = "trigger"
    private const val KIND_GROUP = "group"
    private const val KIND_EVERYONE = "everyone"
    private const val NONE = "-"
    private const val FIELD_COUNT = 5

    fun encode(rule: PersistedRule): String {
        val (kind, groupId, triggerId) = when (val source = rule.source) {
            is CandidateSource.Trigger -> Triple(KIND_TRIGGER, NONE, source.playerId.toString())
            is CandidateSource.Group -> Triple(KIND_GROUP, escape(source.groupId), source.triggerId.toString())
            is CandidateSource.Everyone -> Triple(KIND_EVERYONE, NONE, NONE)
        }
        return listOf(VERSION, escape(rule.entryId), kind, groupId, triggerId).joinToString(SEPARATOR)
    }

    fun decode(raw: String): PersistedRule? {
        val fields = raw.split(SEPARATOR)
        if (fields.size != FIELD_COUNT || fields[0] != VERSION) return null
        val entryId = unescape(fields[1]) ?: return null
        val source = when (fields[2]) {
            KIND_TRIGGER -> CandidateSource.Trigger(parseUuid(fields[4]) ?: return null)
            KIND_GROUP -> CandidateSource.Group(
                groupId = unescape(fields[3]) ?: return null,
                triggerId = parseUuid(fields[4]) ?: return null,
            )
            KIND_EVERYONE -> CandidateSource.Everyone
            else -> return null
        }
        return PersistedRule(entryId, source)
    }

    private fun escape(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

    private fun unescape(value: String): String? =
        try {
            URLDecoder.decode(value, StandardCharsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun parseUuid(value: String): UUID? =
        try {
            UUID.fromString(value)
        } catch (_: IllegalArgumentException) {
            null
        }
}
