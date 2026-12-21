package dev.tarkan.titlemanager.bukkit.api

import org.bukkit.plugin.Plugin
import java.util.function.BiFunction
import java.util.function.Consumer

/** Obtain with [TitleManagerServices.transformations] during plugin load or while enabled. */
interface PlaceholderTransformationRegistry {
    /**
     * Registers a text operation for [owner]. Register in onLoad for startup configuration.
     * [name] must match `[a-z][a-z0-9_-]*` and be unique across plugins and built-ins.
     *
     * [validate] receives the read-only, unescaped arguments when compiling a pipeline.
     * Throw IllegalArgumentException with guidance for the author if they are invalid.
     * [transform] receives the previous display text and those arguments at render time.
     * It returns new text, replacing any raw number. Keep both callbacks thread-safe and nonblocking.
     *
     * Close the result to withdraw just this registration. Owner disable withdraws all its operations.
     * Registrations survive TitleManager configuration reloads. Existing pipelines cannot call replacements.
     *
     * @throws IllegalArgumentException for an invalid name, a duplicate or a disabled owner after startup.
     * @throws IllegalStateException if TitleManager has retired this registry.
     */
    fun register(
        owner: Plugin,
        name: String,
        validate: Consumer<List<String>>,
        transform: BiFunction<String, List<String>, String>,
    ): AutoCloseable
}
