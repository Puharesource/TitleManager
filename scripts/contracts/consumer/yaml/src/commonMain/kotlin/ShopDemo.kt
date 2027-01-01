@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.minecraft.authoring.ActionbarSource
import dev.tarkan.titlemanager.minecraft.authoring.AnnouncementSource
import dev.tarkan.titlemanager.minecraft.authoring.BossBarSource
import dev.tarkan.titlemanager.minecraft.authoring.CountdownSource
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionField
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionSection
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionSettings
import dev.tarkan.titlemanager.minecraft.authoring.MessageLibrary
import dev.tarkan.titlemanager.minecraft.authoring.WelcomeSource
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import dev.tarkan.titlemanager.time.TitleManagerDuration

internal fun shopMessages() {
    val countdowns = CountdownSource(YamlReader.read("events.yml", "countdowns: {race: {duration: 80}}")).resolve()
    val linked = YamlReader.read(
        "bars.yml",
        """
        bars:
          round:
            type: controlled
            text: Race
            progress: {countdown: race, follow: true}
        """.trimIndent(),
    )
    val bosses = BossBarSource(linked).resolve(countdowns)
    check(bosses.bars.getValue("round").inWorld("arena").progress?.countdown == "race")

    val bars = YamlReader.read("actionbar.yml", "messages: {offer: {text: Deal, duration: 5s}}")
    val actions = ActionbarSource(bars).resolve(TextMode.MIXED)
    val library = MessageLibrary(actions, bosses, countdowns)
    val welcome = YamlReader.read("welcome.yml", "firstJoin: {actionbar: {reference: offer, delay: 4}}")
    val first = WelcomeSource(welcome).resolve(library).firstJoin.variants.getValue("default").message
    check(first.actionbar?.text == "Deal" && first.actionbar?.delay == TitleManagerDuration.ticks(4))
    val news = YamlReader.read("news.yml", "messages: {start: {bossBar: round}}")
    val manual = AnnouncementSource(news).resolve(library).messages.getValue("start")
    check(manual.message.bossBar?.definition?.progress?.countdown == "race")
    val offer = actions.messages.getValue("offer")
    check(offer.duration?.clock == TitleManagerDuration.Clock.ELAPSED && offer.duration?.quantity == 5000L)
}

internal fun shopExtensions() {
    val engine = AnimationEngine()
    val owner = engine.owner()
    val speed = ExtensionField("speed", ExtensionField.Kind.INTEGER, true, "Steps per second")
    val wave = ExtensionSection("shop:wave", listOf(speed)) {
        val value = it.mapping().getValue("speed")
        if (value.integer() < 1) value.fail("shop.slow", "Speed must be positive", "Use 1")
        value.integer()
    }
    wave.register(owner)
    val document = "extensions: {'shop:wave': {speed: 2}}"
    fun settings() = ExtensionSettings(YamlReader.read("shop.yml", document), engine)
    check(ExtensionSettings.schema(engine).getValue("shop:wave").single().name == "speed")
    check(settings()[wave] == 2)
    owner.close()
    check(settings().diagnostics.single().code == "extension.unavailable")
    engine.close()
}
