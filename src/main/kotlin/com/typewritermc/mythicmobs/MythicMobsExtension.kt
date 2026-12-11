package com.typewritermc.mythicmobs

import com.typewritermc.core.extension.annotations.Singleton
import com.typewritermc.mythicmobs.services.MythicMobLevelBonus
import com.typewritermc.mythicmobs.services.MythicMobVisibilityGuard
import com.typewritermc.mythicmobs.services.MythicMobVisibilityRules
import com.typewritermc.mythicmobs.services.MythicMobVisibilityService
import com.typewritermc.mythicmobs.services.VisibleToTargetBridge
import com.typewritermc.mythicmobs.services.VisibleToTargetConditionListener
import org.bukkit.Bukkit
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import java.util.UUID
import java.util.function.BiPredicate
import java.util.logging.Logger

@Singleton
object MythicMobsExtension : Listener {

    private val plugin by lazy { Bukkit.getPluginManager().getPlugin("TypeWriter")!! }
    val logger: Logger = Logger.getLogger("MythicMobsExtension")

    private val listeners: List<Listener> by lazy {
        listOf(this, MythicMobVisibilityService, MythicMobVisibilityGuard, MythicMobVisibilityRules, VisibleToTargetConditionListener, MythicMobLevelBonus)
    }

    private var visibleBridge: BiPredicate<UUID, UUID>? = null

    /** Registers the listeners of the extension. Safe to call again: the previous registration is removed first. */
    fun init() {
        shutdown()
        listeners.forEach { Bukkit.getPluginManager().registerEvents(it, plugin) }
        visibleBridge = VisibleToTargetBridge.visibilityHandler().also { VisibleToTargetBridge.install(System.getProperties(), it) }
        logger.info("MythicMobsExtension listeners registered.")
    }

    /**
     * Unregisters the listeners. They belong to the Typewriter plugin, which outlives an extension reload,
     * so without this the previous generation would keep reacting to events on stale state.
     */
    fun shutdown() {
        listeners.forEach { HandlerList.unregisterAll(it) }
        visibleBridge?.let { VisibleToTargetBridge.remove(System.getProperties(), it) }
        visibleBridge = null
    }
}
