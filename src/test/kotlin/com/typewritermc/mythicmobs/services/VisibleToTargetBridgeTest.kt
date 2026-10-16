package com.typewritermc.mythicmobs.services

import java.util.UUID
import java.util.function.BiPredicate
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class VisibleToTargetBridgeTest {

    private val caster = UUID.randomUUID()
    private val allowed = UUID.randomUUID()
    private val other = UUID.randomUUID()

    private val registry = HashMap<Any, Any>()
    private val warnings = mutableListOf<String>()
    private val logger = Logger.getAnonymousLogger().apply {
        useParentHandlers = false
        addHandler(object : Handler() {
            override fun publish(record: LogRecord) { warnings += record.message }
            override fun flush() {}
            override fun close() {}
        })
    }
    private val condition = VisibleToTargetCondition(registry, logger)

    private fun onlyAllowed() = BiPredicate<UUID, UUID> { _, target -> target == allowed }

    @Test
    fun `the condition answers through the installed bridge`() {
        VisibleToTargetBridge.install(registry, onlyAllowed())

        assertTrue(condition.relay(caster, allowed))
        assertFalse(condition.relay(caster, other))
    }

    @Test
    fun `a condition kept across a reload asks the newer bridge`() {
        VisibleToTargetBridge.install(registry, BiPredicate { _, _ -> false })
        VisibleToTargetBridge.install(registry, onlyAllowed())

        assertTrue(condition.relay(caster, allowed))
    }

    @Test
    fun `removing an old bridge keeps the newer one`() {
        val old = BiPredicate<UUID, UUID> { _, _ -> false }
        val newer = onlyAllowed()
        VisibleToTargetBridge.install(registry, old)
        VisibleToTargetBridge.install(registry, newer)

        VisibleToTargetBridge.remove(registry, old)

        assertSame(newer, registry[VISIBLE_BRIDGE_KEY])
    }

    @Test
    fun `without a bridge every target passes and one warning asks for a reload`() {
        assertTrue(condition.relay(caster, other))
        assertTrue(condition.relay(caster, other))

        assertEquals(1, warnings.size)
        assertTrue(warnings.single().contains("/mm reload"))
    }

    @Test
    fun `installing a bridge re-arms the warning`() {
        condition.relay(caster, other)
        val handler = onlyAllowed()
        VisibleToTargetBridge.install(registry, handler)
        VisibleToTargetBridge.remove(registry, handler)

        condition.relay(caster, other)

        assertEquals(2, warnings.size)
    }
}
