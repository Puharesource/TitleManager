package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.runtime.SidebarObjectiveNames
import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.time.Timing
import org.bukkit.command.CommandSender
import org.bukkit.craftbukkit.v1_8_R3.LegacyServer
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer
import org.bukkit.craftbukkit.v1_20_R3.modernPlayer
import org.bukkit.craftbukkit.v1_12_R1.SidebarServer as sidebar112
import org.bukkit.craftbukkit.v1_13_R1.SidebarServer as sidebar113
import org.koin.core.context.GlobalContext
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.io.File
import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord

data class Trace(
    val version: String,
    val adapter: String,
    val packets: List<Packet>,
    val tick: Long = packets.lastOrNull()?.tick ?: 0,
    val environment: Environment? = null,
    val tickDurations: Map<Long, Long> = mapOf(0L to 50L)
) {
    fun client(recipient: String): Client = Client(version).apply {
        val start = environment?.disconnectedAt?.get(recipient) ?: 0
        for (index in start until packets.size) {
            val packet = packets[index]
            if (packet.recipient == recipient) receive(packet, clientTick(packet.tick))
        }
        advanceTo(clientTick(this@Trace.tick))
    }

    private fun clientTick(serverTick: Long): Double {
        var elapsed = 0L
        var start = 0L
        var duration = 50L
        for ((tick, millis) in tickDurations) {
            if (tick >= serverTick) break
            elapsed += (tick - start) * duration
            start = tick
            duration = millis
        }
        return (elapsed + (serverTick - start) * duration) / 50.0
    }

    fun assertMatches(expected: Trace) {
        if (version != expected.version || adapter != expected.adapter) {
            throw AssertionError("$version ($adapter) tick $tick: expected ${expected.version} (${expected.adapter})")
        }
        for (index in 0 until maxOf(packets.size, expected.packets.size)) {
            val want = expected.packets.getOrNull(index)
            val actual = packets.getOrNull(index)
            if (actual == null || want == null || actual.tick != want.tick ||
                actual.recipient != want.recipient || actual.id != want.id || !actual.payload.contentEquals(want.payload)) {
                throw AssertionError(
                    "$version ($adapter) packet #${index + 1}: expected ${want.describe()}, got ${actual.describe()}"
                )
            }
        }
        if (tick != expected.tick) {
            throw AssertionError("$version ($adapter) tick $tick: expected client state at tick ${expected.tick}")
        }
    }

    private fun Packet?.describe() = if (this == null) "end of stream" else {
        "tick $tick $recipient 0x${id.toString(16)} ${payload.toHexString()}"
    }
}

class Scenario internal constructor(private val server: SimulatedServer, val adapter: String, private val roster: Boolean) {
    val api get() = checkNotNull(server.servicesManager.load(TitleManagerApi::class.java))
    private val stream = mutableListOf<Packet>()

    private val disconnectedAt = mutableMapOf<String, Int>()

    fun at(tick: Long, change: EnvironmentInput) {
        advanceTo(tick)
        change.applyTo(this)
    }

    fun integrations(values: IntegrationResponses) {
        val vaultChanged = server.integrations.install(values)
        // TitleManager detects Vault during startup. Changing amounts alone needs no reload.
        if (vaultChanged) server.pluginManager.plugins.filterIsInstance<SimulatedPlugin>().single().reload()
        else server.integrations.sendLobbyCount()
    }

    fun join(name: String, returning: Boolean? = null, world: String = "world"): PlayerMock {
        require(server.onlinePlayers.none { it.name.equals(name, true) }) { "$name already joined." }
        require(server.onlinePlayers.size < server.maxPlayers) {
            "Server full. Increase capacity above ${server.maxPlayers} before adding $name."
        }
        val player = when (server) {
            is LegacyServer -> CraftPlayer(server, name, stream::add)
            is sidebar112, is sidebar113 -> SimulatedPlayer(server, name, stream::add)
            else -> modernPlayer(server, name, stream::add)
        }
        player.returning = returning ?: (name in disconnectedAt)
        player.setLocation(world(world).spawnLocation)
        server.addPlayer(player)
        server.integrations.sendLobbyCount()
        if (roster) {
            for (other in server.onlinePlayers) {
                if (other != player) player.playerInfo(PlayerInfo.ADD, other as SimulatedPlayer)
                (other as SimulatedPlayer).playerInfo(PlayerInfo.ADD, player)
            }
        }
        return player
    }

    fun disconnect(name: String) {
        val player = player(name)
        check(player.disconnect())
        disconnectedAt[player.name] = stream.size
        if (roster) broadcastInfo(PlayerInfo.REMOVE, player)
    }

    private fun broadcastInfo(action: PlayerInfo, player: SimulatedPlayer) {
        for (recipient in server.onlinePlayers) (recipient as SimulatedPlayer).playerInfo(action, player)
    }

    private fun world(name: String): org.bukkit.World {
        require(name.isNotBlank()) { "World name cannot be empty." }
        return server.getWorld(name) ?: server.addSimpleWorld(name)
    }

    fun changeWorld(name: String, world: String) {
        val destination = world(world)
        check(player(name).teleport(destination.spawnLocation)) { "Could not move $name to $world." }
    }

    internal fun player(name: String) = requireNotNull(server.getPlayerExact(name) as? SimulatedPlayer) { "$name is offline." }

    fun updatePlayer(name: String, displayName: String? = null, health: Double? = null, ping: Int? = null, permissions: Set<String>? = null) {
        val player = player(name)
        val oldPing = player.ping
        player.update(server.pluginManager.plugins.filterIsInstance<SimulatedPlugin>().single(), displayName, health, ping, permissions)
        if (roster && oldPing != player.ping) broadcastInfo(PlayerInfo.LATENCY, player)
    }

    fun worldTime(world: String, ticks: Long) {
        require(ticks in 0..23999) { "World time must be between 0 and 23999 ticks." }
        world(world).time = ticks
    }

    fun serverTime(value: java.time.Instant) = server.serverTime(value)

    fun timing(tps: Int = server.ticksPerSecond, lagMillis: Long = server.lagMillis) = server.timing(tps, lagMillis)

    fun capacity(players: Int) {
        require(players > 0) { "Capacity must be positive." }
        server.maxPlayers = players
    }

    fun command(line: String, sender: CommandSender = server.consoleSender) {
        check(server.dispatchCommand(sender, line.removePrefix("/"))) { "Unknown command: $line" }
    }

    fun <T> captureWarnings(warnings: MutableList<String>, run: Scenario.() -> T): T {
        val logger = server.pluginManager.plugins.filterIsInstance<SimulatedPlugin>().single().logger
        val handler = object : Handler() {
            override fun publish(record: LogRecord) {
                if (record.level.intValue() >= Level.WARNING.intValue()) warnings.add(record.message)
            }
            override fun close() = Unit
            override fun flush() = Unit
        }
        logger.addHandler(handler)
        return try {
            run()
        } finally {
            logger.removeHandler(handler)
        }
    }

    internal fun reload(inputs: Map<String, String>) {
        val plugin = server.pluginManager.plugins.filterIsInstance<SimulatedPlugin>().single()
        val files = ViewerFiles(plugin.dataFolder)
        // Replace just the editable files inside this disposable plugin directory.
        files.read().keys.forEach { check(plugin.dataFolder.resolve(it).delete()) }
        files.initialize(inputs)
        server.dataDirectory = null
        plugin.reload()
    }

    fun advanceTo(tick: Long) = server.advanceTo(tick)

    fun packets(name: String) = stream.filter { it.recipient == name }

    fun decoded(name: String) = packets(name).map(Client(version)::receive)

    fun client(name: String) = trace().client(name)

    private val version = server.bukkitVersion.substringBefore('-')

    fun environment() = Environment(
        server.scheduler.currentTick, server.onlinePlayers.map { (it as SimulatedPlayer).snapshot() },
        server.maxPlayers, server.worlds.associate { it.name to it.time },
        server.timeSource.millis(), server.ticksPerSecond, server.lagMillis, server.integrations.responses, disconnectedAt.toMap()
    )

    internal fun trace() = Trace(
        version, adapter, stream.toList(), server.scheduler.currentTick, environment(), server.tickDurations.toMap()
    )

    internal fun execute(actions: Scenario.() -> Unit): Trace {
        try {
            actions()
            return trace()
        } catch (failure: AssertionError) {
            throw AssertionError("$version ($adapter) tick ${server.scheduler.currentTick}: ${failure.message}", failure)
        }
    }
}

@Synchronized
fun scenario(
    version: String,
    dataDirectory: File? = null,
    adapter: String? = null,
    roster: Boolean = false,
    integrations: IntegrationResponses = IntegrationResponses(),
    run: Scenario.() -> Unit
): Trace {
    check(GlobalContext.getOrNull() == null) { "A plugin runtime is already active" }
    val target = when (version) {
        "1.12.2" -> TitleTarget(version, ::sidebar112)
        "1.13" -> TitleTarget(version, ::sidebar113)
        else -> titleTarget(version)
    }
    val server = MockBukkit.mock(target.server(adapter))
    try {
        server.addSimpleWorld("world")
        server.maxPlayers = 20
        server.dataDirectory = dataDirectory
        server.integrations.install(integrations)
        // Keep the real commands, aliases and permissions when loading a subclass.
        checkNotNull(TitleManagerPlugin::class.java.getResourceAsStream("/plugin.yml")).use {
            MockBukkit.loadWith(SimulatedPlugin::class.java, it)
        }
        val selected = GlobalContext.get().get<RuntimeVersionModule>().id
        check(selected == (adapter ?: target.automatic)) {
            "$version expected ${adapter ?: target.automatic}, selected $selected"
        }
        return SidebarObjectiveNames.withSeed(0L) { Scenario(server, selected, roster).execute(run) }
    } finally {
        try {
            MockBukkit.unmock()
        } finally {
            // Startup can fail after Koin starts but before Bukkit enables the plugin.
            if (GlobalContext.getOrNull() != null) GlobalContext.stopKoin()
        }
    }
}

fun runTitle(version: String, title: String, adapter: String? = null): Trace = scenario(version, adapter = adapter) {
    api.showTitle(join("Alice"), title, "", Timing.createStatic(2500u))
    advanceTo(1)
}
