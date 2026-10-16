package com.typewritermc.mythicmobs.services

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AbandonTimerTest {

    private val delay = 10_000L

    @Test
    fun `the mob is abandoned once no authorised player was near for the delay`() {
        val timer = AbandonTimer()

        assertFalse(timer.update(nowMillis = 1_000, authorizedPlayerNear = false, delayMillis = delay))
        assertFalse(timer.update(nowMillis = 10_999, authorizedPlayerNear = false, delayMillis = delay))
        assertTrue(timer.update(nowMillis = 11_000, authorizedPlayerNear = false, delayMillis = delay))
    }

    @Test
    fun `a player coming back restarts the countdown`() {
        val timer = AbandonTimer()
        timer.update(nowMillis = 0, authorizedPlayerNear = false, delayMillis = delay)

        timer.update(nowMillis = 9_000, authorizedPlayerNear = true, delayMillis = delay)

        assertFalse(timer.update(nowMillis = 12_000, authorizedPlayerNear = false, delayMillis = delay))
        assertFalse(timer.update(nowMillis = 21_999, authorizedPlayerNear = false, delayMillis = delay))
        assertTrue(timer.update(nowMillis = 22_000, authorizedPlayerNear = false, delayMillis = delay))
    }

    @Test
    fun `a player staying near never abandons the mob`() {
        val timer = AbandonTimer()

        assertFalse(timer.update(nowMillis = 0, authorizedPlayerNear = true, delayMillis = delay))
        assertFalse(timer.update(nowMillis = 1_000_000, authorizedPlayerNear = true, delayMillis = delay))
    }

    @Test
    fun `a shorter delay edited while the mob lives applies on the next pass`() {
        val timer = AbandonTimer()
        timer.update(nowMillis = 0, authorizedPlayerNear = false, delayMillis = delay)

        assertTrue(timer.update(nowMillis = 3_000, authorizedPlayerNear = false, delayMillis = 2_000))
    }
}
