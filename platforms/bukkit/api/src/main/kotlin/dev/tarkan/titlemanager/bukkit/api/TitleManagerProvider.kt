package dev.tarkan.titlemanager.bukkit.api

import org.bukkit.plugin.Plugin

/** Bukkit service behind [TitleManagerServices.requireFor]. */
interface TitleManagerProvider {
    fun forPlugin(owner: Plugin): TitleManager
}
