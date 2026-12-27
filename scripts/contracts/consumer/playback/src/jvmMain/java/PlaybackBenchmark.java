import com.sun.management.ThreadMXBean;
import dev.tarkan.titlemanager.engine.animation.AnimationFrame;
import dev.tarkan.titlemanager.engine.placeholder.Placeholders;
import dev.tarkan.titlemanager.engine.placeholder.Request;
import dev.tarkan.titlemanager.engine.playback.Content;
import dev.tarkan.titlemanager.engine.playback.Playback;
import dev.tarkan.titlemanager.engine.text.RichText;
import java.lang.management.ManagementFactory;
import java.util.Arrays;

final class PlaybackBenchmark {
    private static final ThreadMXBean THREAD = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final int VIEWERS = 100;
    private static final int STEPS = 2000;
    private static final Request SCORE = new Request("score");
    private enum Workload { STATIC, ONE_BALANCE, POLL, SHARED_FRAME }

    private final int[] scores = new int[VIEWERS];
    private final RichText[] labels = new RichText[VIEWERS];
    private int reads;
    private int renders;
    private int deliveries;
    private final Placeholders<Integer> registry = new Placeholders<Integer>().provider("score", (i, argument) -> {
        reads++;
        return scores[i];
    });

    private void display(int viewer, RichText text) {
        if (!text.equals(labels[viewer])) {
            deliveries++;
            labels[viewer] = text;
        }
    }

    private void sample(Workload workload, boolean reactive, boolean report) {
        var live = new Playback<>(registry, (viewer, request) -> workload == Workload.POLL ? 50L : null);
        var score = ScoreKt.score();
        Content field = (time, inputs) -> {
            renders++;
            return switch (workload) {
                case STATIC -> new AnimationFrame(new RichText("HUD"), null);
                case SHARED_FRAME -> new AnimationFrame(new RichText("Frame " + time), 50L);
                default -> score.frameAt(time, inputs);
            };
        };
        for (int i = 0; i < VIEWERS; i++) {
            int viewer = i;
            if (reactive) live.watch(i, field, value -> display(viewer, value));
            else display(i, field.frameAt(0, registry.evaluate(i)).getContent());
        }
        reads = renders = deliveries = 0;
        long cpu = THREAD.getCurrentThreadCpuTime();
        long bytes = THREAD.getCurrentThreadAllocatedBytes();
        for (int step = 1; step <= STEPS; step++) {
            int viewer = step % VIEWERS;
            if (workload == Workload.ONE_BALANCE) scores[viewer]++;
            if (reactive) {
                live.advanceTo(step * 50L);
                if (workload == Workload.ONE_BALANCE) live.changed(viewer, SCORE);
            } else {
                for (int i = 0; i < VIEWERS; i++) {
                    display(i, field.frameAt(step * 50L, registry.evaluate(i)).getContent());
                }
            }
        }
        bytes = THREAD.getCurrentThreadAllocatedBytes() - bytes;
        cpu = THREAD.getCurrentThreadCpuTime() - cpu;
        int expected = switch (workload) {
            case ONE_BALANCE -> STEPS;
            case SHARED_FRAME -> STEPS * VIEWERS;
            default -> 0;
        };
        String last = switch (workload) {
            case STATIC -> "HUD";
            case SHARED_FRAME -> "Frame " + STEPS * 50L;
            default -> "Score " + (workload == Workload.ONE_BALANCE ? STEPS / VIEWERS : 0);
        };
        int expectedReads = switch (workload) {
            case POLL -> STEPS * VIEWERS;
            case ONE_BALANCE -> reactive ? STEPS : STEPS * VIEWERS;
            default -> 0;
        };
        int expectedRenders = !reactive ? STEPS * VIEWERS : switch (workload) {
            case ONE_BALANCE, SHARED_FRAME -> STEPS;
            default -> 0;
        };
        if (deliveries != expected || reads != expectedReads || renders != expectedRenders
            || !Arrays.stream(labels).allMatch(label -> last.equals(label.plainText()))) {
            throw new AssertionError(workload);
        }
        if (report && reactive && workload == Workload.STATIC && bytes != 0) {
            throw new AssertionError("Idle playback allocated " + bytes + " bytes");
        }
        if (report) {
            System.out.printf("%s %s renders=%d reads=%d deliveries=%d cpu_ns/step=%.1f bytes/step=%.1f%n",
                workload, reactive ? "reactive" : "explicit", renders, reads, deliveries,
                cpu / (double) STEPS, bytes / (double) STEPS);
        }
    }

    static void run() {
        for (var workload : Workload.values()) {
            for (int round = 0; round < 6; round++) {
                new PlaybackBenchmark().sample(workload, round % 2 == 0, round >= 3);
                new PlaybackBenchmark().sample(workload, round % 2 != 0, round >= 3);
            }
        }
    }
}
