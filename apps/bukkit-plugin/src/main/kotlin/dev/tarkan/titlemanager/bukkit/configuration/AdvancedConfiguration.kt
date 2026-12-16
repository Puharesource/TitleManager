package dev.tarkan.titlemanager.bukkit.configuration

import kotlinx.serialization.Serializable

@Serializable
data class AdvancedConfiguration(
    val configVersion: Int = 0,
    val debug: Boolean = false,
    val usingConfig: Boolean = true,
    val usingBungeeCord: Boolean = false,
    val checkForUpdates: Boolean = false,
    val databaseConnectionString: String = ""
)
