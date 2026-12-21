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
            try (var loader = new URLClassLoader(consumer, installed.getClass().getClassLoader())) {
                loader.loadClass("consumer.JavaPlugin").getMethod("check", ServerMock.class, Plugin.class)
                    .invoke(null, server, installed);
            }
        } finally {
            MockBukkit.unmock();
        }
    }
}
