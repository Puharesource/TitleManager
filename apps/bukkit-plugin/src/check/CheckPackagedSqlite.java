import dev.tarkan.titlemanager.bukkit.storage.SaveDiagnostics;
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
    static PlayerPersistence<PlayerInfo, SelectionHistory> open(File folder) {
        return PlayerPersistence.owned(
            () -> new SqlitePlayerStore(folder, Logger.getAnonymousLogger(), new SaveDiagnostics()),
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
        var file = dir.resolve("data/titlemanager.sqlite");
        var legacy = dir.resolve("playerinfo.sqlite");
        var backup = dir.resolve("data/backups/playerinfo.sqlite");
        var prior = UUID.randomUUID().toString();
        var alice = UUID.randomUUID();
        var bob = UUID.randomUUID().toString();
        var id = alice.toString();
        var finalChoice = new SelectionHistory(SelectionStrategy.SHUFFLE, "a", "b", Set.of("a", "b"), 5);
        var first = new SelectionHistory(SelectionStrategy.SEQUENTIAL, "b", "b", Set.of(), 0);
        var disabled = new PlayerInfo(alice, false, false, false, false, false, false);
        try {
            // Keep the 2.3.6 database open so committed data still lives in the WAL.
            try (var connection = DriverManager.getConnection("jdbc:sqlite:" + legacy);
                 var sql = connection.createStatement()) {
                sql.execute("PRAGMA journal_mode=WAL");
                sql.execute("CREATE TABLE playerinfo (uuid VARCHAR(36) NOT NULL, scoreboard_toggled INTEGER NOT NULL)");
                sql.execute("INSERT INTO playerinfo VALUES ('" + prior + "', 0)");
                try (var storage = open(dir.toFile())) {
                    if (!Files.isRegularFile(backup) || storage.load(prior).get().getPreferences().isSidebarEnabled()) {
                        throw new AssertionError("Missing SQLite snapshot or migrated Sidebar choice");
                    }
                }
                // The old database must not be reimported when the packaged plugin restarts.
                sql.execute("INSERT INTO playerinfo VALUES ('" + id + "', 0)");
            }
            try (var storage = open(dir.toFile())) {
                var defaults = storage.load(id).get().getPreferences();
                if (!defaults.isSidebarEnabled()) throw new AssertionError("Unexpected fresh defaults");
                storage.savePreferences(id, disabled);
                storage.savePreferences(id, defaults);
                storage.savePreferences(id, disabled);
                storage.saveWelcome(id, "home", first);
                storage.saveWelcome(id, "arena", first);
                storage.saveWelcome(id, "home", finalChoice);
            }
            try (var storage = open(dir.toFile())) {
                var saved = storage.load(id).get();
                var other = storage.load(bob).get();
                if (!saved.getPreferences().equals(disabled)
                    || !saved.getWelcomes().equals(Map.of("home", finalChoice, "arena", first))
                    || !other.getPreferences().isSidebarEnabled() || !other.getWelcomes().isEmpty()) {
                    throw new AssertionError("Player preferences or Welcome history lost on reopen");
                }
            }
        } finally {
            Files.deleteIfExists(backup);
            Files.deleteIfExists(backup.getParent());
            Files.deleteIfExists(legacy);
            Files.deleteIfExists(file);
            Files.delete(file.getParent());
            Files.delete(dir);
        }
    }
}
