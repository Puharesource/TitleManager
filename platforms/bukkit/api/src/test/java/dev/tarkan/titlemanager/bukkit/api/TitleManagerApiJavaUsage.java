package dev.tarkan.titlemanager.bukkit.api;

import dev.tarkan.titlemanager.time.TitleManagerDuration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class TitleManagerApiJavaUsage {
    private TitleManagerApiJavaUsage() {
    }

    static void useService(Plugin plugin, Player player) {
        TitleManagerApi api = TitleManagerServices.require(plugin);

        try (TitleManagerSession session = api.sendActionbar(player, "Hello from Java")) {
            if (session.getType() != TitleManagerSessionType.ACTIONBAR) {
                throw new IllegalStateException("Unexpected session type");
            }
            if (session.isClosed()) {
                throw new IllegalStateException("New session should be open");
            }
        }

        ActionbarSession timed = api.sendActionbar(player, "Hello", TitleManagerDuration.seconds(5));
        timed.setText("Goodbye");
        ActionbarSession named = api.showActionbar(player, "reward");
        try (ActionbarSuspension suspension = api.suspendActionbar(plugin, player)) {
            ActionbarSession notice = api.showPersistentActionbar(player, "Maintenance");
            notice.setText("Maintenance ends soon");
            named.close();
            timed.close();
        }
        api.clearActionbar(player);
    }
}
