@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

import dev.tarkan.titlemanager.minecraft.hud.title.ActiveTitle
import dev.tarkan.titlemanager.minecraft.platform.Capabilities
import dev.tarkan.titlemanager.minecraft.platform.MinecraftPlatform
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection
import dev.tarkan.titlemanager.minecraft.platform.PlayerQueue
import dev.tarkan.titlemanager.minecraft.platform.Scheduler
import dev.tarkan.titlemanager.minecraft.platform.Submission
import dev.tarkan.titlemanager.minecraft.platform.Task
import dev.tarkan.titlemanager.minecraft.platform.TitleDelivery
import dev.tarkan.titlemanager.testing.platform.QueuedTitle
import dev.tarkan.titlemanager.testing.platform.QueuedTitlesHost
import dev.tarkan.titlemanager.testing.platform.TitleWrite
import dev.tarkan.titlemanager.testing.platform.verifyQueuedTitles

private enum class Fault { OWNER, DUPLICATE, REFRESH, EXPIRED, REPLACEMENT, RECONNECT, LEAK }

private class QueuedServer(private val fault: Fault? = null) :
    QueuedTitlesHost,
    TitleDelivery {
    private val owners = mutableMapOf<PlayerConnection, String>()
    private val connections = mutableMapOf<PlayerConnection, PlayerQueue>()
    private val pending = mutableListOf<Task>()
    private val writes = mutableListOf<TitleWrite>()
    private var runningOn = "outside"
    private var tick = 0L
    private val scheduler = Scheduler { player, _, task ->
        val connection = checkNotNull(player)
        val submittedOn = owners.getValue(connection)
        val callback = Task {
            runningOn = if (fault == Fault.OWNER) submittedOn else owners.getValue(connection)
            task.run()
            runningOn = "outside"
        }
        pending.add(callback)
        AutoCloseable { pending.remove(callback) }
    }
    private val platform = MinecraftPlatform.builder().provide(Capabilities.titles, this).build()

    override fun show(player: PlayerConnection, title: ActiveTitle) {
        writes.add(TitleWrite(player, runningOn, title.title.text.plainText()))
    }

    override fun clear(player: PlayerConnection) {
        writes.add(TitleWrite(player, runningOn, null))
    }

    override fun connect(player: PlayerConnection, owner: String) {
        owners[player] = owner
        connections[player] = PlayerQueue(player, scheduler, 16)
    }

    override fun move(player: PlayerConnection, owner: String) {
        owners[player] = owner
    }

    override fun replace(player: PlayerConnection): QueuedTitle {
        val queue = connections.getValue(player)
        val session = queue.replace(Capabilities.titles)
        return object : QueuedTitle {
            private var last: ActiveTitle? = null

            override fun update(title: ActiveTitle) {
                val result = session.submit { current ->
                    val previous = last
                    val same = previous?.title?.text == title.title.text
                    if (same && fault == Fault.REFRESH) return@submit
                    if (same && previous.startedAt == title.startedAt && fault != Fault.DUPLICATE) return@submit
                    if (title.at(tick) == null && fault != Fault.EXPIRED) return@submit
                    platform.titles.show(current, title.title, title.startedAt)
                    last = title
                }
                check(result != Submission.FULL) { "Title queue full for $player" }
            }

            override fun clear() {
                val result = if (fault == Fault.REPLACEMENT) {
                    queue.submit { platform.titles.clear(it) }
                } else {
                    session.end { platform.titles.clear(it) }
                }
                check(result != Submission.FULL) { "Title queue full for $player" }
            }
        }
    }

    override fun disconnect(player: PlayerConnection) {
        if (fault == Fault.RECONNECT) return
        connections.remove(player)?.close()
        if (fault != Fault.LEAK) owners.remove(player)
    }

    override fun flush(tick: Long): List<TitleWrite> {
        this.tick = tick
        val callbacks = pending.toList()
        pending.clear()
        callbacks.forEach { it.run() }
        return writes.toList().also { writes.clear() }
    }

    override fun retainedResources() = buildList {
        owners.keys.forEach { add("owner for $it") }
        connections.keys.forEach { add("queue for $it") }
        if (pending.isNotEmpty()) add("${pending.size} pending callbacks")
    }
}

fun checkQueue() {
    verifyQueuedTitles(QueuedServer())
    for (fault in Fault.entries) {
        val failure = runCatching { verifyQueuedTitles(QueuedServer(fault)) }.exceptionOrNull()
        check(failure is IllegalStateException && fault.name in failure.message.orEmpty()) {
            "Expected conformance failure for $fault, got $failure"
        }
        println("Detected ${failure.message}")
    }
}
