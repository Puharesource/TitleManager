package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.plugin.HudObserver
import dev.tarkan.titlemanager.hud.ActionbarPacket
import dev.tarkan.titlemanager.hud.BossBarPacket
import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.PlayerListPacket
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import kotlinx.coroutines.ThreadContextElement
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

enum class Display(val capability: String) {
    TITLE(RuntimeCapability.TITLES),
    ACTIONBAR(RuntimeCapability.ACTIONBAR),
    BOSS_BAR(RuntimeCapability.BOSS_BAR),
    PLAYER_LIST(RuntimeCapability.PLAYER_LIST),
    SIDEBAR(RuntimeCapability.SIDEBAR),
}

data class HudWork(
    val renders: Int = 0,
    val lookups: Int = 0,
    val conversions: Int = 0,
    val scheduled: Int = 0,
    val packets: Int = 0,
    val bytes: Long = 0,
    val preparedFrames: Int = 0,
    val formats: Int = 0,
)

data class HudOperation(val tick: Long, val player: String?, val display: Display?, val kind: Kind) {
    enum class Kind { RENDER, LOOKUP, CONVERSION, SCHEDULED, FRAME, SAMPLE, PLAYER_SNAPSHOT, FORMAT, COUNTDOWN, COUNTDOWN_PULSE }
}

fun Trace.work(ticks: LongRange = 0L..tick, player: String? = null, display: Display? = null): HudWork {
    val selected = operations.filter {
        it.tick in ticks && (player == null || it.player == player) && (display == null || it.display == display)
    }
    val client = Client(version)
    var count = 0
    var bytes = 0L
    for (packet in packets) {
        if (packet.tick !in ticks || (player != null && packet.recipient != player)) continue
        if (display != null) {
            val surface = when (client.receive(packet)) {
                is TitlePacket -> Display.TITLE
                is ActionbarPacket -> Display.ACTIONBAR
                is PlayerListPacket -> Display.PLAYER_LIST
                is BossBarPacket -> Display.BOSS_BAR
                is SidebarPacket -> Display.SIDEBAR
            }
            if (surface != display) continue
        }
        count++
        // Packet ID as a VarInt, then payload. The simulator does not add transport framing.
        bytes += packet.payload.size + maxOf(1, (32 - packet.id.countLeadingZeroBits() + 6) / 7)
    }
    return HudWork(
        selected.count { it.kind == HudOperation.Kind.RENDER },
        selected.count { it.kind == HudOperation.Kind.LOOKUP || it.kind == HudOperation.Kind.SAMPLE },
        selected.count { it.kind == HudOperation.Kind.CONVERSION },
        selected.count { it.kind == HudOperation.Kind.SCHEDULED },
        count,
        bytes,
        selected.count { it.kind == HudOperation.Kind.FRAME },
        selected.count { it.kind == HudOperation.Kind.FORMAT },
    )
}

internal class WorkRecorder(private val server: SimulatedServer) : HudObserver {
    val operations = mutableListOf<HudOperation>()
    private var current: Session? = null
    private object SessionKey : CoroutineContext.Key<Session>

    private inner class Session(val player: String, val display: Display) :
        AbstractCoroutineContextElement(SessionKey),
        ThreadContextElement<Session?> {
        private var lastRun: Long? = null

        override fun updateThreadContext(context: CoroutineContext): Session? {
            val previous = current
            current = this
            // Count distinct times this session runs, coalescing continuations at the same instant.
            val now = server.elapsedMillis
            if (lastRun != now) {
                lastRun = now
                record(HudOperation.Kind.SCHEDULED)
            }
            return previous
        }

        override fun restoreThreadContext(context: CoroutineContext, oldState: Session?) {
            current = oldState
        }
    }

    override fun session(player: String, capability: String): CoroutineContext = Session(player, Display.entries.single { it.capability == capability })

    override fun <T> inSession(context: CoroutineContext, work: () -> T): T {
        val session = context[SessionKey] ?: return work()
        val previous = session.updateThreadContext(context)
        return try {
            work()
        } finally {
            session.restoreThreadContext(context, previous)
        }
    }

    private fun record(kind: HudOperation.Kind) {
        val session = current ?: return
        operations += HudOperation(server.workTick, session.player, session.display, kind)
    }

    var pending = 0
        private set

    override fun pendingHandoffs(count: Int) {
        pending = count
    }

    override fun countdownPulse() {
        operations += HudOperation(server.workTick, null, null, HudOperation.Kind.COUNTDOWN_PULSE)
    }

    override fun countdownWake() {
        operations += HudOperation(server.workTick, null, null, HudOperation.Kind.COUNTDOWN)
    }

    override fun playerSnapshot() {
        operations += HudOperation(server.workTick, null, null, HudOperation.Kind.PLAYER_SNAPSHOT)
    }

    override fun sample() {
        operations += HudOperation(server.workTick, null, null, HudOperation.Kind.SAMPLE)
    }

    override fun formatInput() = record(HudOperation.Kind.FORMAT)
    override fun lookup() = record(HudOperation.Kind.LOOKUP)
    override fun render() = record(HudOperation.Kind.RENDER)
    override fun frame() = record(HudOperation.Kind.FRAME)
    override fun conversion() = record(HudOperation.Kind.CONVERSION)
}
