import dev.tarkan.titlemanager.engine.placeholder.Placeholders;
import dev.tarkan.titlemanager.engine.placeholder.Request;
import dev.tarkan.titlemanager.engine.playback.Playback;
import java.util.ArrayList;
import java.util.List;

public final class JavaPlayback {
    public static void main(String[] args) throws Exception {
        var labels = new ArrayList<String>();
        var recipient = new int[] {1};
        var registry = new Placeholders<int[]>().provider("score", (player, argument) -> player[0]);
        var live = new Playback<>(registry);
        try (var row = live.watch(recipient, ScoreKt.score(), text -> labels.add(text.plainText()))) {
            recipient[0]++;
            live.changed(recipient, new Request("score"));
        }
        live.changed(recipient, new Request("score"));
        if (!labels.equals(List.of("Score 1", "Score 2"))) throw new AssertionError(labels);
        if (args.length > 0 && args[0].equals("benchmark")) PlaybackBenchmark.run();
    }
}
