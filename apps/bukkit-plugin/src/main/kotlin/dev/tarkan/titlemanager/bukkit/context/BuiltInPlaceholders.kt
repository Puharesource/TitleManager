package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.animation.VariableUpdates
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.AdvancedConfiguration
import dev.tarkan.titlemanager.bukkit.extensions.formatWorldMinute
import dev.tarkan.titlemanager.bukkit.extensions.worldMinute
import dev.tarkan.titlemanager.bukkit.integration.LITERAL_PERCENT
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.plugin.builtInArity
import dev.tarkan.titlemanager.bukkit.text.ComponentSerializer
import dev.tarkan.titlemanager.parser.IntermediaryAnimationPlaceholderNode
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.IntermediaryTextNode
import dev.tarkan.titlemanager.parser.IntermediaryVariablePlaceholderNode
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask
import java.io.Closeable

/** Bukkit inputs are captured on the main thread. Only immutable snapshots cross to display workers. */
internal class BuiltInPlaceholders(
    private val plugin: TitleManagerPlugin,
    private val parser: IntermediaryParser,
    private var registry: VariablePlaceholderRegistry<PlayerContext>,
    @Volatile private var config: AdvancedConfiguration,
    private var serverTime: ServerTime,
    private val workers: CoroutineScopeManager,
) : Closeable {
    @Synchronized
    fun configure(variables: VariablePlaceholderRegistry<PlayerContext>, advanced: AdvancedConfiguration, time: ServerTime) {
        registry = variables
        config = advanced
        if (!serverTime.sameFormat(time)) serverTime = time
    }

    private class Input<T : Any>(private val read: () -> T, private val format: (T) -> String) {
        private var last = read()
        private fun snapshot(value: T) = lazy { format(value) }
        private var current = snapshot(last)
        val subscribers = mutableSetOf<MutableStateFlow<Lazy<String>>>()

        fun subscribe(stream: MutableStateFlow<Lazy<String>> = MutableStateFlow(current)): MutableStateFlow<Lazy<String>> {
            subscribers.add(stream)
            stream.value = current
            return stream
        }

        fun sample(): Boolean {
            val value = read()
            if (value == last) return false
            last = value
            current = snapshot(value)
            return true
        }

        fun publish() {
            for (subscriber in subscribers) subscriber.value = current
        }

        fun refresh() {
            if (sample()) publish()
        }
    }

    private class Definition<S : Any>(
        val id: String,
        val scope: (Player) -> S,
        val refresh: (Player) -> Refresh = { Refresh.ON_CHANGE },
        val roster: Boolean = false,
        val create: (S) -> Input<*>,
    ) {
        fun bind(player: Player) = InputKey(this, scope(player))
    }

    // Distinguish reconnects even when Bukkit compares players by UUID.
    private class InputKey<S : Any>(val definition: Definition<S>, val scope: S) {
        override fun hashCode() = 31 * definition.hashCode() + System.identityHashCode(scope)
        override fun equals(other: Any?) = other is InputKey<*> && scope === other.scope && definition == other.definition
        fun create() = definition.create(scope)
    }

    private val worldSubscribers = mutableSetOf<Inputs>()
    var pollVisibility = false

    @Synchronized
    fun changedWorld(player: Player) {
        for ((key, input) in active) if (key.definition === worldOnline) input.refresh()
        for (inputs in worldSubscribers) if (inputs.player === player) inputs.move(player.world)
    }

    private var rosterTask: BukkitTask? = null
    private val sampled = mutableSetOf<Input<*>>()

    @Synchronized
    fun visibilityChanged(player: Player) {
        active[safeOnline.bind(player)]?.refresh()
    }

    // Quit fires before removal. Coalesce bursts and read only the settled roster.
    @Synchronized
    fun rosterChanged() {
        if (rosterTask != null || active.isEmpty()) return
        rosterTask = plugin.server.scheduler.runTask(
            plugin,
            Runnable {
                synchronized(this) {
                    rosterTask = null
                    for ((key, input) in active) {
                        if (key.definition.roster) input.refresh()
                    }
                }
            },
        )
    }

    private val active = mutableMapOf<InputKey<*>, Input<*>>()
    private val clocks = mutableSetOf<Input<*>>()
    private var clockTask: BukkitTask? = null
    private val changedClocks = mutableSetOf<Input<*>>()
    private var publishing = false

    // Sample Bukkit on the server thread, then notify the potentially many
    // display collectors on a worker. One pending publication per runtime.
    @Synchronized
    private fun sampleClocks() {
        for (clock in clocks) if (clock.sample()) changedClocks.add(clock)
        if (changedClocks.isEmpty() || publishing) return
        publishing = true
        workers.scope.launch {
            synchronized(this@BuiltInPlaceholders) {
                for (clock in changedClocks) clock.publish()
                changedClocks.clear()
                publishing = false
            }
        }
    }

    private var sampler: BukkitTask? = null

    private val serverScope: (Player) -> Unit = {}
    private val playerScope: (Player) -> Player = { it }
    private val worldScope: (Player) -> World = { it.world }

    private val safeOnline = Definition("safe-online", playerScope, roster = true) { player ->
        input({ plugin.server.onlinePlayers.count { player.canSee(it) } }, Int::toString)
            .also { if (pollVisibility) sampled.add(it) }
    }
    private val worldOnline = Definition("world-online", worldScope, roster = true) { world ->
        input({ world.playerCount }, Int::toString)
    }
    private val definitions = listOf(
        safeOnline, worldOnline,
        Definition("online-players", serverScope, roster = true) {
            input({ plugin.server.onlinePlayers.size }, Int::toString)
        },
        Definition("max-players", serverScope) {
            input({ plugin.server.maxPlayers }, Int::toString).also(sampled::add)
        },
        Definition("server-time", { serverTime }, refresh = {
            if (serverTime.mayContainPercent) Refresh.EXTERNAL else Refresh.ON_CHANGE
        }) { time -> input(time::sample, time::render).also(clocks::add) },
        Definition("name", playerScope, refresh = {
            if ('%' in it.name) Refresh.EXTERNAL else Refresh.ONCE
        }) { player -> input({ player.name }) { it } },
        Definition("displayname", playerScope, refresh = { Refresh.EXTERNAL }) { player ->
            input({ player.displayName() }, ComponentSerializer::serialize).also(sampled::add)
        },
        Definition("strippeddisplayname", playerScope, refresh = { Refresh.EXTERNAL }) { player ->
            input({ player.displayName() }) { PlainTextComponentSerializer.plainText().serialize(it) }.also(sampled::add)
        },
        Definition("world", worldScope, refresh = { Refresh.EXTERNAL }) { world ->
            input({ world.name }) { it }
        },
        Definition("world-time", worldScope) { world ->
            input({ world.time }, Long::toString).also(clocks::add)
        },
        Definition("12h-world-time", worldScope) { world ->
            input({ worldMinute(world.time) }) { formatWorldMinute(it, false) }.also(clocks::add)
        },
        Definition("24h-world-time", worldScope) { world ->
            input({ worldMinute(world.time) }) { formatWorldMinute(it, true) }.also(clocks::add)
        },
    ).associateBy { it.id }

    private fun inputFor(key: InputKey<*>) = active.getOrPut(key, key::create)

    private fun release(key: InputKey<*>, stream: MutableStateFlow<Lazy<String>>) {
        val input = active[key] ?: return
        input.subscribers.remove(stream)
        if (input.subscribers.isEmpty()) {
            active.remove(key)
            sampled.remove(input)
            clocks.remove(input)
            changedClocks.remove(input)
        }
    }

    // Ordered by the strongest update requirement of any part of the field.
    enum class Refresh { ONCE, ROSTER, ON_CHANGE, EXTERNAL }

    inner class Inputs(val player: Player, private val configured: Boolean) :
        VariableUpdates(),
        Closeable {
        private var time: MutableStateFlow<Lazy<String>>? = null
        private val values = mutableMapOf<String, Flow<String>>()
        private val streams = mutableMapOf<InputKey<*>, MutableStateFlow<Lazy<String>>>()

        override fun updates(id: String, data: String?): Flow<String>? = if (id == "online-players" && config.usingBungeeCord && !data.isNullOrBlank()) null else values[id]

        // Elapsed playback samples the same immutable snapshot as a flow subscriber.
        fun current(id: String, data: String?): String? {
            if (updates(id, data) == null) return null
            if (id == "server-time") return time?.value?.value
            val key = definitions[id]?.bind(player) ?: return null
            return streams[key]?.value?.value
        }

        // Classify while binding on the server thread. Display names, world names,
        // aliases and animations can introduce tokens after the initial frame.
        private val fields = mutableMapOf<String, Refresh>()

        fun refresh(source: String) = fields[source] ?: Refresh.EXTERNAL

        fun bind(source: String) {
            var refresh = Refresh.ONCE
            for (node in parser.parseLine(source).parse()) {
                val part = when (node) {
                    is IntermediaryVariablePlaceholderNode -> bind(node)

                    is IntermediaryAnimationPlaceholderNode -> {
                        if (node.id.lowercase() in setOf("counter", "odometer", "progress")) {
                            parser.parseLine(node.data.orEmpty()).parseVariables()
                                .filterIsInstance<IntermediaryVariablePlaceholderNode>().forEach { bind(it) }
                        }
                        Refresh.EXTERNAL
                    }

                    is IntermediaryTextNode -> if ('%' in node.text) Refresh.EXTERNAL else Refresh.ONCE

                    else -> Refresh.EXTERNAL
                }
                refresh = maxOf(refresh, part)
            }
            if (refresh != Refresh.EXTERNAL) fields[source] = refresh
        }

        private fun bind(node: IntermediaryVariablePlaceholderNode): Refresh {
            val id = registry[node.id]?.id ?: return transformedField(node)
            if (id == "online-players" && config.usingBungeeCord && !node.data.isNullOrBlank()) return Refresh.EXTERNAL
            val definition = definitions[id] ?: return Refresh.EXTERNAL
            val key = definition.bind(player)
            val stream = streams.getOrPut(key) {
                if (key.scope is World) worldSubscribers.add(this)
                inputFor(key).subscribe()
            }
            if (id == "server-time") time = stream
            // Configured replacements cannot inject external requests. Raw API Player lists
            // historically expand tokens supplied by a display name.
            values[id] = stream.map {
                if (configured) it.value.replace('%', LITERAL_PERCENT) else it.value
            }.distinctUntilChanged()
            return if (definition.roster) Refresh.ROSTER else definition.refresh(player)
        }

        // A fixed account name stays fixed through built-in text operations.
        // Registered aliases (including literal pipes) take precedence above.
        private fun transformedField(node: IntermediaryVariablePlaceholderNode): Refresh {
            if (node.data != null || '|' !in node.id) return Refresh.EXTERNAL
            val parts = node.id.split('|')
            if (registry[parts.first()]?.id != "name" || parts.drop(1).any { it !in builtInArity }) {
                return Refresh.EXTERNAL
            }
            return Refresh.ONCE
        }

        fun move(world: World) {
            for ((key, stream) in streams.toMap()) {
                if (key.scope !is World || key.scope === world) continue
                release(key, stream)
                streams.remove(key)
                val next = key.definition.bind(player)
                streams[next] = inputFor(next).subscribe(stream)
            }
        }

        override fun close() = synchronized(this@BuiltInPlaceholders) {
            worldSubscribers.remove(this)
            for ((key, stream) in streams) release(key, stream)
            if (clocks.isEmpty()) {
                clockTask?.cancel()
                clockTask = null
            }
            if (sampled.isEmpty()) stop()
        }
    }

    private fun <T : Any> input(read: () -> T, format: (T) -> String) = Input({
        plugin.hudObserver?.sample()
        read()
    }) {
        plugin.hudObserver?.formatInput()
        format(it)
    }

    @Synchronized
    fun bind(context: PlayerContext, lines: List<String>, configured: Boolean = true): Inputs {
        val inputs = Inputs(context.player, configured)
        try {
            bind(inputs, lines)
            return inputs
        } catch (failure: Throwable) {
            inputs.close()
            throw failure
        }
    }

    private fun bind(inputs: Inputs, lines: List<String>) {
        for (line in lines) {
            if ("%{" !in line) continue
            inputs.bind(line)
        }
        if (clockTask == null && clocks.isNotEmpty()) {
            clockTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable(::sampleClocks), 1L, 1L)
        }
        // Account names are immutable for the connection. Bukkit exposes no display name change event.
        if (sampler == null && sampled.isNotEmpty()) {
            sampler = plugin.server.scheduler.runTaskTimer(
                plugin,
                Runnable {
                    synchronized(this) {
                        for (input in sampled) input.refresh()
                    }
                },
                20L,
                20L,
            )
        }
    }

    private fun stop() {
        sampler?.cancel()
        sampler = null
    }

    @Synchronized
    override fun close() {
        stop()
        rosterTask?.cancel()
        rosterTask = null
        clockTask?.cancel()
        clockTask = null
        clocks.clear()
        changedClocks.clear()
        worldSubscribers.clear()
        sampled.clear()
        active.clear()
    }
}
