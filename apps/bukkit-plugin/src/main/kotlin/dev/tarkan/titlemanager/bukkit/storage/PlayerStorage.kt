package dev.tarkan.titlemanager.bukkit.storage

import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import dev.tarkan.titlemanager.selection.SelectionHistory
import org.bukkit.entity.Player
import java.io.Closeable
import java.util.UUID

interface PlayerStorage : Closeable {
    fun get(player: Player): PlayerInfo

    fun get(uuid: UUID): PlayerInfo

    fun cached(uuid: UUID): PlayerInfo?

    suspend fun load(uuid: UUID): PlayerInfo

    fun welcomeHistory(uuid: UUID, context: String): SelectionHistory?

    fun recordWelcome(uuid: UUID, context: String, history: SelectionHistory)

    fun unload(uuid: UUID)

    suspend fun setBossBarEnabled(uuid: UUID, enabled: Boolean)

    suspend fun setSidebarEnabled(uuid: UUID, enabled: Boolean)

    suspend fun setPlayerListEnabled(uuid: UUID, enabled: Boolean)

    suspend fun setWelcomeTitleEnabled(uuid: UUID, enabled: Boolean)

    suspend fun setWelcomeActionbarEnabled(uuid: UUID, enabled: Boolean)

    suspend fun setBackgroundActionbarEnabled(uuid: UUID, enabled: Boolean)
}
