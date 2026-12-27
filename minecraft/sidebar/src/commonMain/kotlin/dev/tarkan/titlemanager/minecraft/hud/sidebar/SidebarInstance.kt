package dev.tarkan.titlemanager.minecraft.hud.sidebar

/** Mark this Instance dirty. Read [SidebarInstance.current] after the playback operation returns. */
fun interface SidebarListener {
    fun changed()
}

/** One subscriber to a borrowed Playback. Changes coalesce between reads. */
class SidebarInstance internal constructor(private var sample: (() -> SidebarState)?) : AutoCloseable {
    private val subscriptions = mutableListOf<AutoCloseable>()
    private var previous: SidebarState? = null

    val current: SidebarState
        get() = previous ?: checkNotNull(sample) { "Sidebar is closed." }.invoke().also { previous = it }

    internal fun subscribe(subscription: AutoCloseable) {
        subscriptions.add(subscription)
    }

    internal fun invalidate(listener: SidebarListener) {
        if (previous == null) return
        previous = null
        listener.changed()
    }

    override fun close() {
        sample = null
        previous = null
        subscriptions.forEach { it.close() }
        subscriptions.clear()
    }
}
