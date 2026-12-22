package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.function.Consumer

/** A relative or absolute Countdown. Read and control it on the Bukkit main thread. */
interface TitleManagerCountdown : AutoCloseable {
    val owner: Plugin
    val id: String
    val playerUniqueId: UUID?
    val isClosed: Boolean

    /** Release the handle silently. Repeated closes are harmless. */
    override fun close()

    /** One consistent reading of all fields. Progress is the fraction remaining, from zero to one. */
    fun snapshot(): CountdownSnapshot
    val state get() = snapshot().state
    val remaining get() = snapshot().remaining
    val elapsed get() = snapshot().elapsed
    val progress get() = snapshot().progress

    /** Observe all future transitions until the returned subscription or handle closes. */
    fun observe(listener: Consumer<CountdownEvent>): AutoCloseable

    /** Receive the current snapshot, then changes to state or rounded-up remaining seconds. Skips obsolete seconds. */
    fun observeSeconds(listener: Consumer<CountdownSnapshot>): AutoCloseable

    /** Register a positive threshold on the same clock, including crossings missed during lag. */
    fun onMilestone(threshold: TitleManagerDuration, listener: Consumer<CountdownMilestoneEvent>): AutoCloseable

    fun onComplete(listener: Consumer<CountdownCompleteEvent>): AutoCloseable = observe { if (it is CountdownCompleteEvent) listener.accept(it) }

    fun onCancel(listener: Consumer<CountdownCancelEvent>): AutoCloseable = observe { if (it is CountdownCancelEvent) listener.accept(it) }

    fun start()
    fun restart()
    fun pause()
    fun resume()
    fun add(amount: TitleManagerDuration)
    fun subtract(amount: TitleManagerDuration)
    fun cancel()
    fun reset()
}
