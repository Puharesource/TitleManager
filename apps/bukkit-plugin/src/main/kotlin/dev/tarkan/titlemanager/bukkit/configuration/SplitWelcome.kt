package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.minecraft.authoring.SplitActionbar
import dev.tarkan.titlemanager.minecraft.authoring.SplitTitle
import dev.tarkan.titlemanager.minecraft.authoring.SplitWelcomes

class SplitTitles internal constructor(private val design: SplitWelcomes<SplitTitle>) {
    val textFormat = design.textFormat?.let { TextFormat.valueOf(it.name) }
    val main = design.main
    val enabled = main.enabled
    val title = main.title
    val subtitle = main.subtitle
    val fadeIn = main.fadeIn
    val fadeOut = main.fadeOut
    val stay = main.stay
    val delay = main.delay
    val delayMilliseconds get() = main.delayMilliseconds
    val firstJoin = design.firstJoin
    val worlds = design.worlds
    fun onJoin(world: String) = design.onJoin(world)
}

class SplitActionbars internal constructor(private val design: SplitWelcomes<SplitActionbar>) {
    val textFormat = design.textFormat?.let { TextFormat.valueOf(it.name) }
    val main = design.main
    val enabled = main.enabled
    val title = main.title
    val delay = main.delay
    val delayMilliseconds get() = main.delayMilliseconds
    val duration = main.duration
    val firstJoin = design.firstJoin
    val worlds = design.worlds
    fun onJoin(world: String) = design.onJoin(world)
}
