package dev.tarkan.titlemanager.testing.platform

import dev.tarkan.titlemanager.ExperimentalTitleManagerApi
import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.hud.title.ActiveTitle
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection

/** Record the actual target and execution owner at the final write. Null text denotes a clear. */
@ExperimentalTitleManagerApi
data class TitleWrite(val player: PlayerConnection, val owner: String, val text: String?)

/** The host's handle for one Title session. Calls on retired handles must leave the display alone. */
@ExperimentalTitleManagerApi
interface QueuedTitle {
    /** Queue a prepared sample. The same text with a new start tick is a required refresh. */
    fun update(title: ActiveTitle)

    /** Request a final clear if still current. */
    fun clear()
}

/** Optional driver for hosts that queue delivery. Enqueue off the owner and run work only on flush. */
@ExperimentalTitleManagerApi
interface QueuedTitlesHost {
    fun connect(player: PlayerConnection, owner: String)
    fun move(player: PlayerConnection, owner: String)
    fun replace(player: PlayerConnection): QueuedTitle
    fun disconnect(player: PlayerConnection)

    /** Advance directly to [tick], run due callbacks and return all writes since the previous flush. */
    fun flush(tick: Long): List<TitleWrite>

    /** Name any remaining connection bindings, queues, callbacks or display resources after disconnect. */
    fun retainedResources(): List<String>
}

/** Run with a fresh host and a manually driven clock. Includes a stall, late completions and a reconnect. */
@ExperimentalTitleManagerApi
fun verifyQueuedTitles(host: QueuedTitlesHost) {
    val first = PlayerConnection("Alex", "first")
    val second = PlayerConnection("Alex", "second")
    val owner = "east"
    fun sample(text: String, tick: Long) = ActiveTitle(Title(richText(text), null, 0, 4, 0), tick)
    fun flush(tick: Long, reason: String, vararg writes: TitleWrite) {
        expect("$reason at tick $tick", writes.toList(), host.flush(tick))
    }

    host.connect(first, "west")
    val quest = host.replace(first)
    val title = sample("Quest", 1)
    quest.update(title)
    host.move(first, owner)
    val delivery = TitleWrite(first, owner, "Quest")
    flush(1, "OWNER follow the connection after a move", delivery)
    quest.update(title)
    flush(2, "DUPLICATE suppress unchanged samples in one session")
    quest.update(sample("Quest", 3))
    flush(3, "REFRESH preserve a new start tick for identical text", delivery)
    quest.update(sample("Stale", 4))
    flush(9, "EXPIRED discard samples that elapsed during a stall")

    quest.update(sample("Queued", 10))
    val warning = host.replace(first)
    warning.update(sample("Quest", 10))
    quest.update(sample("Late", 10))
    quest.clear()
    flush(10, "REPLACEMENT discard old work and reassert even identical text", delivery)

    warning.update(sample("Old", 11))
    host.disconnect(first)
    host.connect(second, "north")
    val current = host.replace(second)
    current.update(sample("Back", 11))
    warning.update(sample("Late", 11))
    warning.clear()
    flush(11, "RECONNECT isolate pending work from the new connection", TitleWrite(second, "north", "Back"))
    current.clear()
    flush(12, "CLEAR end the current session exactly once", TitleWrite(second, "north", null))
    host.replace(second).update(sample("Pending", 13))
    host.disconnect(second)
    expect("LEAK release both connections and cancel callbacks", emptyList<String>(), host.retainedResources())
}
