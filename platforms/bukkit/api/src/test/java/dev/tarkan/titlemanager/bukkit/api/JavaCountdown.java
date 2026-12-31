package dev.tarkan.titlemanager.bukkit.api;

import dev.tarkan.titlemanager.time.TitleManagerDuration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class JavaCountdown {
    static TitleManagerCountdown start(Plugin owner) {
        TitleManager api = TitleManagerServices.requireFor(owner);
        TitleManagerCountdown timer = api.getCountdowns().serverWide("double-xp", TitleManagerDuration.hours(2));
        timer.onMilestone(TitleManagerDuration.minutes(5), warning -> {
            if (!warning.getMissed()) owner.getLogger().info("Five minutes left");
        });
        timer.onComplete(event -> owner.getLogger().info("Double XP ended"));
        timer.start();
        return timer;
    }

    static TitleManagerCountdown personal(Plugin owner, Player player) {
        TitleManager api = TitleManagerServices.requireFor(owner);
        TitleManagerCountdown timer = api.getCountdowns().personal(player.getUniqueId(), "travel", TitleManagerDuration.ticks(40));
        timer.onCancel(event -> owner.getLogger().info("Travel cancelled for " + event.getPlayerUniqueId()));
        timer.start();
        return timer;
    }
}
