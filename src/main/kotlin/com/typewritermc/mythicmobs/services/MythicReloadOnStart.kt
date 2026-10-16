package com.typewritermc.mythicmobs.services

import com.typewritermc.mythicmobs.FoliaScheduler
import com.typewritermc.mythicmobs.MythicMobsExtension
import org.bukkit.Bukkit
import java.io.File
import java.io.IOException

/**
 * MythicMobs parses its skill files before Typewriter loads its extensions, so a skill line that uses
 * `twvisible` fails at boot ("Failed to load custom condition"). When the condition is used, one
 * `/mm reload` after the extension started makes MythicMobs parse those lines again, now with the
 * condition registered. It runs once per server run: a Typewriter reload keeps the conditions MythicMobs
 * already holds, and they reach the new extension through [VisibleToTargetBridge].
 */
internal object MythicReloadOnStart {
    private const val DONE_KEY = "btc.typewriter.mythicmobs.reload-done"
    private val TOKEN = Regex("""\b(?:typewritervisible|twvisible)\b""", RegexOption.IGNORE_CASE)

    fun runIfNeeded() {
        val mythic = Bukkit.getPluginManager().getPlugin("MythicMobs") ?: return
        if (!mythic.isEnabled || System.getProperty(DONE_KEY) != null) return
        if (SKILL_FOLDERS.none { folderUsesCondition(File(mythic.dataFolder, it)) }) return
        val scheduled = FoliaScheduler.runSyncLater(1L) {
            MythicMobsExtension.logger.info("twvisible is used in the MythicMobs files: running /mm reload once so MythicMobs registers it.")
            if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mm reload")) System.setProperty(DONE_KEY, "true")
        }
        if (scheduled == null) MythicMobsExtension.logger.warning("twvisible is used in the MythicMobs files but /mm reload could not be scheduled: run it once by hand.")
    }

    /** Where MythicMobs reads mobs and skills; the rest of its folder (config, backups) is not scanned. */
    private val SKILL_FOLDERS = listOf("Mobs", "Skills", "Packs")

    fun textUsesCondition(text: String): Boolean = TOKEN.containsMatchIn(text)

    /** True at the first `.yml`/`.yaml` file under [dir] that names the condition; unreadable files are skipped. */
    fun folderUsesCondition(dir: File): Boolean =
        dir.walkTopDown()
            .filter { it.isFile && (it.extension.equals("yml", ignoreCase = true) || it.extension.equals("yaml", ignoreCase = true)) }
            .any { file ->
                try {
                    textUsesCondition(file.readText())
                } catch (e: IOException) {
                    false
                }
            }
}
