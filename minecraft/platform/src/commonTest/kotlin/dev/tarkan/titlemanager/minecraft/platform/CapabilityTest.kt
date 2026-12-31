@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

package dev.tarkan.titlemanager.minecraft.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class CapabilityTest {
    private val player = PlayerConnection("one", "first")

    @Test
    fun commandSupportCanBeAddedWithoutChangingAReadOnlyHost() {
        val commands = mutableListOf<String>()
        val builder = MinecraftPlatform.builder()
            .provide(Capabilities.playerData, PlayerData { "Alex" })
            .provide(Capabilities.permissions, Permissions { recipient, node -> recipient == player && node == "greet" })
        val readOnly = builder.build()
        val withCommands = builder
            .provide(Capabilities.commands, Commands { _, command -> commands.add(command) })
            .build()

        fun greet(host: MinecraftPlatform): Support {
            var name: String? = null
            host.request(Capabilities.playerData, player) { name = it.name(player) }
            var granted = false
            host.request(Capabilities.permissions, player) { granted = it.allows(player, "greet") }
            check(granted && name != null)
            return host.request(Capabilities.commands, player) { it.dispatch(player, "say Hello, $name") }
        }

        assertEquals(SupportLevel.UNAVAILABLE, greet(readOnly).level)
        assertEquals(SupportLevel.FULL, greet(withCommands).level)
        assertEquals(listOf("say Hello, Alex"), commands)
        assertEquals(SupportLevel.UNAVAILABLE, withCommands.support(Capabilities.titles).level)
    }

    @Test
    fun disconnectCancelsOnlyThePendingGreetingForThatConnection() {
        val pending = mutableListOf<Task>()
        val listeners = mutableListOf<DisconnectListener>()
        val scheduler = Scheduler { _, _, task ->
            pending.add(task)
            AutoCloseable { pending.remove(task) }
        }
        val events = Events { listener ->
            listeners.add(listener)
            AutoCloseable { listeners.remove(listener) }
        }
        val host = MinecraftPlatform.builder()
            .provide(Capabilities.scheduling, scheduler)
            .provide(Capabilities.events, events)
            .build()

        val greetings = mutableListOf<PlayerConnection>()
        val other = PlayerConnection("two", "second")
        for (recipient in listOf(player, other)) {
            host.request(Capabilities.scheduling, recipient) { clock ->
                val job = clock.schedule(recipient, 10) { greetings.add(recipient) }
                host.request(Capabilities.events, null) { source ->
                    source.onDisconnect { if (it == recipient) job.close() }
                }
            }
        }
        listeners.forEach { it.disconnected(player) }
        pending.forEach { it.run() }
        assertEquals(listOf(other), greetings)
    }

    @Test
    fun eachRequestUsesCurrentRecipientEvidenceRegardlessOfPlatformSupport() {
        var access = SupportLevel.FULL
        val commands = mutableListOf<String>()
        val dispatch = Commands { _, command -> commands.add(command) }
        val host = MinecraftPlatform.builder()
            .provide(Capabilities.commands, dispatch) { recipient ->
                if (recipient == null) Support(SupportLevel.UNKNOWN, "Depends on player") else Support(access, "Live")
            }
            .build()

        assertEquals(SupportLevel.UNKNOWN, host.support(Capabilities.commands).level)
        assertEquals(SupportLevel.FULL, host.support(Capabilities.commands, player).level)
        access = SupportLevel.UNAVAILABLE
        val rejected = host.request(Capabilities.commands, player) { it.dispatch(player, "say hello") }
        assertEquals(SupportLevel.UNAVAILABLE, rejected.level)
        assertEquals(emptyList(), commands)
    }
}
