package dev.tarkan.titlemanager.bukkit.api

import org.bukkit.plugin.Plugin

object TitleManagerServices {
    @JvmStatic
    fun transformations(plugin: Plugin): PlaceholderTransformationRegistry =
        requireNotNull(plugin.server.servicesManager.load(PlaceholderTransformationRegistry::class.java)) {
            "TitleManager transformation registry is not registered."
        }

    @JvmStatic
    fun get(plugin: Plugin): TitleManagerApi? {
        return plugin.server.servicesManager.load(TitleManagerApi::class.java)
    }

    @JvmStatic
    fun require(plugin: Plugin): TitleManagerApi {
        return requireNotNull(get(plugin)) { "TitleManager API is not registered." }
    }
}
