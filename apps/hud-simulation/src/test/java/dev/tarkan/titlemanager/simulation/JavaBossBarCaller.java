package dev.tarkan.titlemanager.simulation;

import dev.tarkan.titlemanager.bukkit.api.BossBarColor;
import dev.tarkan.titlemanager.bukkit.api.BossBarHandle;
import dev.tarkan.titlemanager.bukkit.api.BossBarOptions;
import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi;
import dev.tarkan.titlemanager.time.TitleManagerDuration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class JavaBossBarCaller {
    public static BossBarHandle[] start(TitleManagerApi api, Plugin owner, Player player) {
        var group = api.broadcastBossBar(owner, java.util.List.of(player), "progress", new BossBarOptions("Group"));
        var personal = api.showBossBar(owner, player, "progress");
        personal.setColor(BossBarColor.YELLOW);
        return new BossBarHandle[] {group, personal};
    }

    public static BossBarHandle offer(TitleManagerApi api, Plugin owner, Player player) {
        var event = api.broadcastBossBar(owner, "progress");
        var offer = api.showBossBar(owner, player, "progress",
            new BossBarOptions("Coupon", TitleManagerDuration.seconds(1)));
        if (!event.isActive() || event.isVisible(player)) throw new AssertionError();
        event.setText("Sale");
        event.setColor(BossBarColor.GREEN);
        event.setProgress(25.0);
        offer.close();
        return event;
    }
}
