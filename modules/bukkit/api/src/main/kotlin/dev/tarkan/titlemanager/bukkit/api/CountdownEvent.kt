package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.event.Event
import org.bukkit.event.HandlerList
import org.bukkit.plugin.Plugin
import java.util.UUID

/** An observation of a committed transition. Subscribe to the concrete event classes in Bukkit. */
sealed class CountdownEvent(
    val owner: Plugin,
    val id: String,
    val playerUniqueId: UUID?,
    val snapshot: CountdownSnapshot
) : Event()

class CountdownStartEvent(owner: Plugin, id: String, playerUniqueId: UUID?, snapshot: CountdownSnapshot) :
    CountdownEvent(owner, id, playerUniqueId, snapshot) {
    override fun getHandlers() = handlerList

    companion object {
        private val handlerList = HandlerList()
        @JvmStatic fun getHandlerList() = handlerList
    }
}

class CountdownPauseEvent(owner: Plugin, id: String, playerUniqueId: UUID?, snapshot: CountdownSnapshot) :
    CountdownEvent(owner, id, playerUniqueId, snapshot) {
    override fun getHandlers() = handlerList

    companion object {
        private val handlerList = HandlerList()
        @JvmStatic fun getHandlerList() = handlerList
    }
}

class CountdownResumeEvent(owner: Plugin, id: String, playerUniqueId: UUID?, snapshot: CountdownSnapshot) :
    CountdownEvent(owner, id, playerUniqueId, snapshot) {
    override fun getHandlers() = handlerList

    companion object {
        private val handlerList = HandlerList()
        @JvmStatic fun getHandlerList() = handlerList
    }
}

class CountdownAdjustEvent(owner: Plugin, id: String, playerUniqueId: UUID?, snapshot: CountdownSnapshot) :
    CountdownEvent(owner, id, playerUniqueId, snapshot) {
    override fun getHandlers() = handlerList

    companion object {
        private val handlerList = HandlerList()
        @JvmStatic fun getHandlerList() = handlerList
    }
}

class CountdownResetEvent(owner: Plugin, id: String, playerUniqueId: UUID?, snapshot: CountdownSnapshot) :
    CountdownEvent(owner, id, playerUniqueId, snapshot) {
    override fun getHandlers() = handlerList

    companion object {
        private val handlerList = HandlerList()
        @JvmStatic fun getHandlerList() = handlerList
    }
}

class CountdownCancelEvent(owner: Plugin, id: String, playerUniqueId: UUID?, snapshot: CountdownSnapshot) :
    CountdownEvent(owner, id, playerUniqueId, snapshot) {
    override fun getHandlers() = handlerList

    companion object {
        private val handlerList = HandlerList()
        @JvmStatic fun getHandlerList() = handlerList
    }
}

class CountdownCompleteEvent(owner: Plugin, id: String, playerUniqueId: UUID?, snapshot: CountdownSnapshot) :
    CountdownEvent(owner, id, playerUniqueId, snapshot) {
    override fun getHandlers() = handlerList

    companion object {
        private val handlerList = HandlerList()
        @JvmStatic fun getHandlerList() = handlerList
    }
}

/** [missed] means a later crossing or completion superseded this warning in the same update. */
class CountdownMilestoneEvent(
    owner: Plugin,
    id: String,
    playerUniqueId: UUID?,
    snapshot: CountdownSnapshot,
    val threshold: TitleManagerDuration,
    val missed: Boolean
) : CountdownEvent(owner, id, playerUniqueId, snapshot) {
    override fun getHandlers() = handlerList

    companion object {
        private val handlerList = HandlerList()
        @JvmStatic fun getHandlerList() = handlerList
    }
}
