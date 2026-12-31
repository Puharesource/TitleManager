import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import kotlinx.coroutines.runBlocking
import org.mockbukkit.mockbukkit.MockBukkit
import java.lang.management.ManagementFactory
import java.util.UUID

fun main() {
    val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    val process = ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean
    val players = List(100) { UUID(0L, it.toLong()) }
    fun workers() = threads.getThreadInfo(threads.allThreadIds).filterNotNull().filter {
        it.threadName == "TitleManager storage" || it.threadName == "TitleManager SQLite"
    }

    MockBukkit.mock()
    try {
        val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
        val storage = plugin.runtime.storage
        runBlocking {
            players.forEach { storage.load(it) }
            repeat(10) { index ->
                val enabled = index % 2 == 1
                val choice = SelectionHistory(SelectionStrategy.SEQUENTIAL, "$index", "$index", emptySet())
                val bytes = threads.totalThreadAllocatedBytes
                val cpu = process.processCpuTime
                val caller = threads.currentThreadCpuTime
                val start = System.nanoTime()
                for (id in players) {
                    storage.setSidebarEnabled(id, enabled)
                    storage.recordWelcome(id, "home", choice)
                    storage.unload(id)
                }
                val submit = System.nanoTime() - start
                val mainTime = threads.currentThreadCpuTime - caller
                for (id in players) {
                    check(storage.load(id).isSidebarEnabled == enabled)
                    check(storage.welcomeHistory(id, "home") == choice)
                }
                val wall = System.nanoTime() - start
                val total = process.processCpuTime - cpu
                val allocated = threads.totalThreadAllocatedBytes - bytes
                println("STORAGE,$index,$submit,$mainTime,$wall,$total,$allocated")
            }
        }
        val idle = workers()
        val ids = idle.map { it.threadId }.toLongArray()
        val bytes = threads.getThreadAllocatedBytes(ids).sum()
        val cpu = threads.getThreadCpuTime(ids).sum()
        Thread.sleep(500)
        val spent = threads.getThreadCpuTime(ids).sum() - cpu
        val allocated = threads.getThreadAllocatedBytes(ids).sum() - bytes
        println("IDLE,${ids.size},$spent,$allocated")
    } finally {
        MockBukkit.unmock()
        println("RETAINED,${workers().size}")
    }
}
