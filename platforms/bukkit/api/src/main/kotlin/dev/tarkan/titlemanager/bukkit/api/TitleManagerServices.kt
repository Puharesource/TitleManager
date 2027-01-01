package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.bukkit.api.internal.TitleManagerProvider
import org.bukkit.plugin.Plugin

object TitleManagerServices {
    /** Acquire services for this enabled plugin, or null when the service is absent. */
    @JvmStatic
    fun findFor(owner: Plugin): TitleManager? = owner.server.servicesManager.load(TitleManagerProvider::class.java)?.forPlugin(owner)

    /** Acquire services once in onEnable. Owner disable automatically closes the shared handle. */
    @JvmStatic
    fun requireFor(owner: Plugin): TitleManager = checkNotNull(findFor(owner)) { "TitleManager services are not registered." }

    @JvmStatic
    fun transformations(plugin: Plugin): PlaceholderTransformationRegistry = requireNotNull(plugin.server.servicesManager.load(PlaceholderTransformationRegistry::class.java)) {
        "TitleManager transformation registry is not registered."
    }
}
