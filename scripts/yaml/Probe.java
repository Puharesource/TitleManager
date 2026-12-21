import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager;
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider;
import dev.tarkan.titlemanager.bukkit.configuration.OfflineValidationKt;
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
          title: 'Old'
          lines: [Bottom, Top]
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
        assert migrated.getContent().equals("Bottom\nTop");
        assert Files.readString(legacy.resolve("config.yml.legacy-backup")).equals(LEGACY);
        assert Files.readString(legacy.resolve("config.yml")).equals(LEGACY);

        Path folder = Files.createDirectory(root.resolve("defaults"));
        var defaults = new ConfigurationManager(RESOURCES, folder).getScoreboardConfiguration();
        assert defaults.getRows().size() == 10 && !defaults.getShowScores();
        Path file = folder.resolve("scoreboard.yml");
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
        for (int i = -10; i < 21; i++) {
            long start = System.nanoTime();
            var board = new ConfigurationManager(RESOURCES, folder).getScoreboardConfiguration();
            long loaded = System.nanoTime();
            var preview = OfflineValidationKt.convertSidebarOffline(folder, Map.of(), false);
            long converted = System.nanoTime();
            assert board.getTitle().equals("Stats");
            assert preview.getExitCode() == 0 : preview.getErrors();
            proposed = preview.getSidebarConversion().getProposed();
            assert proposed.contains("# Player stats");
            assert proposed.contains("title: 'Stats' # heading");
            if (i >= 0) System.out.println((loaded - start) + " " + (converted - loaded));
        }
        assert Files.readString(file).equals(BOARD);
        var applied = OfflineValidationKt.convertSidebarOffline(folder, Map.of(), true);
        assert applied.getExitCode() == 0 : applied.getErrors();
        assert Files.readString(file).equals(proposed);
        assert proposed.equals(applied.getSidebarConversion().getProposed());
        assert files(folder).equals(originalFiles) : "3.x backup policy changed";
        var after = new ConfigurationManager(RESOURCES, folder).getScoreboardConfiguration();
        assert after.getRows().stream().map(row -> row.getText()).toList().equals(List.of("Top", "", "Bottom"));
        assert !after.getShowScores() && after.getWorlds().get("arena").getShowScores();
        assert !after.getWorlds().get("shop").getEnabled();
    }

    private static List<Path> files(Path folder) throws java.io.IOException {
        try (var files = Files.list(folder)) {
            return files.sorted().toList();
        }
    }
}
