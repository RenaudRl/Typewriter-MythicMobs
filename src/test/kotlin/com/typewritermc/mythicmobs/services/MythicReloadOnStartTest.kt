package com.typewritermc.mythicmobs.services

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MythicReloadOnStartTest {

    @Test
    fun `the condition is found inline, in a list and in any case`() {
        assertTrue(MythicReloadOnStart.textUsesCondition("- potion{type=SLOW} @PIR{r=10;conditions=[  - twvisible true ]}"))
        assertTrue(MythicReloadOnStart.textUsesCondition("  TargetConditions:\n  - TypewriterVisible\n"))
        assertTrue(MythicReloadOnStart.textUsesCondition("- damage{a=5} @PIR{r=5;conditions=[  - twvisible false ]}"))
    }

    @Test
    fun `other words containing the name do not count`() {
        assertFalse(MythicReloadOnStart.textUsesCondition("- skill{s=twvisibleBoss}"))
        assertFalse(MythicReloadOnStart.textUsesCondition("Skills:\n- potion{type=SLOW}"))
    }

    @Test
    fun `a yml file deep in the folder is found and other extensions are ignored`() {
        val dir = Files.createTempDirectory("mm").toFile()
        try {
            File(dir, "Skills/arena").mkdirs()
            File(dir, "Skills/notes.txt").writeText("?twvisible")
            assertFalse(MythicReloadOnStart.folderUsesCondition(dir))

            File(dir, "Skills/arena/boss.yaml").writeText("Boss:\n  TargetConditions:\n  - twvisible\n")
            assertTrue(MythicReloadOnStart.folderUsesCondition(dir))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `a missing folder uses nothing`() {
        assertFalse(MythicReloadOnStart.folderUsesCondition(File("does-not-exist-${System.nanoTime()}")))
    }
}
