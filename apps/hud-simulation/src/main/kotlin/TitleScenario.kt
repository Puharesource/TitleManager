package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.countdown.CountdownService
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeDiagnosticsService
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.runtime.SidebarObjectiveNames
import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.hud.Replay
import dev.tarkan.titlemanager.hud.ReplayClock
import dev.tarkan.titlemanager.time.Timing
import org.bukkit.command.CommandSender
import org.bukkit.craftbukkit.v1_17_R1.Spigot17Player
import org.bukkit.craftbukkit.v1_17_R1.Spigot17Server
import org.bukkit.craftbukkit.v1_20_R3.modernPlayer
import org.koin.core.context.GlobalContext
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.command.MessageTarget
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.io.File
import java.util.UUID

data class Trace(
    val version: String,
    val adapter: String,
    val packets: List<Packet>,
    val tick: Long = packets.lastOrNull()?.tick ?: 0,
    val environment: Environment? = null,
    val tickDurations: Map<Long, Long> = mapOf(0L to 50L),
    val operations: List<HudOperation> = emptyList(),
) {
    fun client(recipient: String): Client {
        val clock = ReplayClock(tickDurations)
        val replay = Replay(version, clock, recipient, environment?.disconnectedAt?.get(recipient) ?: 0)
        packets.forEachIndexed { index, packet -> replay.receive(index, packet) }
        replay.advanceToMillis(clock.millisAt(tick).toDouble())
        return replay.client
    }

    fun assertMatches(expected: Trace, action: String? = null) {
        val context = listOfNotNull(action, "$version ($adapter)").joinToString(" ")
        if (version != expected.version || adapter != expected.adapter) {
            throw AssertionError("$context tick $tick: expected ${expected.version} (${expected.adapter})")
        }
        for (index in 0 until maxOf(packets.size, expected.packets.size)) {
            val want = expected.packets.getOrNull(index)
            val actual = packets.getOrNull(index)
            if (actual == null || want == null || actual.tick != want.tick ||
                actual.recipient != want.recipient || actual.id != want.id || !actual.payload.contentEquals(want.payload)
            ) {
                throw AssertionError(
                    "$context packet #${index + 1}: expected ${want.describe()}, got ${actual.describe()}",
                )
            }
        }
        // The same server tick can represent a different point in a client fade.
        var actualMillis = 50L
        var expectedMillis = 50L
        for (start in (tickDurations.keys + expected.tickDurations.keys).sorted()) {
            if (start >= tick) break
            actualMillis = tickDurations[start] ?: actualMillis
            expectedMillis = expected.tickDurations[start] ?: expectedMillis
            if (actualMillis != expectedMillis) {
                throw AssertionError("$context tick $start: expected $expectedMillis ms, got $actualMillis ms")
            }
        }
        if (tick != expected.tick) {
            throw AssertionError("$context tick $tick: expected client state at tick ${expected.tick}")
        }
    }

    private fun Packet?.describe() = if (this == null) {
        "end of stream"
    } else {
        "tick $tick $recipient 0x${id.toString(16)} ${payload.toHexString()}"
    }
}

open class ServerScenario internal constructor(
    protected val server: SimulatedServer,
    val adapter: String,
    private val roster: Boolean,
    private val permissionOwner: org.bukkit.plugin.Plugin? = null,
) {
    private val stream = mutableListOf<Packet>()

    private fun record(packet: Packet) {
        if (server.recordTrace) stream.add(packet)
    }

    private val disconnectedAt = mutableMapOf<String, Int>()

    fun join(name: String, returning: Boolean? = null, world: String = "world"): PlayerMock {
        require(server.onlinePlayers.none { it.name.equals(name, true) }) { "$name already joined." }
        require(server.onlinePlayers.size < server.maxPlayers) {
            "Server full. Increase capacity above ${server.maxPlayers} before adding $name."
        }
        val player = when (server) {
            is SpigotServer -> server.player(name, ::record)
            is Spigot17Server -> Spigot17Player(server, name, ::record)
            else -> modernPlayer(server, name, ::record)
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

    internal fun world(name: String): org.bukkit.World {
        require(name.isNotBlank()) { "World name cannot be empty." }
        return server.getWorld(name) ?: server.addSimpleWorld(name)
    }

    fun changeWorld(name: String, world: String) {
        val destination = world(world)
        check(player(name).teleport(destination.spawnLocation)) { "Could not move $name to $world." }
    }

    internal fun player(name: String) = requireNotNull(server.getPlayerExact(name) as? SimulatedPlayer) { "$name is offline." }

    fun updatePlayer(name: String, displayName: String? = null, health: Double? = null, ping: Int? = null, permissions: Set<String>? = null) {
        updatePlayer(EnvironmentInput.Player(name, displayName, health, ping, permissions))
    }

    internal fun updatePlayer(change: EnvironmentInput.Player) {
        // A UUID identifies a connection throughout the plugin and the simulated roster.
        // Reconnect instead of changing identity underneath either one.
        change.uuid?.let {
            val current = player(change.name)
            val id = UUID.fromString(it)
            require(id.toString().equals(it, ignoreCase = true)) { "Enter a full UUID with hyphens." }
            if (id != current.uniqueId) {
                val world = current.world.name
                server.setPlayerId(current.name, id)
                disconnect(current.name)
                join(current.name, world = world)
            }
        }
        val player = player(change.name)
        val oldPing = player.ping
        player.update(change, permissionOwner)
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

    fun advanceTo(tick: Long) = server.advanceTo(tick)

    fun packets(name: String) = stream.filter { it.recipient == name }

    fun decoded(name: String) = packets(name).map(Client(version)::receive)

    fun client(name: String) = trace().client(name)

    private val version = server.bukkitVersion.substringBefore('-')

    fun environment() = Environment(
        server.scheduler.currentTick, server.onlinePlayers.map { (it as SimulatedPlayer).snapshot() },
        server.maxPlayers, server.worlds.associate { it.name to it.time },
        server.timeSource.millis(), server.ticksPerSecond, server.lagMillis, server.integrations.responses, disconnectedAt.toMap(),
    )

    internal fun trace() = Trace(
        version,
        adapter,
        stream.toList(),
        server.scheduler.currentTick,
        environment(),
        server.tickDurations.toMap(),
        server.work.operations.toList(),
    )

    internal fun execute(actions: () -> Unit): Trace {
        try {
            actions()
            return trace()
        } catch (failure: AssertionError) {
            throw AssertionError("$version ($adapter) tick ${server.scheduler.currentTick}: ${failure.message}", failure)
        }
    }
}

class Scenario internal constructor(
    server: SimulatedServer,
    adapter: String,
    roster: Boolean,
    private val plugin: SimulatedPlugin,
) : ServerScenario(server, adapter, roster, plugin) {
    internal val simulation get() = server
    val placeholderRequests get() = server.integrations.placeholderRequests
    val balanceRequests get() = server.integrations.balanceRequests
    val hudWarning get() = (
        listOfNotNull(GlobalContext.get().get<RuntimeDiagnosticsService>().hudWarning) +
            plugin.welcomeWarnings
        ).joinToString("\n").ifEmpty { null }
    val bossBars get() = plugin.bossBars
    val countdowns get() = GlobalContext.get().get<CountdownService>()
    val api get() = checkNotNull(server.servicesManager.load(TitleManagerApi::class.java))

    private val actionbarOwner by lazy { MockBukkit.createMockPlugin("Viewer") }

    internal fun suspendActionbar(player: SimulatedPlayer) {
        if (player.actionbarSuspension == null) player.actionbarSuspension = api.suspendActionbar(actionbarOwner, player)
    }

    fun at(tick: Long, change: EnvironmentInput) {
        advanceTo(tick)
        change.applyTo(this)
    }

    fun pendingHandoffs() = server.work.pending

    fun pendingPluginTasks() = server.scheduler.pendingTasks.count { it.owner === plugin }

    fun visibility(viewer: String, subject: String, visible: Boolean) {
        val recipient = player(viewer)
        val target = player(subject)
        if (recipient.canSee(target) == visible) return
        // MockBukkit updates canSee without firing Bukkit's visibility events.
        val event = if (visible) {
            recipient.showPlayer(plugin, target)
            org.bukkit.event.player.PlayerShowEntityEvent(recipient, target)
        } else {
            recipient.hidePlayer(plugin, target)
            org.bukkit.event.player.PlayerHideEntityEvent(recipient, target)
        }
        server.pluginManager.callEvent(event)
    }

    fun integrations(values: IntegrationResponses) {
        val vaultChanged = server.integrations.install(values)
        // TitleManager detects Vault during startup. Changing amounts alone needs no reload.
        if (vaultChanged) {
            plugin.reload()
        } else {
            server.integrations.sendLobbyCount()
        }
    }

    fun command(line: String, sender: CommandSender = server.consoleSender) {
        check(server.dispatchCommand(sender, line.removePrefix("/"))) { "Unknown command: $line" }
    }

    internal data class CommandResult(val message: String?, val accepted: Boolean)

    internal fun commandWithFeedback(line: String, senderName: String?): CommandResult {
        val sender = senderName?.let(::player) ?: server.consoleSender
        val messages = sender as MessageTarget
        // Discard earlier replies so a failed submission only reports its own diagnostic.
        while (messages.nextMessage() != null) Unit
        plugin.commandAccepted = false
        command(line, sender)
        val feedback = generateSequence { messages.nextMessage() }.joinToString("\n").ifEmpty { null }
        return CommandResult(feedback, plugin.commandAccepted)
    }

    internal fun reload(inputs: Map<String, String>) {
        val files = ViewerFiles(plugin.dataFolder)
        // Replace just the editable files inside this disposable plugin directory.
        files.read().keys.forEach { check(plugin.dataFolder.resolve(it).delete()) }
        files.initialize(inputs)
        server.dataDirectory = null
        plugin.reload()
    }
}

@Synchronized
private fun withServer(target: TitleTarget, adapter: String?, run: (SimulatedServer) -> Trace): Trace {
    val server = MockBukkit.mock(target.server(adapter))
    try {
        server.addSimpleWorld("world")
        server.maxPlayers = 20
        return run(server)
    } finally {
        MockBukkit.unmock()
    }
}

/** Exercise the target's Bukkit conversions without enabling TitleManager or selecting an adapter. */
fun serverScenario(version: String, roster: Boolean = false, run: ServerScenario.() -> Unit): Trace = withServer(titleTarget(version), null) { server ->
    val scenario = ServerScenario(server, "server", roster)
    scenario.execute { scenario.run() }
}

data class WelcomePreview(val seed: Long = 0, val variant: String? = null)

@Synchronized
fun scenario(
    version: String,
    dataDirectory: File? = null,
    adapter: String? = null,
    roster: Boolean = false,
    integrations: IntegrationResponses = IntegrationResponses(),
    welcome: WelcomePreview = WelcomePreview(),
    pauseWorkersDuringLag: Boolean = false,
    run: Scenario.() -> Unit,
): Trace {
    check(GlobalContext.getOrNull() == null) { "A plugin runtime is already active" }
    val target = titleTarget(version)
    try {
        return withServer(target, adapter) { server ->
            server.pauseWorkersDuringLag = pauseWorkersDuringLag
            server.dataDirectory = dataDirectory
            server.welcome = welcome
            server.integrations.install(integrations)
            // Keep the real commands, aliases and permissions when loading a subclass.
            val plugin = checkNotNull(TitleManagerPlugin::class.java.getResourceAsStream("/plugin.yml")).use {
                MockBukkit.loadWith(SimulatedPlugin::class.java, it)
            }
            val selected = GlobalContext.get().get<RuntimeVersionModule>().id
            check(selected == (adapter ?: target.automatic)) {
                "$version expected ${adapter ?: target.automatic}, selected $selected"
            }
            val scenario = Scenario(server, selected, roster, plugin)
            SidebarObjectiveNames.withSeed(0L) { scenario.execute { scenario.run() } }
        }
    } finally {
        // Startup can fail after Koin starts but before Bukkit enables the plugin.
        if (GlobalContext.getOrNull() != null) GlobalContext.stopKoin()
    }
}

fun runTitle(version: String, title: String, adapter: String? = null): Trace = scenario(version, adapter = adapter) {
    api.showTitle(join("Alice"), title, "", Timing.createStatic(2500u))
    advanceTo(1)
}
