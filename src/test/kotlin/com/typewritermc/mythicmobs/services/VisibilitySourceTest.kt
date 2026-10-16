package com.typewritermc.mythicmobs.services

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VisibilitySourceTest {

    private val alice = UUID.randomUUID()
    private val bob = UUID.randomUUID()
    private val carol = UUID.randomUUID()
    private val online = listOf(alice, bob, carol)

    @Test
    fun `a configured group the trigger belongs to becomes a group source`() {
        val source = chooseSource(groupConfigured = true, triggerGroupId = "party", restrictToTrigger = false, triggerId = alice)

        assertEquals(CandidateSource.Group("party", alice), source)
    }

    @Test
    fun `a configured group the trigger is not in falls back to the trigger alone`() {
        val source = chooseSource(groupConfigured = true, triggerGroupId = null, restrictToTrigger = false, triggerId = alice)

        assertEquals(CandidateSource.Trigger(alice), source)
    }

    @Test
    fun `the group wins over the trigger-only flag`() {
        val source = chooseSource(groupConfigured = true, triggerGroupId = "party", restrictToTrigger = true, triggerId = alice)

        assertEquals(CandidateSource.Group("party", alice), source)
    }

    @Test
    fun `the trigger-only flag without a group restricts to the trigger`() {
        val source = chooseSource(groupConfigured = false, triggerGroupId = null, restrictToTrigger = true, triggerId = alice)

        assertEquals(CandidateSource.Trigger(alice), source)
    }

    @Test
    fun `no group and no flag leaves everyone as candidates`() {
        val source = chooseSource(groupConfigured = false, triggerGroupId = null, restrictToTrigger = false, triggerId = alice)

        assertEquals(CandidateSource.Everyone, source)
    }

    @Test
    fun `everyone without criteria is not a restriction, so the old behaviour is untouched`() {
        assertFalse(shouldRestrict(CandidateSource.Everyone, hasCriteria = false))
    }

    @Test
    fun `everyone with criteria is a restriction`() {
        assertTrue(shouldRestrict(CandidateSource.Everyone, hasCriteria = true))
    }

    @Test
    fun `a narrow source is a restriction even without criteria`() {
        assertTrue(shouldRestrict(CandidateSource.Trigger(alice), hasCriteria = false))
        assertTrue(shouldRestrict(CandidateSource.Group("party", alice), hasCriteria = false))
    }

    @Test
    fun `the trigger source selects the trigger only while online`() {
        assertEquals(setOf(alice), selectCandidates(CandidateSource.Trigger(alice), online, null))
        assertEquals(emptySet(), selectCandidates(CandidateSource.Trigger(alice), listOf(bob), null))
    }

    @Test
    fun `the group source selects the online members of that group id only`() {
        val groups = mapOf(alice to "party", bob to "party", carol to "other")

        val selected = selectCandidates(CandidateSource.Group("party", alice), online) { groups[it] }

        assertEquals(setOf(alice, bob), selected)
    }

    @Test
    fun `a member who left the group is no longer a candidate`() {
        var groups = mapOf(alice to "party", bob to "party")
        val source = CandidateSource.Group("party", alice)
        val before = selectCandidates(source, online) { groups[it] }

        groups = mapOf(alice to "party")
        val after = selectCandidates(source, online) { groups[it] }

        assertEquals(setOf(alice, bob), before)
        assertEquals(setOf(alice), after)
    }

    @Test
    fun `the group source degrades to the trigger when the group entry is gone`() {
        val selected = selectCandidates(CandidateSource.Group("party", alice), online, groupIdOf = null)

        assertEquals(setOf(alice), selected)
    }

    @Test
    fun `the everyone source selects all online players`() {
        assertEquals(online.toSet(), selectCandidates(CandidateSource.Everyone, online, null))
    }

    @Test
    fun `the first restriction hides everyone not allowed and shows the allowed`() {
        val change = diffVisibility(currentlyVisible = null, allowed = setOf(alice), onlinePlayerIds = online)

        assertEquals(setOf(alice), change.toShow)
        assertEquals(setOf(bob, carol), change.toHide)
    }

    @Test
    fun `a later pass changes only the differences`() {
        val change = diffVisibility(currentlyVisible = setOf(alice, bob), allowed = setOf(bob, carol), onlinePlayerIds = online)

        assertEquals(setOf(carol), change.toShow)
        assertEquals(setOf(alice), change.toHide)
    }

    @Test
    fun `an unchanged set produces no work`() {
        val change = diffVisibility(currentlyVisible = setOf(alice), allowed = setOf(alice), onlinePlayerIds = online)

        assertTrue(change.isEmpty)
    }

    @Test
    fun `a player who fails the criteria is hidden then shown again when they pass`() {
        val hidden = diffVisibility(currentlyVisible = setOf(alice, bob), allowed = setOf(alice), onlinePlayerIds = online)
        val shown = diffVisibility(currentlyVisible = setOf(alice), allowed = setOf(alice, bob), onlinePlayerIds = online)

        assertEquals(setOf(bob), hidden.toHide)
        assertEquals(setOf(bob), shown.toShow)
    }

    @Test
    fun `the persisted rule round-trips with awkward ids`() {
        val rules = listOf(
            PersistedRule("entry|with|bars and spaces", CandidateSource.Trigger(alice)),
            PersistedRule("e", CandidateSource.Group("grp|1 é", bob)),
            PersistedRule("e2", CandidateSource.Everyone),
        )

        rules.forEach { assertEquals(it, VisibilityRuleCodec.decode(VisibilityRuleCodec.encode(it))) }
    }

    @Test
    fun `a damaged persisted rule is ignored instead of failing`() {
        listOf("", "garbage", "v2|e|trigger|-|$alice", "v1|e|trigger|-|not-a-uuid", "v1|e|unknown|-|-", "v1|e|group|%ZZ|$alice")
            .forEach { assertNull(VisibilityRuleCodec.decode(it), "should reject '$it'") }
    }
}
