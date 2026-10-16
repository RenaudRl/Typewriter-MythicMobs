package com.typewritermc.mythicmobs

import com.typewritermc.core.extension.Initializable
import com.typewritermc.core.extension.annotations.Singleton
import com.typewritermc.engine.paper.logger
import com.typewritermc.mythicmobs.services.MythicMobPacketFilter
import com.typewritermc.mythicmobs.services.MythicMobVisibilityRules
import com.typewritermc.mythicmobs.services.MythicMobVisibilityService
import com.typewritermc.mythicmobs.services.MythicReloadOnStart

@Singleton
object Initializer : Initializable {
    override suspend fun initialize() {
        logger.info("MythicMobsExtension initialized.")
        MythicMobsExtension.init()
        MythicMobPacketFilter.register()
        MythicMobVisibilityService.start()
        MythicMobVisibilityRules.start()
        MythicReloadOnStart.runIfNeeded()
    }

    override suspend fun shutdown() {
        MythicMobVisibilityRules.stop()
        MythicMobVisibilityService.stop()
        MythicMobsExtension.shutdown()
        MythicMobPacketFilter.unregister()
    }
}
