import dev.tarkan.titlemanager.bukkit.storage.SqlitePlayerStore;
import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo;
import dev.tarkan.titlemanager.minecraft.storage.PlayerPersistence;
import dev.tarkan.titlemanager.selection.SelectionHistory;
import dev.tarkan.titlemanager.selection.SelectionStrategy;
import java.io.File;
import java.nio.file.Files;
import java.sql.DriverManager;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

// Run in a fresh JVM with only the packaged plugin on its classpath.
class CheckPackagedSqlite {
    static PlayerPersistence<PlayerInfo, SelectionHistory> open(File file) {
        return PlayerPersistence.owned(
            () -> new SqlitePlayerStore(file, Logger.getAnonymousLogger()),
            Throwable::printStackTrace
        );
    }

    public static void main(String[] args) throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            if (!connection.isValid(1)) {
                throw new IllegalStateException("Packaged SQLite driver could not open a database");
            }
        }
        var dir = Files.createTempDirectory("titlemanager-sqlite");
        var file = dir.resolve("playerinfo.sqlite");
        var alice = UUID.randomUUID();
        var bob = UUID.randomUUID().toString();
        var id = alice.toString();
        var finalChoice = new SelectionHistory(SelectionStrategy.SHUFFLE, "a", "b", Set.of("a", "b"), 5);
        var first = new SelectionHistory(SelectionStrategy.SEQUENTIAL, "b", "b", Set.of(), 0);
        var disabled = new PlayerInfo(alice, false, false, false, false, false, false);
        try {
            try (var storage = open(file.toFile())) {
                var defaults = storage.load(id).get().getPreferences();
                if (!defaults.isSidebarEnabled()) throw new AssertionError("Unexpected fresh defaults");
                storage.savePreferences(id, disabled);
                storage.savePreferences(id, defaults);
                storage.savePreferences(id, disabled);
                storage.saveWelcome(id, "home", first);
                storage.saveWelcome(id, "arena", first);
                storage.saveWelcome(id, "home", finalChoice);
            }
            try (var storage = open(file.toFile())) {
                var saved = storage.load(id).get();
                var other = storage.load(bob).get();
                if (!saved.getPreferences().equals(disabled)
                    || !saved.getWelcomes().equals(Map.of("home", finalChoice, "arena", first))
                    || !other.getPreferences().isSidebarEnabled() || !other.getWelcomes().isEmpty()) {
                    throw new AssertionError("Player preferences or Welcome history lost on reopen");
                }
            }
        } finally {
            Files.deleteIfExists(file);
            Files.delete(dir);
        }
    }
}
