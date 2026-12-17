import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices;
import org.bukkit.plugin.java.JavaPlugin;

public final class RankLabels extends JavaPlugin {
    @Override
    public void onLoad() {
        TitleManagerServices.transformations(this).register(
            this, "prefix",
            args -> {
                if (args.size() != 1) {
                    throw new IllegalArgumentException("Expected one label.");
                }
            },
            (text, args) -> args.get(0) + text
        );
    }
}
