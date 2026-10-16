package com.typewritermc.mythicmobs.services

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HarmRuleTest {

    private val authorized = Combatant(UUID.randomUUID(), isPlayer = true)
    private val outsider = Combatant(UUID.randomUUID(), isPlayer = true)
    private val restrictedMob = Combatant(UUID.randomUUID(), isPlayer = false)
    private val freeMob = Combatant(UUID.randomUUID(), isPlayer = false)

    private val viewers: (UUID) -> Set<UUID>? = { id ->
        if (id == restrictedMob.id) setOf(authorized.id) else null
    }

    @Test
    fun `a player who cannot see a restricted mob cannot hurt it`() {
        assertTrue(isHarmBlocked(victim = restrictedMob, actors = listOf(outsider), allowedViewers = viewers))
    }

    @Test
    fun `a player who can see a restricted mob can hurt it`() {
        assertFalse(isHarmBlocked(victim = restrictedMob, actors = listOf(authorized), allowedViewers = viewers))
    }

    @Test
    fun `a restricted mob cannot hurt a player it is hidden from`() {
        assertTrue(isHarmBlocked(victim = outsider, actors = listOf(restrictedMob), allowedViewers = viewers))
    }

    @Test
    fun `a restricted mob can hurt an authorised player`() {
        assertFalse(isHarmBlocked(victim = authorized, actors = listOf(restrictedMob), allowedViewers = viewers))
    }

    @Test
    fun `a blocked cause is caught even when the direct source is an unrestricted projectile`() {
        val projectile = Combatant(UUID.randomUUID(), isPlayer = false)

        assertTrue(isHarmBlocked(victim = restrictedMob, actors = listOf(outsider, projectile), allowedViewers = viewers))
        assertTrue(isHarmBlocked(victim = outsider, actors = listOf(restrictedMob, projectile), allowedViewers = viewers))
    }

    @Test
    fun `unrestricted entities and environmental damage are never blocked`() {
        assertFalse(isHarmBlocked(victim = outsider, actors = listOf(freeMob), allowedViewers = viewers))
        assertFalse(isHarmBlocked(victim = restrictedMob, actors = emptyList(), allowedViewers = viewers))
        assertFalse(isHarmBlocked(victim = freeMob, actors = listOf(outsider), allowedViewers = viewers))
    }

    @Test
    fun `a mob hurting another mob is never blocked`() {
        assertFalse(isHarmBlocked(victim = restrictedMob, actors = listOf(freeMob), allowedViewers = viewers))
    }
}
