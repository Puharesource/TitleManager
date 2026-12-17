package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.bukkit.animation.HudFrame
import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh
import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import net.kyori.adventure.text.Component
import dev.tarkan.titlemanager.bukkit.api.BossBarStyle
import dev.tarkan.titlemanager.bukkit.configuration.BossBarPresentation
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.configuration.bossBarColor
import dev.tarkan.titlemanager.bukkit.configuration.bossBarStyle
import dev.tarkan.titlemanager.bukkit.configuration.dynamic
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.coroutines.cancellation.CancellationException

/** Shared for one activation update. Each viewer keeps their own transition and last good frame. */
internal class BossBarSample(val elapsed: Long, val ticks: Long, val remaining: Double?) {
    val sharedTargets = mutableMapOf<BossBarPresentation, Double?>()
}

internal data class BossBarEdits(
    val text: String? = null,
    val color: BossBarColor? = null,
    val progress: Double? = null
)

internal class BossBarPlayback(
    private val context: PlayerContext,
    val presentation: BossBarPresentation,
    private val format: TextFormat?,
    previous: BossFrame? = null
) {
    private var edits = BossBarEdits()
    val dynamic get() = text.dynamic || bar.style.dynamic() ||
        (edits.color == null && bar.color.dynamic()) ||
        (edits.progress == null && presentation.dynamicProgress)

    fun applyEdits(next: BossBarEdits) {
        if (next.text != edits.text) text = Frame(next.text ?: bar.text, format)
        edits = next
    }

    private val bar = presentation.bar
    private val progress = presentation.progress
    private var text = Frame(bar.text, format)
    private val color = Frame(bar.color)
    private val style = Frame(bar.style)
    private val current = (progress.current ?: progress.value)?.let { Frame(it, numeric = true) }
    private val maximum = progress.max?.let { Frame(it, numeric = true) }
    var display = BossFrame(
        previous?.text ?: Component.empty(), previous?.progress ?: 0.0, previous?.color ?: BossBarColor.WHITE,
        previous?.style ?: BossBarStyle.SOLID, bar.effects.darkenSky, bar.effects.playMusic, bar.effects.fog
    )
        private set
    private var lastText: HudFrame? = null
    private val requests by lazy { context.externalWindow() }

    private inner class Frame(val source: String, format: TextFormat? = TextFormat.LEGACY, numeric: Boolean = false) {
        val dynamic = source.dynamic() || context.liveIcon(source, format) || ExternalRefresh.token.containsMatchIn(source)
        private val timeline = if (dynamic) context.bossBarAnimation(source, format, numeric) else null

        fun frame(elapsed: Long): HudFrame {
            val frames = timeline ?: return HudFrame(source)
            val period = frames.totalMilliseconds
            val position = if (period != null && period > 0) elapsed % period else elapsed
            return requireNotNull(frames.latestFrameAtOrBefore(position)).item()
        }

        fun at(elapsed: Long) = frame(elapsed).source
        fun number(elapsed: Long) = at(elapsed).toDouble().also { require(it.isFinite()) }
    }

    private inline fun <T> resolve(field: String, previous: T, calculate: () -> T): T = try {
        calculate()
    } catch (failure: CancellationException) {
        throw failure
    } catch (_: Exception) {
        context.plugin.hudFormatting.bossBarFrame("${presentation.path}.$field")
        previous
    }

    private var transition: Transition? = null

    private class Transition(val from: Double, val target: Double, val start: Long) {
        fun sample(now: Long, duration: Long): Double {
            val age = now - start
            return if (age >= duration) target else from + (target - from) * age / duration
        }
    }

    private fun smooth(target: Double?, elapsed: Long, ticks: Long): Double {
        val duration = progress.transition ?: return target ?: display.progress
        val now = if (duration.clock == TitleManagerDuration.Clock.TICKS) ticks else elapsed
        if (target == null) {
            transition = Transition(display.progress, display.progress, now)
            return display.progress
        }
        val visible = transition?.sample(now, duration.quantity) ?: target
        if (target != transition?.target) transition = Transition(visible, target, now)
        return visible
    }

    private fun target(sample: BossBarSample): Double? = resolve("progress", null) {
        val percent = progress.countdown?.let {
            val reading = context.countdowns?.snapshot(it, context.player.uniqueId)
            if (reading != null && reading.active) reading.progress * 100 else 0.0
        } ?: when (progress.value) {
            "remaining" -> checkNotNull(sample.remaining)
            "elapsed" -> 100 - checkNotNull(sample.remaining)
            null -> {
                val max = checkNotNull(maximum).number(sample.elapsed)
                require(max > 0)
                checkNotNull(current).number(sample.elapsed) / max * 100
            }
            else -> checkNotNull(current).number(sample.elapsed)
        }.coerceIn(0.0, 100.0)
        if (progress.inverted) 100 - percent else percent
    }

    fun refreshFonts(): BossFrame {
        val frame = lastText ?: return display
        display = display.copy(text = resolve("text", display.text) { context.bossBarText(frame, format) })
        return display
    }

    fun render(sample: BossBarSample): BossFrame {
        val elapsed = sample.elapsed
        val percent = edits.progress ?: progressAt(sample)
        display = display.copy(
            text = resolve("text", display.text) {
                val raw = text.frame(elapsed)
                val frame = if (raw.hasRequests && context.richText(format)) raw.resolveRequests(requests) else raw
                if (frame == lastText && !frame.hasRequests) display.text
                else context.bossBarText(frame, format).also { lastText = frame }
            },
            color = edits.color ?: resolve("color", display.color) { requireNotNull(bossBarColor(color.at(elapsed))) },
            style = resolve("style", display.style) { requireNotNull(bossBarStyle(style.at(elapsed))) },
            progress = percent
        )
        return display
    }

    private fun progressAt(sample: BossBarSample): Double {
        val target = if (presentation.sharedProgress) {
            sample.sharedTargets.getOrPut(presentation) { target(sample) }
        } else target(sample)
        return smooth(target, sample.elapsed, sample.ticks)
    }
}
