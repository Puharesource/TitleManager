@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.hud.title.ActiveTitle
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.minecraft.platform.Capabilities
import dev.tarkan.titlemanager.minecraft.platform.Capability
import dev.tarkan.titlemanager.minecraft.platform.DisplayOwner
import dev.tarkan.titlemanager.minecraft.platform.MinecraftPlatform
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection
import dev.tarkan.titlemanager.minecraft.platform.PlayerQueue
import dev.tarkan.titlemanager.minecraft.platform.Scheduler
import dev.tarkan.titlemanager.minecraft.platform.Submission
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.minecraft.platform.Task
import dev.tarkan.titlemanager.minecraft.platform.TitleDelivery

private class MemoryServer : TitleDelivery {
    private val active = mutableMapOf<PlayerConnection, ActiveTitle>()
    var writes = 0
        private set
    val platform = MinecraftPlatform.builder()
        .provide(Capabilities.titles, this) { player ->
            when (player?.connectionId) {
                "simple" -> Support(SupportLevel.DEGRADED, "Only the main line is visible")
                "pending" -> Support(SupportLevel.UNKNOWN, "Waiting for client identification")
                "offline" -> Support(SupportLevel.UNAVAILABLE, "Disconnected")
                else -> Support(SupportLevel.FULL, "Both lines are supported")
            }
        }
        .build()

    override fun show(player: PlayerConnection, title: ActiveTitle) {
        writes++
        active[player] = if (player.connectionId == "simple") {
            val value = title.title
            ActiveTitle(Title(value.text, null, value.fadeIn, value.stay, value.fadeOut), title.startedAt)
        } else {
            title
        }
    }

    override fun clear(player: PlayerConnection) {
        writes++
        active.remove(player)
    }

    fun visible(player: PlayerConnection, tick: Long) = active[player]?.at(tick)
}

// An optional feature added by a separate library, unknown to MemoryServer.
private fun interface SidebarDelivery {
    fun clear(player: PlayerConnection)
}

private val sidebars = Capability<SidebarDelivery>("example:sidebar")

fun main() {
    val server = MemoryServer()
    val platform = server.platform
    val player = PlayerConnection("alex", "first")
    check(platform.support(Capabilities.titles).level == SupportLevel.FULL)
    check(platform.support(Capabilities.titles, player).level == SupportLevel.FULL)

    val greeting = richText("Welcome", RichStyle().withColor("#37aaff").withBold(true))
    val title = Title(greeting, richText("Alex"), 2, 5, 3)
    check(platform.titles.show(player, title, 30).level == SupportLevel.FULL)
    check(server.visible(player, 29) == null)
    check(server.visible(player, 35)?.text == greeting)
    check(server.visible(player, 39)?.subtitle?.plainText() == "Alex")
    check(server.visible(player, 40) == null)
    check(server.writes == 1)

    platform.titles.show(player, title, 50)
    val unsupported = platform.request(sidebars, player) { it.clear(player) }
    check(unsupported.level == SupportLevel.UNAVAILABLE)
    check("example:sidebar" in unsupported.reason)
    check(server.visible(player, 51)?.text == greeting)
    platform.titles.show(player, Title(richText("Go!")), 52)
    check(server.visible(player, 60)?.text?.plainText() == "Go!")
    check(server.visible(player, 60)?.subtitle == null)
    check(platform.titles.clear(player).level == SupportLevel.FULL)
    check(server.visible(player, 61) == null)

    val simple = PlayerConnection("lee", "simple")
    val fallback = platform.titles.show(simple, title, 70)
    check(fallback.level == SupportLevel.DEGRADED && "main line" in fallback.reason)
    check(server.visible(simple, 75)?.text == greeting)
    check(server.visible(simple, 75)?.subtitle == null)

    val pending = PlayerConnection("bob", "pending")
    val offline = PlayerConnection("kim", "offline")
    check(platform.titles.show(pending, title, 70).level == SupportLevel.UNKNOWN)
    check(platform.titles.show(offline, title, 70).level == SupportLevel.UNAVAILABLE)
    check(server.visible(pending, 75) == null && server.visible(offline, 75) == null)
    check(server.writes == 5)
    checkQueuedReplacement()
    println("Titles passed with ${server.writes} writes. ${unsupported.reason}. ${fallback.reason}.")
}

private fun checkQueuedReplacement() {
    val server = MemoryServer()
    val player = PlayerConnection("alex", "second")
    val pending = mutableListOf<Task>()
    val scheduler = Scheduler { recipient, _, task ->
        check(recipient == player)
        pending.add(task)
        AutoCloseable { pending.remove(task) }
    }
    val queue = PlayerQueue(player, scheduler, 8)
    val titles = server.platform.titles
    val questOwner = DisplayOwner()
    val quest = queue.replace(Capabilities.titles)
    questOwner.own(quest)
    questOwner.own(scheduler.schedule(player, 10) { error("Stale quest timer") })
    check(quest.submit { titles.show(it, Title(richText("Quest")), 0) } == Submission.ACCEPTED)
    val warning = queue.replace(Capabilities.titles)
    check(warning.submit { titles.show(it, Title(richText("Combat")), 1) } == Submission.ACCEPTED)
    questOwner.close()
    check(quest.end { titles.clear(it) } == Submission.STALE)
    pending.single().run()
    check(server.visible(player, 1)?.text?.plainText() == "Combat")
    check(server.writes == 1)
    queue.close()
}
