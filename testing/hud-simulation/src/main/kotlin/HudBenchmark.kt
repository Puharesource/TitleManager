package dev.tarkan.titlemanager.simulation

import com.sun.management.OperatingSystemMXBean
import com.sun.management.ThreadMXBean
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.lang.management.ManagementFactory
import java.security.MessageDigest

@Serializable
private data class Sample(
    val mainThreadCpuNanos: Long,
    val totalCpuNanos: Long,
    val allocatedBytes: Long,
    val retainedBytes: Long,
)

@Serializable
private data class Result(
    val name: String,
    val players: Int,
    val configuration: String,
    val samples: List<Sample>,
)

@Serializable
private data class Report(
    val revision: String,
    val jvm: String,
    val hardware: String,
    val server: String,
    val warmups: Int,
    val ticks: Int,
    val workloads: List<Result>,
    val shipped: Result? = null,
)

private val thread = (ManagementFactory.getThreadMXBean() as ThreadMXBean).apply {
    check(isCurrentThreadCpuTimeSupported && isThreadAllocatedMemorySupported)
    isThreadCpuTimeEnabled = true
    isThreadAllocatedMemoryEnabled = true
}

internal class MainThreadMeter {
    var nanos = 0L
        private set

    private var start = 0L

    fun startTick() {
        start = thread.currentThreadCpuTime
    }

    fun endTick() {
        nanos += thread.currentThreadCpuTime - start
    }
}

private fun liveHeap(): Long {
    System.gc()
    return ManagementFactory.getMemoryMXBean().heapMemoryUsage.used
}

private const val TICKS = 60
private val json = Json { prettyPrint = true }

private fun BenchmarkWorkload.measure(warmups: Int, samples: Int): Result {
    validate()
    val measurements = mutableListOf<Sample>()
    lateinit var configuration: String
    repeat(warmups + samples) { iteration ->
        val trace = run { inputs ->
            simulation.recordTrace = false
            val files = inputs.toSortedMap().entries.joinToString("\u0000") { (path, text) -> "$path\u0000$text" }
            configuration = MessageDigest.getInstance("SHA-256").digest(files.toByteArray()).toHexString()
            val meter = MainThreadMeter()
            val baseline = liveHeap()
            reload(inputs)
            advanceTo(25)

            // All simulated async and main-thread work runs serially on this platform thread.
            simulation.mainThreadMeter = meter
            val allocated = thread.currentThreadAllocatedBytes
            val cpu = thread.currentThreadCpuTime
            advanceTo(25L + TICKS)
            val total = thread.currentThreadCpuTime - cpu
            val bytes = thread.currentThreadAllocatedBytes - allocated
            simulation.mainThreadMeter = null

            val retained = liveHeap() - baseline
            if (iteration >= warmups) measurements.add(Sample(meter.nanos, total, bytes, retained))
        }
        check(trace.packets.isEmpty() && trace.operations.isEmpty()) { "Benchmark retained packet or work history" }
    }
    return Result(name, players, configuration, measurements)
}

private fun hardware(): String {
    val os = ManagementFactory.getOperatingSystemMXBean() as OperatingSystemMXBean
    val cpu = when {
        os.name == "Mac OS X" -> ProcessBuilder("/usr/sbin/sysctl", "-n", "machdep.cpu.brand_string")
            .start().inputStream.bufferedReader().use { it.readLine() }

        File("/proc/cpuinfo").isFile -> File("/proc/cpuinfo").useLines { lines ->
            lines.firstOrNull { it.startsWith("model name") }?.substringAfter(':')?.trim()
        }

        else -> System.getenv("PROCESSOR_IDENTIFIER")
    }
    return "${os.name} ${os.version} ${os.arch} ${cpu.orEmpty()}, ${os.availableProcessors} CPUs, ${os.totalMemorySize} bytes"
}

internal fun runBenchmark(revision: String, workloads: List<BenchmarkWorkload>, warmups: Int, samples: Int): String {
    require(warmups >= 1 && samples >= 2) { "Run at least one warmup and two samples." }
    val runtime = ManagementFactory.getRuntimeMXBean()
    val report = Report(
        revision,
        "${runtime.vmVendor} ${runtime.vmName} ${runtime.vmVersion}, heap ${Runtime.getRuntime().maxMemory()}, " +
            ManagementFactory.getGarbageCollectorMXBeans().joinToString { it.name },
        hardware(),
        "$BENCHMARK_VERSION ${System.getProperty("hud.build.$BENCHMARK_VERSION")} ${titleTarget(BENCHMARK_VERSION).automatic}",
        warmups,
        TICKS,
        workloads.map { it.measure(warmups, samples) },
        workloads.singleOrNull { it.name == "default" }?.let {
            BenchmarkWorkload("shipped", it.players).measure(warmups, samples)
        },
    )
    return json.encodeToString(report)
}

private fun Result.summary(): String {
    fun range(metric: (Sample) -> Long): String {
        val values = samples.map(metric).sorted()
        val median = (values[(values.size - 1) / 2] + values[values.size / 2]) / 2
        return "$median [${values.first()}..${values.last()}]"
    }
    return "$name ($players players)  main ns ${range(Sample::mainThreadCpuNanos)}  " +
        "total ns ${range(Sample::totalCpuNanos)}  allocated B ${range(Sample::allocatedBytes)}  " +
        "retained B ${range(Sample::retainedBytes)}"
}

fun main(args: Array<String>) {
    val (players, warmups, samples, path, revision) = args
    val output = File(path)
    output.delete()
    val workloads = if (java.lang.Boolean.getBoolean("hud.visibility")) {
        listOf(visibilityWorkload(players.toInt()))
    } else {
        benchmarkWorkloads(players.toInt())
    }
    val result = runBenchmark(revision, workloads, warmups.toInt(), samples.toInt())
    output.parentFile.mkdirs()
    output.writeText(result)
    val report = json.decodeFromString<Report>(result)
    println("$revision  ${report.server}\n${report.hardware}\n${report.jvm}")
    println("Median [min..max] across $samples samples of $TICKS simulated ticks after $warmups warmups.")
    report.workloads.forEach { println(it.summary()) }
    report.shipped?.let { println(it.summary()) }
    println("Raw samples: $output")
}
