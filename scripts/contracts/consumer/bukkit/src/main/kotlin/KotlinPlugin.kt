package consumer

import dev.tarkan.titlemanager.animation.MinecraftAnimations
import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.bukkit.api.TitleManager
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.api.bossBar
import dev.tarkan.titlemanager.bukkit.titles.BukkitTitles
import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.color.Gradient
import dev.tarkan.titlemanager.engine.placeholder.Expression
import dev.tarkan.titlemanager.engine.placeholder.ExpressionParser
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Request
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.engine.text.graphemeEnds
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.richText
import dev.tarkan.titlemanager.text.toMinecraft
import dev.tarkan.titlemanager.text.toPortable
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.mockbukkit.mockbukkit.entity.PlayerMock
import dev.tarkan.titlemanager.engine.text.richText as portableText

@OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)
fun checkTitle(player: PlayerMock) {
    BukkitTitles(player).use { titles ->
        val title = Title(portableText("Kotlin"), portableText("Ready"), 0, 40, 0)
        check(titles.show(title, 1).level == SupportLevel.FULL)
        check(player.nextTitle() == "Kotlin")
        check(titles.clear().level == SupportLevel.FULL)
        check(player.nextTitle() == "")
    }
}

fun checkIcon() {
    check(graphemeEnds("a\u0301🚀") == listOf(2, 4))
    val label = richText("Coins", children = listOf(HudText.icon("coin")))
    check(MinecraftText.parse("Coins<icon:coin>").toMinecraft().runs() == label.runs())
    check(label.runs().last().inlineObject == InlineObject.NamedIcon("coin"))
    val frame = label.toPortable().styleGraphemes { _, style -> style.withBold(true) }.toMinecraft()
    check(frame.runs().last().style.bold == true)
    check(portableText("Coins").truncate(2).plainText() == "Co")
}

fun checkGradient() {
    val gradient = Gradient(arrayOf("#000000", "#ffffff"), "OKLCH Long")
    check(gradient.sampleRgb(.5) == 0x636363)
}

fun checkExpressions() {
    val nodes: List<Expression> = IntermediaryParsedAnimationLine(Timing.default, "A%{coins}").parse()
    check(nodes == listOf(Literal("A"), Variable("coins", null)))
    val preview = MinecraftAnimations(TextMode.MIXED)
    preview.file("intro", "[4]Ready\n\${text_write:Hello}")
    check(preview.compile("\${intro}", true).frameAt(1200).content.plainText() == "H")
    val braces = ExpressionParser { listOf(Variable(it.removeSurrounding("{{", "}}").trim(), null)) }
    val node = TitleManagerCoreApi.parseQualifiedAnimationText("%{bank::coins}", 1).lines.single().nodes.single()
    check(braces.parse("{{ bank:coins }}").single() == Variable(node.id, node.data))
}

fun checkInstalled(owner: Plugin, player: PlayerMock, expected: TitleManager) {
    val manager = checkNotNull(TitleManagerServices.findFor(owner))
    check(manager === expected)
    var balance = 10
    val inputs = Placeholders<Player>().provider("coins") { _, _ -> balance }
    val coins = placeholder("coins", null)
    val heading = Content { _, values -> AnimationFrame(checkNotNull(values.display(coins)), null) }
    manager.sidebars.show(player, SidebarDefinition.builder().heading(heading).build(), inputs).use { session ->
        balance = 35
        session.changed(Request("coins"))
        check(player.scoreboard.objectives.single().displayName == "35")
    }
    val second = TitleManagerDuration.seconds(1)
    manager.countdowns.personal(player, "travel", second, DisconnectPolicy.PAUSE).use { timer ->
        var completed = false
        timer.onComplete { completed = it.owner === owner && it.playerUniqueId == player.uniqueId }
        timer.start()
        val bar = manager.bossBars.show(player, "route", bossBar("Travel {seconds}", mandatory = true), timer)
        check(bar.isVisible(player))
        timer.subtract(second)
        check(!bar.isActive)
        check(completed)
    }
    manager.transformations.register("arena", {}) { value, _ -> "[$value]" }
    manager.after(10) { error("Cancelled task fired") }.close()
    manager.titles.show(player, Title(portableText("Ready")))
    check(player.nextTitle() == "Ready")
}
