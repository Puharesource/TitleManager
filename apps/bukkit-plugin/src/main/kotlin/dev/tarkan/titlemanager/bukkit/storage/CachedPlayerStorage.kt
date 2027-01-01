package dev.tarkan.titlemanager.bukkit.storage

import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import dev.tarkan.titlemanager.minecraft.storage.PlayerPersistence
import dev.tarkan.titlemanager.selection.SelectionHistory
import kotlinx.coroutines.future.await
import org.bukkit.entity.Player
import java.sql.SQLException
import java.util.UUID

internal class CachedPlayerStorage(
    private val persistence: PlayerPersistence<PlayerInfo, SelectionHistory>,
    private val saves: SaveDiagnostics,
) : PlayerStorage {
    private class State(var info: PlayerInfo, val welcomes: MutableMap<String, SelectionHistory>)
    private val cache = mutableMapOf<UUID, State>()
    private val pending = mutableMapOf<UUID, Any>()
    private var closed = false

    override fun get(player: Player) = get(player.uniqueId)

    @Synchronized
    override fun get(uuid: UUID): PlayerInfo {
        val state = cache[uuid]
        if (state == null && uuid in pending) throw UnsupportedOperationException("Player preferences are loading. Please try again.")
        return requireNotNull(state) { "UUID '$uuid' doesn't exist in cache" }.info
    }

    @Synchronized
    override fun cached(uuid: UUID): PlayerInfo? = if (uuid in pending) null else cache[uuid]?.info

    override suspend fun load(uuid: UUID): PlayerInfo {
        val visit = Any()
        val load = synchronized(this) {
            if (closed) throw SQLException("Player storage is closed")
            persistence.load(uuid.toString()).also { pending[uuid] = visit }
        }
        try {
            val result = load.await()
            synchronized(this) {
                if (closed) throw SQLException("Player storage is closed")
                if (pending[uuid] === visit) cache[uuid] = State(result.preferences, result.welcomes.toMutableMap())
            }
            return result.preferences
        } finally {
            synchronized(this) { pending.remove(uuid, visit) }
        }
    }

    @Synchronized
    override fun unload(uuid: UUID) {
        pending.remove(uuid)
        cache.remove(uuid)
    }

    @Synchronized
    override fun welcomeHistory(uuid: UUID, context: String) = cache[uuid]?.welcomes?.get(context)

    @Synchronized
    override fun recordWelcome(uuid: UUID, context: String, history: SelectionHistory) {
        val welcomes = cache[uuid]?.welcomes ?: return
        if (welcomes[context] == history) return
        saves.welcomes.enqueue { persistence.saveWelcome(uuid.toString(), context, history) }
        welcomes[context] = history
    }

    private inline fun update(uuid: UUID, change: PlayerInfo.() -> PlayerInfo) = synchronized(this) {
        val state = requireNotNull(cache[uuid])
        val next = state.info.change()
        if (state.info != next) {
            saves.preferences.enqueue { persistence.savePreferences(uuid.toString(), next) }
            state.info = next
        }
    }

    override suspend fun setBossBarEnabled(uuid: UUID, enabled: Boolean) = update(uuid) { copy(isBossBarEnabled = enabled) }

    override suspend fun setSidebarEnabled(uuid: UUID, enabled: Boolean) = update(uuid) { copy(isSidebarEnabled = enabled) }

    override suspend fun setPlayerListEnabled(uuid: UUID, enabled: Boolean) = update(uuid) { copy(isPlayerListEnabled = enabled) }

    override suspend fun setWelcomeTitleEnabled(uuid: UUID, enabled: Boolean) = update(uuid) { copy(isWelcomeTitleEnabled = enabled) }

    override suspend fun setWelcomeActionbarEnabled(uuid: UUID, enabled: Boolean) = update(uuid) { copy(isWelcomeActionbarEnabled = enabled) }

    override suspend fun setBackgroundActionbarEnabled(uuid: UUID, enabled: Boolean) = update(uuid) { copy(isBackgroundActionbarEnabled = enabled) }

    override fun close() {
        synchronized(this) {
            closed = true
            pending.clear()
            cache.clear()
        }
        persistence.close()
    }
}
