package com.typewritermc.mythicmobs.services

/**
 * Counts how long a mob has had no authorised player close enough, to decide when it is abandoned.
 *
 * The clock is passed in, so the caller owns time. The delay is passed on every call because the entry
 * that defines it can be edited while the mob lives.
 */
internal class AbandonTimer {

    private var emptySinceMillis: Long? = null

    /**
     * Records one observation and returns `true` once the mob has been alone for at least [delayMillis].
     * Any observation with an authorised player nearby restarts the countdown.
     */
    fun update(nowMillis: Long, authorizedPlayerNear: Boolean, delayMillis: Long): Boolean {
        if (authorizedPlayerNear) {
            emptySinceMillis = null
            return false
        }
        val since = emptySinceMillis ?: nowMillis.also { emptySinceMillis = it }
        return nowMillis - since >= delayMillis
    }
}
