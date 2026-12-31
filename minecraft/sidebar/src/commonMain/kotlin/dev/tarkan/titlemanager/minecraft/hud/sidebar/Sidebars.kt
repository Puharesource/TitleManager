package dev.tarkan.titlemanager.minecraft.hud.sidebar

import dev.tarkan.titlemanager.ExperimentalTitleManagerApi
import dev.tarkan.titlemanager.engine.placeholder.Evaluation
import dev.tarkan.titlemanager.minecraft.platform.Capability
import dev.tarkan.titlemanager.minecraft.platform.MinecraftPlatform
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import kotlin.jvm.JvmField

/** Apply the complete intended state, including removals. Compare converted output within one session only. */
@ExperimentalTitleManagerApi
interface SidebarDelivery {
    fun show(player: PlayerConnection, state: SidebarState)
    fun clear(player: PlayerConnection)
}

/** Register this marker with a support probe when delivery can replace, style and hide scores. */
@ExperimentalTitleManagerApi
object CustomSidebarValues

@ExperimentalTitleManagerApi
class Sidebars(private val platform: MinecraftPlatform) {
    @ExperimentalTitleManagerApi
    companion object {
        @JvmField
        val delivery = Capability<SidebarDelivery>("minecraft:sidebar")

        @JvmField
        val customValues = Capability<CustomSidebarValues>("minecraft:sidebar_values")
    }

    fun clear(player: PlayerConnection): Support = platform.request(delivery, player) { it.clear(player) }

    fun show(player: PlayerConnection, definition: SidebarDefinition, elapsedMillis: Long, inputs: Evaluation): Support = deliver(player) {
        definition.frameAt(elapsedMillis, inputs, it)
    }

    /** Reject a queued state if the connection's capabilities changed since evaluation. */
    fun show(player: PlayerConnection, state: SidebarState): Support = deliver(player) { state }

    private fun deliver(player: PlayerConnection, evaluate: (Boolean) -> SidebarState): Support {
        var fallback: String? = null
        var rejected: Support? = null
        val support = platform.request(delivery, player) { adapter ->
            val values = platform.support(customValues, player)
            val full = values.level == SupportLevel.FULL
            val state = evaluate(full)
            if (state.customValues != full) {
                rejected = Support(SupportLevel.UNKNOWN, "Sidebar value support changed. Evaluate again. ${values.reason}")
            } else {
                fallback = state.warning?.let { "$it ${values.reason}" }
                adapter.show(player, state)
            }
        }
        return rejected ?: fallback?.let { Support(SupportLevel.DEGRADED, "${support.reason}. $it") } ?: support
    }
}
