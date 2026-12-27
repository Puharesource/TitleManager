import arena.Arena;
import arena.RoundTitles;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.plugin.Plugin;
import org.mockbukkit.mockbukkit.MockBukkit;

public final class CheckArena {
    public static void main(String[] args) {
        var server = MockBukkit.mock();
        try {
            var arena = MockBukkit.load(Arena.class);
            assert server.getPluginManager().getPlugin("TitleManager") == null;
            assert server.getServicesManager().getRegistrations(arena).isEmpty();
            assert arena.getDescription().getCommands().isEmpty();
            assert !arena.getDataFolder().exists() || arena.getDataFolder().list().length == 0;
            assert pending(arena) == 0;
            var player = server.addPlayer("Alex");
            assert "Round ready".equals(player.nextTitle()) : "No Arena Title";
            server.getScheduler().performTicks(9);
            assert player.nextTitle() == null;
            server.getScheduler().performOneTick();
            assert "".equals(player.nextTitle()) : "Missing clear";
            assert pending(arena) == 0;
            for (int i = 0; i < 16; i++) {
                var visitor = server.addPlayer("Visitor" + i);
                assert pending(arena) == 1;
                visitor.disconnect();
                assert pending(arena) == 0;
            }

            var quitter = server.addPlayer("Bob");
            assert "Round ready".equals(quitter.nextTitle());
            var active = server.addPlayer("Charlie");
            assert "Round ready".equals(active.nextTitle());
            quitter.disconnect();
            var scheduler = server.getScheduler();
            assert pending(arena) == 1;
            server.getPluginManager().disablePlugin(arena);
            assert !arena.getDataFolder().exists() || arena.getDataFolder().list().length == 0;
            assert pending(arena) == 0;
            assert "".equals(active.nextTitle()) : "Disable must clear an active Title";
            scheduler.performTicks(20);
            assert quitter.nextTitle() == null;
            assert active.nextTitle() == null;

            var host = MockBukkit.createMockPlugin();
            var borrowed = new AtomicBoolean();
            scheduler.runTaskLater(host, () -> borrowed.set(true), 15);
            try {
                RoundTitles.start(host, List.of(player, quitter));
                throw new AssertionError("Startup accepted a disconnected player");
            } catch (IllegalStateException expected) {
                assert expected.getMessage().contains("Stale Bukkit player");
            }
            assert "Round ready".equals(player.nextTitle());
            assert "".equals(player.nextTitle()) : "Startup did not roll back";
            assert pending(host) == 1;
            assert server.addPlayer("Dave").nextTitle() == null : "Registration leaked";

            var titles = RoundTitles.start(host, List.of(player));
            assert "Round ready".equals(player.nextTitle());
            scheduler.performTicks(5);
            titles.show(player);
            assert "Round ready".equals(player.nextTitle());
            scheduler.performTicks(5);
            assert player.nextTitle() == null : "Stale clear";
            titles.close();
            titles.close();
            assert "".equals(player.nextTitle());
            assert pending(host) == 1;
            scheduler.performTicks(10);
            assert player.nextTitle() == null;
            assert pending(host) == 0;
            assert borrowed.get() : "Host work was cancelled";
            try {
                titles.show(player);
                throw new AssertionError("Closed runtime accepted a Title");
            } catch (IllegalStateException expected) {
                assert expected.getMessage().contains("closed");
            }
        } finally {
            MockBukkit.unmock();
        }
    }

    private static long pending(Plugin owner) {
        return owner.getServer().getScheduler().getPendingTasks().stream()
            .filter(task -> task.getOwner() == owner && !task.isCancelled())
            .count();
    }
}
