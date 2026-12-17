package loadtest;

import com.sun.management.OperatingSystemMXBean;
import com.sun.management.ThreadMXBean;

import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicLong;

/** The main thread records a complete observation even on ticks with no HUD work. */
public final class Probe {
    private static final OperatingSystemMXBean OS = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
    private static final ThreadMXBean THREADS = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);
    private static final RuntimeMXBean JVM = ManagementFactory.getRuntimeMXBean();
    private static final String PREFIX = "dev.tarkan.titlemanager.";
    private static final ThreadLocal<Interval> INTERVALS = ThreadLocal.withInitial(Interval::new);
    private static final AtomicLong asyncNs = new AtomicLong();
    private static final AtomicLong asyncCalls = new AtomicLong();

    private static PrintWriter ticks;
    private static volatile Thread main;
    private static long start, mainNs, mainCpuNs, mainBytes, mainCalls;
    private static long previousCpu, previousBytes, previousUptime;
    private static String phase;

    private static final class Interval {
        long enteredAt, cpu, bytes;
        boolean active;
    }

    static void open() throws Exception {
        ticks = new PrintWriter(Files.newBufferedWriter(Path.of("ticks.csv")), true);
        ticks.println("phase,players,tickNs,mainNs,mainCalls,mainCpuNs,mainBytes,asyncNs,asyncCalls,"
            + "pending,serverCpuNs,serverBytes,fromMs,toMs");
        previousCpu = OS.getProcessCpuTime();
        previousBytes = THREADS.getTotalThreadAllocatedBytes();
        previousUptime = JVM.getUptime();
    }

    private static boolean owned(Object source) {
        return source != null && source.getClass().getName().startsWith(PREFIX);
    }

    public static boolean enter(Object source) {
        if (!owned(source) || main == null) return false;
        Interval interval = INTERVALS.get();
        if (interval.active) return false;
        interval.active = true;
        if (Thread.currentThread() == main) {
            interval.cpu = THREADS.getCurrentThreadCpuTime();
            interval.bytes = THREADS.getCurrentThreadAllocatedBytes();
        }
        interval.enteredAt = System.nanoTime();
        return true;
    }

    public static void exit(boolean active) {
        if (!active) return;
        long end = System.nanoTime();
        Interval interval = INTERVALS.get();
        interval.active = false;
        if (Thread.currentThread() == main) {
            mainNs += end - interval.enteredAt;
            mainCpuNs += THREADS.getCurrentThreadCpuTime() - interval.cpu;
            mainBytes += THREADS.getCurrentThreadAllocatedBytes() - interval.bytes;
            mainCalls++;
        } else {
            // Virtual threads have no per-thread CPU or allocation counters.
            asyncNs.addAndGet(end - interval.enteredAt);
            asyncCalls.incrementAndGet();
        }
    }

    public static void startTick() throws Exception {
        main = Thread.currentThread();
        String next = Files.readString(Path.of("phase.txt")).trim();
        if (!next.equals(phase) && next.startsWith("retain-")) {
            System.gc();
            long heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
            if (Boolean.getBoolean("loadtest.soak") && !next.equals("retain-idle"))
                Resources.sample(next.substring("retain-".length()), THREADS.getThreadCount());
            Files.writeString(Path.of(next), Long.toString(heap));
        }
        if (!next.equals(phase)) Files.writeString(Path.of("active-phase.txt"), next);
        phase = next;
        start = System.nanoTime();
    }

    public static void endTick(Object server) throws Exception {
        long duration = System.nanoTime() - start;
        // The agent loads before Paper's isolated classloader exists.
        var loader = server.getClass().getClassLoader();
        Class<?> bukkit = loader.loadClass("org.bukkit.Bukkit");
        Collection<?> online = (Collection<?>) bukkit.getMethod("getOnlinePlayers").invoke(null);
        int players = online.size();
        if (Boolean.getBoolean("loadtest.soak") && phase.startsWith("retain-") && phase.endsWith("-steady"))
            Resources.players(online);
        Object scheduler = bukkit.getMethod("getScheduler").invoke(null);
        var tasks = loader.loadClass("org.bukkit.scheduler.BukkitScheduler").getMethod("getPendingTasks");
        var owner = loader.loadClass("org.bukkit.scheduler.BukkitTask").getMethod("getOwner");
        int pending = 0;
        for (Object task : (Collection<?>) tasks.invoke(scheduler))
            if (owned(owner.invoke(task))) pending++;

        long cpu = OS.getProcessCpuTime();
        long bytes = THREADS.getTotalThreadAllocatedBytes();
        long uptime = JVM.getUptime();
        ticks.println(phase + "," + players + "," + duration + "," + mainNs + "," + mainCalls + ","
            + mainCpuNs + "," + mainBytes + "," + asyncNs.getAndSet(0) + "," + asyncCalls.getAndSet(0)
            + "," + pending + "," + (cpu - previousCpu) + "," + (bytes - previousBytes) + ","
            + previousUptime + "," + uptime);
        previousCpu = cpu;
        previousBytes = bytes;
        previousUptime = uptime;
        mainNs = mainCpuNs = mainBytes = mainCalls = 0;
    }
}
