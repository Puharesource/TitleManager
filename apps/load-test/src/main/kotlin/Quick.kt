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
    val profile = lines[3]
    repeat(lines[4].toInt()) { index ->
        val prefix = if (profile == "soak") "${index + 1}-" else ""
        if (index > 0) {
            while (Files.readString(Path.of("phase.txt")) != "${prefix}join") Thread.sleep(100)
        }
        runClients(profile, port, count, hold, index * count, prefix)
        if (profile == "soak") println("Closed $prefix")
    }
    val usedHeap = ManagementFactory.getMemoryMXBean().heapMemoryUsage.used
    println("Client JVM cpuNs=${os.processCpuTime - cpu} allocatedBytes=${threads.totalThreadAllocatedBytes - allocated} heapBytes=$usedHeap")
    println("Clients complete")
}

private fun runClients(profile: String, port: Int, count: Int, hold: Int, offset: Int, prefix: String) {
    val stress = profile == "stress"
    val pending = (offset + 1..offset + count).map { "TM" + it.toString().padStart(4, '0') }.toMutableSet()
    val events = LinkedBlockingQueue<Result<String>>()
    val clients = pending.map { name -> QuickHud(name) { events.add(Result.success(name)) } }
    Executors.newVirtualThreadPerTaskExecutor().use { workers ->
        try {
            if (stress || profile == "soak") {
                workers.execute {
                    var worst = -1L
                    while (!Thread.currentThread().isInterrupted) {
                        val start = System.nanoTime()
                        try {
                            Thread.sleep(100)
                        } catch (_: InterruptedException) {
                            break
                        }
                        val lag = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) - 100
                        if (lag > worst) {
                            println("Generator lagMs=$lag")
                            worst = lag
                        }
                    }
                }
            }
            for ((index, hud) in clients.withIndex()) {
                if (stress && index > 0 && index % 20 == 0) {
                    while (true) pending.remove(events.poll()?.getOrThrow() ?: break)
                    Thread.sleep(600)
                }
                workers.execute {
                    val name = hud.name
                    try {
                        connect(name, port, hud)
                    } catch (failure: Exception) {
                        events.add(Result.failure(IllegalStateException("$name session failed: ${failure.message}", failure)))
                    } finally {
                        hud.report()
                    }
                }
            }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
            while (pending.isNotEmpty()) {
                val event = events.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)
                    ?: error("Timeout waiting for $pending")
                pending.remove(event.getOrThrow())
            }
            println("All clients verified")
            if (profile == "soak") println("Ready $prefix")
            if (profile.isNotEmpty()) {
                verifyWorkload(clients, prefix) { events.poll(100, TimeUnit.MILLISECONDS)?.getOrThrow() }
            } else {
                events.poll(hold.toLong(), TimeUnit.SECONDS)?.getOrThrow()
            }
        } finally {
            workers.shutdownNow()
        }
    }
}
