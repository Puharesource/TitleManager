package dev.tarkan.titlemanager.bukkit.api

import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.ServicePriority
import java.util.IdentityHashMap
import java.util.logging.Level

/** Bukkit service behind [TitleManagerServices.requireFor]. */
class TitleManagerProvider private constructor(private val host: Plugin, private val api: TitleManagerApi) {
    private val slots = SessionSlots()
    private val owners = IdentityHashMap<Plugin, TitleManager>()
    private var closed = false

    fun forPlugin(owner: Plugin): TitleManager {
        check(host.server.isPrimaryThread) { "Acquire TitleManager on the server thread" }
        check(!closed && host.isEnabled && owner.isEnabled && owner.server === host.server) { "TitleManager requires an enabled plugin" }
        return owners.getOrPut(owner) { TitleManager(owner, api, slots) }
    }

    private val listener = object : Listener {
        @EventHandler(priority = EventPriority.MONITOR)
        fun quit(event: PlayerQuitEvent) {
            slots.disconnect(event.player)
        }

        @EventHandler
        fun disabled(event: PluginDisableEvent) {
            owners.remove(event.plugin)?.let(::retire)
        }
    }

    private fun retire(manager: TitleManager) {
        try {
            manager.scope.close()
        } catch (failure: Exception) {
            // A transport failure must not prevent the remaining owners and the host from stopping.
            host.logger.log(Level.WARNING, "Failed to clean up services for ${manager.owner.name}", failure)
        }
    }

    private fun shutdown() {
        if (closed) return
        closed = true
        host.server.servicesManager.unregister(TitleManagerProvider::class.java, this)
        HandlerList.unregisterAll(listener)
        owners.values.forEach(::retire)
        owners.clear()
    }

    companion object {
        /** Publish once at host startup. Close the registration before shutting down the runtime. */
        @JvmStatic
        fun install(host: Plugin, api: TitleManagerApi): AutoCloseable {
            val provider = TitleManagerProvider(host, api)
            try {
                host.server.pluginManager.registerEvents(provider.listener, host)
                host.server.servicesManager.register(TitleManagerProvider::class.java, provider, host, ServicePriority.Normal)
                return AutoCloseable { provider.shutdown() }
            } catch (failure: Throwable) {
                provider.shutdown()
                throw failure
            }
        }
    }
}
