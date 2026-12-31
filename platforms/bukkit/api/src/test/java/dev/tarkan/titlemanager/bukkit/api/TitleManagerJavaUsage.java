package dev.tarkan.titlemanager.bukkit.api;

import dev.tarkan.titlemanager.time.TitleManagerDuration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class TitleManagerJavaUsage {
    private TitleManagerJavaUsage() {
    }

    static void useService(Plugin plugin, Player player) {
        TitleManager api = TitleManagerServices.requireFor(plugin);

        try (TitleManagerSession session = api.getActionbars().send(player, "Hello from Java")) {
            if (session.getType() != TitleManagerSessionType.ACTIONBAR) {
                throw new IllegalStateException("Unexpected session type");
            }
            if (session.isClosed()) {
                throw new IllegalStateException("New session should be open");
            }
        }

        ActionbarSession timed = api.getActionbars().send(player, "Hello", TitleManagerDuration.seconds(5));
        timed.setText("Goodbye");
        ActionbarSession named = api.getActionbars().show(player, "reward");
        try (ActionbarSuspension suspension = api.getActionbars().suspendFor(player)) {
            ActionbarSession notice = api.getActionbars().showPersistent(player, "Maintenance");
            notice.setText("Maintenance ends soon");
            named.close();
            timed.close();
            notice.close();
        }
    }
}
