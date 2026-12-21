package dev.tarkan.titlemanager.bukkit.storage.schema

import java.util.UUID

data class PlayerInfo(
    val uuid: UUID,
    val isSidebarEnabled: Boolean = true,
    val isPlayerListEnabled: Boolean = true,
    val isWelcomeTitleEnabled: Boolean = true,
    val isWelcomeActionbarEnabled: Boolean = true,
    val isBackgroundActionbarEnabled: Boolean = true,
    val isBossBarEnabled: Boolean = true,
)
