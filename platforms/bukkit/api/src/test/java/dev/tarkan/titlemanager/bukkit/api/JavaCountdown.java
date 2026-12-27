package dev.tarkan.titlemanager.bukkit.api;

import dev.tarkan.titlemanager.time.TitleManagerDuration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class JavaCountdown {
    static TitleManagerCountdown start(Plugin owner) {
        TitleManagerApi api = TitleManagerServices.require(owner);
        TitleManagerCountdown timer = api.createCountdown(owner, "double-xp", TitleManagerDuration.hours(2));
        timer.onMilestone(TitleManagerDuration.minutes(5), warning -> {
            if (!warning.getMissed()) owner.getLogger().info("Five minutes left");
        });
        timer.onComplete(event -> owner.getLogger().info("Double XP ended"));
        timer.start();
        return timer;
    }

    static TitleManagerCountdown personal(Plugin owner, Player player) {
        TitleManagerApi api = TitleManagerServices.require(owner);
        TitleManagerCountdown timer = api.createCountdown(owner, "travel", TitleManagerDuration.ticks(40), player.getUniqueId());
        timer.onCancel(event -> owner.getLogger().info("Travel cancelled for " + event.getPlayerUniqueId()));
        timer.start();
        return timer;
    }
}
