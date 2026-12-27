import arena.Arena;
import java.io.File;
import org.mockbukkit.mockbukkit.MockBukkit;

public final class CheckCoexistence {
    public static void main(String[] args) {
        var server = MockBukkit.mock();
        try {
            var installed = MockBukkit.loadJar(new File(args[0]));
            server.getPluginManager().enablePlugin(installed);
            var registry = server.getServicesManager();
            var api = registry.getKnownServices().stream()
                .filter(key -> key.getName().equals("dev.tarkan.titlemanager.bukkit.api.TitleManagerApi"))
                .findFirst().orElseThrow();
            var provider = registry.load(api);
            assert provider != null && registry.getRegistration(api).getPlugin() == installed;
            var arena = MockBukkit.load(Arena.class);
            assert registry.getRegistrations(arena).isEmpty();
            assert registry.load(api) == provider;
            server.getPluginManager().disablePlugin(arena);
            assert registry.load(api) == provider;
        } finally {
            MockBukkit.unmock();
        }
    }
}
