package dev.tarkan.titlemanager.simulation;

import dev.tarkan.titlemanager.bukkit.api.BossBarColor;
import dev.tarkan.titlemanager.bukkit.api.BossBarHandle;
import dev.tarkan.titlemanager.bukkit.api.BossBarOptions;
import dev.tarkan.titlemanager.bukkit.api.TitleManager;
import dev.tarkan.titlemanager.time.TitleManagerDuration;
import org.bukkit.entity.Player;

public final class JavaBossBarCaller {
    public static BossBarHandle[] start(TitleManager api, Player player) {
        var group = api.getBossBars().broadcast(java.util.List.of(player), "progress", new BossBarOptions("Group"));
        var personal = api.getBossBars().show(player, "progress");
        personal.setColor(BossBarColor.YELLOW);
        return new BossBarHandle[] {group, personal};
    }

    public static BossBarHandle offer(TitleManager api, Player player) {
        var event = api.getBossBars().broadcast("progress");
        var offer = api.getBossBars().show(player, "progress",
            new BossBarOptions("Coupon", TitleManagerDuration.seconds(1)));
        if (!event.isActive() || event.isVisible(player)) throw new AssertionError();
        event.setText("Sale");
        event.setColor(BossBarColor.GREEN);
        event.setProgress(25.0);
        offer.close();
        return event;
    }
}
