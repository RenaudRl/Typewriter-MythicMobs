package com.typewritermc.mythicmobs.services

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DespawnScopeTest {

    private val trigger = UUID.randomUUID()
    private val other = UUID.randomUUID()

    @Test
    fun `scope ALL removes every mob whoever can see it`() {
        assertTrue(DespawnScope.ALL.removes(allowedViewers = setOf(other), triggerId = trigger))
        assertTrue(DespawnScope.ALL.removes(allowedViewers = null, triggerId = trigger))
    }

    @Test
    fun `scope VISIBLE_TO_PLAYER removes the mobs the trigger may see and unrestricted ones`() {
        assertTrue(DespawnScope.VISIBLE_TO_PLAYER.removes(allowedViewers = setOf(trigger, other), triggerId = trigger))
        assertTrue(DespawnScope.VISIBLE_TO_PLAYER.removes(allowedViewers = null, triggerId = trigger))
    }

    @Test
    fun `scope VISIBLE_TO_PLAYER leaves the mobs of other groups alone`() {
        assertFalse(DespawnScope.VISIBLE_TO_PLAYER.removes(allowedViewers = setOf(other), triggerId = trigger))
    }
}
