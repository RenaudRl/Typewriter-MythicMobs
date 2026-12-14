package com.typewritermc.mythicmobs.entries.action

import com.typewritermc.core.books.pages.Colors
import com.typewritermc.core.entries.Ref
import com.typewritermc.core.extension.annotations.Entry
import com.typewritermc.engine.paper.entry.Criteria
import com.typewritermc.engine.paper.entry.Modifier
import com.typewritermc.engine.paper.entry.TriggerableEntry
import com.typewritermc.engine.paper.entry.entries.ActionEntry
import com.typewritermc.engine.paper.entry.entries.ActionTrigger
import com.typewritermc.engine.paper.entry.entries.ConstVar
import com.typewritermc.engine.paper.entry.entries.Var
import com.typewritermc.engine.paper.logger
import com.typewritermc.core.utils.launch
import com.typewritermc.engine.paper.utils.Sync
import io.lumine.mythic.bukkit.MythicBukkit
import io.lumine.mythic.core.utils.MythicUtil
import kotlinx.coroutines.Dispatchers

@Entry("execute_mythicmob_skill", "Executes a MythicMobs skill", Colors.RED, "fa6-solid:bolt-lightning")
/**
 * The `Execute Skill Action` action executes a MythicMobs skill.
 *
 * ## How could this be used?
 * Create fancy particle animations.
 * For example, you can create a little animation when a player opens a door.
 */
class ExecuteSkillActionEntry(
    override val id: String = "",
    override val name: String = "",
    override val triggers: List<Ref<TriggerableEntry>> = emptyList(),
    override val criteria: List<Criteria> = emptyList(),
    override val modifiers: List<Modifier> = emptyList(),
    val skillName: Var<String> = ConstVar(""),
) : ActionEntry {
    override fun ActionTrigger.execute() {
        val skillName = skillName.get(player, context)
        if (MythicBukkit.inst().skillManager.getSkill(skillName).isEmpty) {
            logger.warning("Skill $skillName not found")
            return
        }
        val player = player
        // Actions run off the main thread: damage, potions or teleports from the skill fail there
        // (creative players are skipped by those mechanics, which is why it only "worked" in creative).
        Dispatchers.Sync.launch {
            // castSkill checks isUsable itself with the player's Mythic profile as caster.
            MythicBukkit.inst().apiHelper.castSkill(
                player,
                skillName,
                player,
                player.location,
                // No looked-at entity must give no target, not a null target.
                listOfNotNull(MythicUtil.getTargetedEntity(player)),
                null,
                1f
            )
        }
    }
}
