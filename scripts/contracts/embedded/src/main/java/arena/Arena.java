package arena;

import org.bukkit.plugin.java.JavaPlugin;

public class Arena extends JavaPlugin {
    private RoundTitles titles;

    @Override
    public void onEnable() {
        titles = RoundTitles.start(this, getServer().getOnlinePlayers());
    }

    @Override
    public void onDisable() {
        if (titles != null) titles.close();
    }
}
