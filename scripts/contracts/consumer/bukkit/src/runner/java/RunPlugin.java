import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import org.bukkit.plugin.Plugin;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

public final class RunPlugin {
    public static void main(String[] args) throws Exception {
        var server = MockBukkit.mock();
        try {
            var installed = MockBukkit.loadJar(new File(args[0]));
            URL[] consumer = {new File(args[1]).toURI().toURL()};
            var provider = installed.getClass().getClassLoader();
            try (var loader = new URLClassLoader(consumer, provider)) {
                var entry = loader.loadClass("consumer.JavaPlugin");
                var service = loader.loadClass("dev.tarkan.titlemanager.bukkit.api.TitleManagerServices");
                if (entry.getClassLoader() != loader || service.getClassLoader() != provider) {
                    throw new AssertionError("Consumer must use the installed plugin's API classes");
                }
                entry.getMethod("check", ServerMock.class, Plugin.class).invoke(null, server, installed);
            }
        } finally {
            MockBukkit.unmock();
        }
    }
}
