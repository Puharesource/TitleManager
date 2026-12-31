import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bukkit.event.HandlerList
import org.mockbukkit.mockbukkit.MockBukkit
import java.lang.management.ManagementFactory

/** Run in a fresh JVM for each cold start. Keep collections and resource checks outside timed operations. */
fun main() {
    val server = MockBukkit.mock()
    val memory = ManagementFactory.getMemoryMXBean()
    val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    try {
        val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
        fun measure(phase: String, action: () -> Unit) {
            val allocated = threads.totalThreadAllocatedBytes
            val start = System.nanoTime()
            action()
            val elapsed = System.nanoTime() - start
            val bytes = threads.totalThreadAllocatedBytes - allocated
            println("RUNTIME,$phase,$elapsed,$bytes")
        }

        fun resources(phase: String): List<Int> {
            memory.gc()
            val counts = listOf(
                HandlerList.getRegisteredListeners(plugin).size,
                server.scheduler.pendingTasks.count { it.owner === plugin && !it.isCancelled },
                server.servicesManager.getRegistrations(plugin).size,
                Thread.getAllStackTraces().keys.count { it.name.startsWith("TitleManager ") },
            )
            println("RESOURCES,$phase,${memory.heapMemoryUsage.used},${counts.joinToString(",")}")
            return counts
        }
        measure("enable") { server.pluginManager.enablePlugin(plugin) }
        val owner = MockBukkit.createMockPlugin("Guide")
        val api = TitleManagerServices.requireFor(owner)
        resources("enabled")
        repeat(5) { plugin.reload() }
        val settled = resources("warm")
        repeat(30) {
            measure("reload", plugin::reload)
            check(TitleManagerServices.findFor(owner) === api)
        }
        check(resources("reloaded") == settled)
        server.pluginManager.disablePlugin(plugin)
        check(TitleManagerServices.findFor(owner) == null)
        server.scheduler.performOneTick()
        check(resources("disabled").all { it == 0 })
    } finally {
        MockBukkit.unmock()
    }
}
