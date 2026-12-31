import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager;
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider;
import dev.tarkan.titlemanager.bukkit.configuration.OfflineValidationKt;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

class Probe {
    private static final ConfigurationResourceProvider RESOURCES =
        Probe.class.getClassLoader()::getResourceAsStream;

    private static final String LEGACY = """
        # 2.x installation
        scoreboard:
          enabled: false
          title: 0x10
          lines: [Bottom, TRUE, Null, 0012, Top]
          disabled-worlds: [arena]
        """;

    private static final String BOARD = """
        # Player stats
        title: 'Stats' # heading
        showScores: false
        content: |- # replaced block
          Bottom

          Top
        worlds:
          arena: {title: 'Arena', content: 'Solo'}
          shop: {enabled: false, showScores: true, content: 'Closed'}
        """;

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);
        Path legacy = Files.createDirectory(root.resolve("legacy"));
        Files.writeString(legacy.resolve("config.yml"), LEGACY);
        var migrated = new ConfigurationManager(RESOURCES, legacy).getScoreboardConfiguration();
        assert !migrated.getEnabled();
        assert migrated.getTitle().equals("0x10");
        assert migrated.getContent().equals("Bottom\nTRUE\nNull\n0012\nTop") : migrated.getContent();
        assert Files.readString(legacy.resolve("config.yml.legacy-backup")).equals(LEGACY);
        assert Files.readString(legacy.resolve("config.yml")).startsWith("schemaVersion: 1");

        Path folder = Files.createDirectory(root.resolve("defaults"));
        var defaults = new ConfigurationManager(RESOURCES, folder).getScoreboardConfiguration();
        assert defaults.getRows().size() == 10 && !defaults.getShowScores();
        Path file = folder.resolve("sidebar.yml");
        Files.writeString(file, """
            rows: [Main]
            showScores: true
            worlds:
              arena: {showScores: false}
              shop: {}
            """);
        var worlds = new ConfigurationManager(RESOURCES, folder).getScoreboardConfiguration().getWorlds();
        assert !worlds.get("arena").getShowScores() && worlds.get("shop").getShowScores();
        Files.writeString(file, BOARD);
        var before = new ConfigurationManager(RESOURCES, folder).getScoreboardConfiguration();
        assert before.getWorlds().get("arena").getShowScores();
        assert !before.getWorlds().get("shop").getEnabled();
        assert Files.readString(file).equals(BOARD);

        List<Path> originalFiles = files(folder);
        String proposed = null;
        var memory = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (int i = -10; i < 21; i++) {
            long initialBytes = memory.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            var board = new ConfigurationManager(RESOURCES, folder).getScoreboardConfiguration();
            long loaded = System.nanoTime();
            long loadedBytes = memory.getCurrentThreadAllocatedBytes();
            var preview = OfflineValidationKt.convertSidebarOffline(folder, Map.of(), false);
            long converted = System.nanoTime();
            long convertedBytes = memory.getCurrentThreadAllocatedBytes();
            assert board.getTitle().equals("Stats");
            assert preview.getExitCode() == 0 : preview.getErrors();
            proposed = preview.getSidebarConversion().getProposed();
            assert proposed.contains("# Player stats");
            assert proposed.contains("title: 'Stats' # heading");
            if (i >= 0) System.out.println((loaded - start) + " " + (converted - loaded)
                + " " + (loadedBytes - initialBytes) + " " + (convertedBytes - loadedBytes));
        }
        assert Files.readString(file).equals(BOARD);
        var applied = OfflineValidationKt.convertSidebarOffline(folder, Map.of(), true);
        assert applied.getExitCode() == 0 : applied.getErrors();
        assert Files.readString(file).equals(proposed);
        assert proposed.equals(applied.getSidebarConversion().getProposed());
        Path backup = folder.resolve("sidebar.yml.backup");
        assert Files.readString(backup).equals(BOARD);
        assert files(folder).stream().filter(path -> !path.equals(backup)).toList().equals(originalFiles);
        assert proposed.contains("# replaced block");
        var after = new ConfigurationManager(RESOURCES, folder).getScoreboardConfiguration();
        assert after.getRows().stream().map(row -> row.getText()).toList().equals(List.of("Top", "", "Bottom"));
        assert !after.getShowScores() && after.getWorlds().get("arena").getShowScores();
        assert !after.getWorlds().get("shop").getEnabled();

        Path announcements = Files.createDirectory(root.resolve("announcements"));
        var source = new StringBuilder("announcements:\n");
        for (int i = 0; i < 200; i++) {
            source.append("  item").append(i).append(": {titles: [Hi]}\n");
        }
        Path fileToConvert = announcements.resolve("announcer.yml");
        Files.writeString(fileToConvert, source);
        var converted = OfflineValidationKt.convertAnnouncementsOffline(announcements, Map.of(), true);
        assert converted.getExitCode() == 0 : converted.getErrors();
        String text = Files.readString(fileToConvert);
        assert text.contains("schedules:") && text.contains("item199:");
        assert Files.readString(announcements.resolve("announcer.yml.backup")).contentEquals(source);
    }

    private static List<Path> files(Path folder) throws java.io.IOException {
        try (var files = Files.list(folder)) {
            return files.sorted().toList();
        }
    }
}
