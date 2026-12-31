import arena.Arena;
import java.io.File;
import org.bukkit.plugin.Plugin;
import org.mockbukkit.mockbukkit.MockBukkit;

public final class CheckCoexistence {
    public static void main(String[] args) throws Exception {
        var server = MockBukkit.mock();
        try {
            var installed = MockBukkit.loadJar(new File(args[0]));
            server.getPluginManager().enablePlugin(installed);
            var registry = server.getServicesManager();
            // Only the installed JAR supplies the API. Arena has no service dependency.
            var services = installed.getClass().getClassLoader()
                .loadClass("dev.tarkan.titlemanager.bukkit.api.TitleManagerServices");
            var requireFor = services.getMethod("requireFor", Plugin.class);
            var guide = MockBukkit.createMockPlugin("Guide");
            var manager = requireFor.invoke(null, guide);
            assert manager != null;
            var arena = MockBukkit.load(Arena.class);
            assert registry.getRegistrations(arena).isEmpty();
            assert requireFor.invoke(null, guide) == manager;
            var player = server.addPlayer("Alex");
            assert "Round ready".equals(player.nextTitle());
            server.getPluginManager().disablePlugin(arena);
            assert "".equals(player.nextTitle());
            assert requireFor.invoke(null, guide) == manager;
            server.getPluginManager().disablePlugin(installed);
            assert services.getMethod("findFor", Plugin.class).invoke(null, guide) == null;
        } finally {
            MockBukkit.unmock();
        }
    }
}
