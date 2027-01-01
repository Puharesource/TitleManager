package dev.tarkan.titlemanager.bukkit.api.internal

import dev.tarkan.titlemanager.bukkit.api.TitleManager
import org.bukkit.plugin.Plugin

/** @suppress */
interface TitleManagerProvider {
    fun forPlugin(owner: Plugin): TitleManager
}
