@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Request
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.engine.playback.Playback
import dev.tarkan.titlemanager.minecraft.hud.sidebar.CustomSidebarValues
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDelivery
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarLine
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarState
import dev.tarkan.titlemanager.minecraft.hud.sidebar.Sidebars
import dev.tarkan.titlemanager.minecraft.hud.sidebar.literal
import dev.tarkan.titlemanager.minecraft.platform.MinecraftPlatform
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel

private class MemoryServer : SidebarDelivery {
    private val visible = mutableMapOf<PlayerConnection, SidebarState>()
    val platform = MinecraftPlatform.builder()
        .provide(Sidebars.delivery, this)
        .provide(Sidebars.customValues, CustomSidebarValues) {
            if (it?.playerId == "Bob") Support(SupportLevel.UNAVAILABLE, "Native scores only") else Support(SupportLevel.FULL, "Fixed score")
        }
        .build()

    override fun show(player: PlayerConnection, state: SidebarState) {
        visible[player] = state
    }

    override fun clear(player: PlayerConnection) {
        visible.remove(player)
    }

    fun draw(player: PlayerConnection) {
        val state = visible.getValue(player)
        val fields = mutableListOf(player.playerId, state.heading.plainText(), if (state.warning == null) "full" else "basic")
        for (row in state.rows) fields.add("${row.score}:${row.text.plainText()}:${row.value?.plainText() ?: "-"}")
        println(fields.joinToString("|"))
    }
}

fun main() {
    val server = MemoryServer()
    val service = Sidebars(server.platform)
    val alice = PlayerConnection("Alice", "1")
    val bob = PlayerConnection("Bob", "1")
    val balances = mutableMapOf(alice to 10, bob to 20)
    val worlds = mutableMapOf(alice to "Home", bob to "Home")
    val inputs = Placeholders<PlayerConnection>()
        .provider("coins") { player, _ -> balances[player] }
        .provider("world") { player, _ -> worlds[player] }
    fun field(name: String) = Content { _, values -> AnimationFrame(checkNotNull(values.display(placeholder(name))), null) }

    val title = typewriter("Shop", 50)
    val builder = SidebarDefinition.builder()
        .heading(Content { time, _ -> title.frameAt(time) })
        .row(SidebarLine(literal("Coins"), field("coins")))
        .row(SidebarLine(field("world")))
        .row("").row("Again")
    val shorter = builder.build()
    val design = builder.row("Again").build()

    val live = Playback(inputs)
    val dirty = mutableSetOf<PlayerConnection>()
    val viewers = listOf(alice, bob).associateWith { player ->
        val custom = server.platform.support(Sidebars.customValues, player).level == SupportLevel.FULL
        val instance = design.watch(live, player, custom) { dirty.add(player) }
        service.show(player, instance.current)
        instance
    }

    fun flush() {
        for (player in dirty) service.show(player, viewers.getValue(player).current)
        dirty.clear()
    }

    live.advanceTo(175)
    flush()
    server.draw(alice)
    server.draw(bob)
    balances[alice] = 35
    live.changed(alice, Request("coins"))
    check(dirty == setOf(alice))
    flush()
    server.draw(alice)
    worlds[alice] = "End"
    live.changed(alice, Request("world"))
    check(dirty == setOf(alice))
    flush()
    server.draw(alice)
    server.draw(bob)
    viewers.values.forEach { it.close() }
    check(live.nextWakeMillis == null)
    service.show(alice, shorter, 175, inputs.evaluate(alice))
    server.draw(alice)
}
