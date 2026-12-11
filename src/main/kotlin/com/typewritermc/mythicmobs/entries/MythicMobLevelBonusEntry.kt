package com.typewritermc.mythicmobs.entries

import com.typewritermc.core.books.pages.Colors
import com.typewritermc.core.extension.annotations.Entry
import com.typewritermc.core.extension.annotations.Help
import com.typewritermc.core.extension.annotations.Min
import com.typewritermc.engine.paper.entry.Criteria
import com.typewritermc.engine.paper.entry.StaticEntry
import com.typewritermc.engine.paper.entry.entries.ConstVar
import com.typewritermc.engine.paper.entry.entries.Var
import com.typewritermc.mythicmobs.services.PlayerPick

/**
 * The `MythicMobs Level Bonus` entry raises the level of the MythicMobs mobs that spawn near players.
 *
 * ## How could this be used?
 *
 * A difficulty setting: link `levelBonus` to a fact that an item or a lever sets to 1, 2 or 3, and every
 * mob that spawns near the players who set it gets that many extra levels. What a level is worth (health,
 * damage...) stays defined by the `LevelModifiers` of each mob in MythicMobs.
 *
 * It applies to every mob that MythicMobs spawns, whoever asked for it: MythicMobs spawners, the
 * Spawn Mob action, the MythicMobs Spawner entry or another extension.
 */
@Entry("mythicmobs_level_bonus", "MythicMobs Level Bonus", Colors.RED, "fa6-solid:skull-crossbones")
class MythicMobLevelBonusEntry(
    override val id: String = "",
    override val name: String = "",

    @Help("Levels added to the mobs that spawn near a player. Link it to a fact to make it a difficulty setting. The mob never goes below level 1. 0 = no change. When several of these entries apply to a mob, their bonuses are added.")
    val levelBonus: Var<Double> = ConstVar(0.0),

    @Help("Internal MythicMobs names of the mobs concerned, not case-sensitive. Empty = every mob.")
    val mobTypes: List<String> = emptyList(),

    @Help("Names of the worlds concerned, not case-sensitive. Empty = every world. Leave it empty for dungeons: their worlds get a generated name for each run.")
    val worlds: List<String> = emptyList(),

    @Help("Only the players within this many blocks of the spawn point are taken into account. With nobody in range, the mob keeps its level.")
    @Min(1)
    val radius: Double = 32.0,

    @Help("HIGHEST: the largest bonus among the players in range, so one member of a group using the item is enough. NEAREST: the bonus of the player closest to the spawn point.")
    val playerPick: PlayerPick = PlayerPick.HIGHEST,

    @Help("Criteria a player must meet to be taken into account. Empty = every player in range counts.")
    val criteria: List<Criteria> = emptyList(),

    @Help("Highest level a mob can reach once the bonuses are added (never under 1). When several of these entries apply to a mob, the smallest cap among them is used. A mob that already has a higher level without any bonus keeps it.")
    @Min(1)
    val maxLevel: Double = 100.0,
) : StaticEntry
