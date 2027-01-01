package dev.tarkan.titlemanager.minecraft.platform

import dev.tarkan.titlemanager.ExperimentalTitleManagerApi
import kotlin.jvm.JvmOverloads
import kotlin.jvm.JvmStatic

/** Opaque host identifiers. A reconnect always supplies a fresh connection ID. */
@ExperimentalTitleManagerApi
data class PlayerConnection(val playerId: String, val connectionId: String)

/** Share a single key instance between providers and callers. The name is for diagnostics. */
@ExperimentalTitleManagerApi
class Capability<T : Any>(val name: String)

enum class SupportLevel {
    FULL,
    DEGRADED,
    UNAVAILABLE,
    UNKNOWN,
}

/** The reason should describe the selected route, fallback or cause of rejection. */
class Support(val level: SupportLevel, val reason: String)

/** Answer for the whole platform when [player] is null, otherwise for that connection. */
@ExperimentalTitleManagerApi
fun interface SupportProbe {
    fun check(player: PlayerConnection?): Support
}

/** Use the provider synchronously, within this request and for the requested scope only. */
@ExperimentalTitleManagerApi
fun interface Operation<T : Any> {
    fun run(provider: T)
}

/** An immutable selection of host features. Calls run synchronously in the caller's context. */
@ExperimentalTitleManagerApi
class MinecraftPlatform private constructor(private val features: Map<Capability<*>, Feature>) {
    val titles = Titles(this)

    @JvmOverloads
    fun support(capability: Capability<*>, player: PlayerConnection? = null): Support = features[capability]?.probe?.check(player) ?: missing(capability)

    /**
     * Recheck support at the point of use. Full and degraded requests run once.
     * Unknown or unavailable support rejects the request without invoking the adapter.
     * An adapter failure propagates to the caller.
     */
    fun <T : Any> request(capability: Capability<T>, player: PlayerConnection?, operation: Operation<T>): Support {
        val feature = features[capability] ?: return missing(capability)
        val support = feature.probe.check(player)
        if (support.level == SupportLevel.FULL || support.level == SupportLevel.DEGRADED) {
            // Builder.provide pairs each key instance with a provider of its exact type.
            @Suppress("UNCHECKED_CAST")
            operation.run(feature.provider as T)
        }
        return support
    }

    private fun missing(capability: Capability<*>) = Support(SupportLevel.UNAVAILABLE, "No provider for ${capability.name}")

    private class Feature(val provider: Any, val probe: SupportProbe)

    @ExperimentalTitleManagerApi
    class Builder {
        private val features = mutableMapOf<Capability<*>, Feature>()

        /** Register a capability with full support for every connection. */
        fun <T : Any> provide(capability: Capability<T>, provider: T): Builder {
            val full = Support(SupportLevel.FULL, capability.name)
            return provide(capability, provider) { full }
        }

        /** A degraded adapter is responsible for delivering the fallback described by [probe]. */
        fun <T : Any> provide(capability: Capability<T>, provider: T, probe: SupportProbe): Builder = apply {
            require(capability !in features) { "Already registered ${capability.name}" }
            features[capability] = Feature(provider, probe)
        }

        fun build() = MinecraftPlatform(features.toMap())
    }

    @ExperimentalTitleManagerApi
    companion object {
        @JvmStatic
        fun builder() = Builder()
    }
}
