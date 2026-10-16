package com.typewritermc.mythicmobs.services

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RuleLifecycleTest {

    private val grace = 5_000L

    @Test
    fun `a rule whose mob is alive is kept`() {
        assertFalse(shouldForgetRule(entityAlive = true, wasEverAlive = true, ageMillis = 1_000_000, graceMillis = grace))
    }

    @Test
    fun `a rule whose mob lived and is gone is dropped at once`() {
        assertTrue(shouldForgetRule(entityAlive = false, wasEverAlive = true, ageMillis = 0, graceMillis = grace))
    }

    @Test
    fun `a rule whose mob has not appeared yet is kept during the grace period`() {
        assertFalse(shouldForgetRule(entityAlive = false, wasEverAlive = false, ageMillis = grace - 1, graceMillis = grace))
    }

    @Test
    fun `a rule whose mob never appeared expires after the grace period`() {
        assertTrue(shouldForgetRule(entityAlive = false, wasEverAlive = false, ageMillis = grace, graceMillis = grace))
    }

    @Test
    fun `a mob reloaded before its entry is available is hidden, one already read keeps its state`() {
        assertEquals(MissingEntryPolicy.HIDE_FROM_ALL, missingEntryPolicy(entryEverResolved = false))
        assertEquals(MissingEntryPolicy.KEEP_LAST, missingEntryPolicy(entryEverResolved = true))
    }

    @Test
    fun `the legacy viewer list saved by older versions is read back`() {
        val first = UUID.randomUUID()
        val second = UUID.randomUUID()

        assertEquals(setOf(first, second), LegacyViewers.parse("$first, $second"))
    }

    @Test
    fun `nothing usable saved yields no legacy restriction`() {
        assertNull(LegacyViewers.parse(null))
        assertNull(LegacyViewers.parse("  "))
        assertNull(LegacyViewers.parse("${UUID.randomUUID()},not-a-uuid"))
    }
}
