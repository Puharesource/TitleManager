package dev.tarkan.titlemanager.minecraft.platform

/**
 * One lifetime per integration, independent of any configuration or connection.
 * Own sessions, registrations and cancellation handles. Leave shared queues and schedulers with the host.
 * Close on a thread where the resources can be released.
 */
class DisplayOwner : AutoCloseable {
    private val resources = mutableMapOf<Any, AutoCloseable>()
    private var closed = false

    val isClosed: Boolean get() = locked(resources) { closed }

    /**
     * Transfer ownership and return a handle to withdraw and close this resource early.
     * A retired owner immediately closes a late resource and rejects the transfer.
     */
    fun own(resource: AutoCloseable): AutoCloseable {
        val key = Any()
        locked(resources) {
            if (!closed) {
                resources[key] = resource
                return AutoCloseable { locked(resources) { resources.remove(key) }?.close() }
            }
        }
        resource.close()
        error("Display owner is closed")
    }

    override fun close() {
        val retiring = locked(resources) {
            if (closed) return
            closed = true
            resources.values.toList().also { resources.clear() }
        }
        var failure: Throwable? = null
        for (resource in retiring.asReversed()) {
            try {
                resource.close()
            } catch (cause: Throwable) {
                if (failure == null) failure = cause else failure.addSuppressed(cause)
            }
        }
        failure?.let { throw it }
    }
}
