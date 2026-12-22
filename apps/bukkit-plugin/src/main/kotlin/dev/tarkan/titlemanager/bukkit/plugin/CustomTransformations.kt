package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.api.PlaceholderTransformationRegistry
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.plugin.Plugin
import java.util.Collections
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import java.util.function.BiFunction
import java.util.function.Consumer

internal class CustomTransformations :
    PlaceholderTransformationRegistry,
    Listener {
    private class Registration(
        val id: Any,
        val owner: Plugin,
        val validate: Consumer<List<String>>,
        val transform: BiFunction<String, List<String>, String>,
    )

    private val validName = Regex("[a-z][a-z0-9_-]*")
    private val registrations = ConcurrentHashMap<String, Registration>()

    // Retain identities alone so a configuration cannot keep an unloaded owner alive.
    fun identities() = registrations.mapValues { it.value.id }

    private enum class State { LOADING, ACTIVE, CLOSED }
    private var state = State.LOADING

    @Synchronized
    fun activate() {
        state = State.ACTIVE
    }

    @Synchronized
    override fun register(
        owner: Plugin,
        name: String,
        validate: Consumer<List<String>>,
        transform: BiFunction<String, List<String>, String>,
    ): AutoCloseable {
        check(state != State.CLOSED) { "TitleManager has disabled this registry." }
        require(state == State.LOADING || owner.isEnabled) { "Cannot register '$name' for disabled plugin ${owner.name}." }
        require(validName.matches(name)) {
            "Invalid transformation '$name'. Start with a lowercase letter and use lowercase letters, digits, '-' or '_'."
        }
        require(name !in builtInArity) { "Transformation '$name' is built-in. Choose another name." }
        val id = Any()
        val registration = Registration(id, owner, validate, transform)
        val previous = registrations.putIfAbsent(name, registration)
        if (previous != null) throw IllegalArgumentException("Transformation '$name' is already registered by ${previous.owner.name}.")
        return AutoCloseable { registrations.computeIfPresent(name) { _, entry -> entry.takeUnless { it.id === id } } }
    }

    @EventHandler
    @Synchronized
    fun onDisable(event: PluginDisableEvent) {
        registrations.entries.removeIf { it.value.owner === event.plugin }
    }

    @Synchronized
    fun close() {
        state = State.CLOSED
        registrations.clear()
    }

    fun compile(name: String, arguments: List<String>): Transformation? {
        val registration = registrations[name] ?: return null
        val args = Collections.unmodifiableList(arguments)
        try {
            registration.validate.accept(args)
        } catch (failure: Exception) {
            throw IllegalArgumentException("Invalid arguments for '$name' (${registration.owner.name}): ${failure.message}", failure)
        }
        // Keep only the identity, so old pipelines neither retain plugins nor run an unvalidated replacement.
        val id = registration.id
        return Transformation("$name (${registration.owner.name})") { value ->
            val current = registrations[name]
            check(current != null && current.id === id && current.owner.isEnabled)
            try {
                PlaceholderValue(current.transform.apply(value.display, args))
            } catch (failure: CancellationException) {
                // A synchronous plugin callback cannot cancel the surrounding display job.
                throw IllegalStateException(failure)
            }
        }
    }
}
