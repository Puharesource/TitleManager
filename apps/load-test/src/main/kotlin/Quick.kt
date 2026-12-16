import com.sun.management.OperatingSystemMXBean
import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

fun main() {
    val request = Path.of("clients.start")
    while (!Files.exists(request)) Thread.sleep(100)
    val lines = Files.readAllLines(request)
    val (port, count, hold) = lines.take(3).map(String::toInt)
    val os = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean::class.java)
    val threads = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
    val cpu = os.processCpuTime
    val allocated = threads.totalThreadAllocatedBytes
    val pending = (1..count).map { "TM" + it.toString().padStart(4, '0') }.toMutableSet()
    val events = LinkedBlockingQueue<Result<String>>()
    val clients = pending.map { name -> QuickHud(name) { events.add(Result.success(name)) } }
    Executors.newVirtualThreadPerTaskExecutor().use { workers ->
        try {
            for (hud in clients) workers.execute {
                val name = hud.name
                try {
                    connect(name, port, hud)
                } catch (failure: Exception) {
                    events.add(Result.failure(IllegalStateException("$name session failed: ${failure.message}", failure)))
                } finally {
                    hud.report()
                }
            }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
            while (pending.isNotEmpty()) {
                val event = events.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)
                    ?: error("Timeout waiting for $pending")
                pending.remove(event.getOrThrow())
            }
            println("All clients verified")
            if (lines[3] == "standard") {
                verifyStandard(clients) { events.poll(100, TimeUnit.MILLISECONDS)?.getOrThrow() }
            } else {
                events.poll(hold.toLong(), TimeUnit.SECONDS)?.getOrThrow()
            }
        } finally {
            workers.shutdownNow()
        }
    }
    val usedHeap = ManagementFactory.getMemoryMXBean().heapMemoryUsage.used
    println("Client JVM cpuNs=${os.processCpuTime - cpu} allocatedBytes=${threads.totalThreadAllocatedBytes - allocated} heapBytes=$usedHeap")
    println("Clients complete")
}
