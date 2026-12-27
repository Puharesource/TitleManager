package dev.tarkan.titlemanager.simulation;

import dev.tarkan.titlemanager.bukkit.api.Announcement;
import dev.tarkan.titlemanager.bukkit.api.AnnouncementScheduleOptions;
import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi;
import dev.tarkan.titlemanager.selection.SelectionEntry;
import dev.tarkan.titlemanager.selection.SelectionStrategy;
import dev.tarkan.titlemanager.time.TitleManagerDuration;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

final class JavaAnnouncementCaller {
    static void register(TitleManagerApi api, Plugin owner) {
        var notices = api.announcements(owner);
        var common = new Announcement("Sale", "Today", "Ready", null, List.of("Common"));
        notices.register("offers", new AnnouncementScheduleOptions(
            TitleManagerDuration.ticks(4), List.of(
                new SelectionEntry<>("rare", Announcement.named("event")),
                new SelectionEntry<>("common", common, 1000)
            ), TitleManagerDuration.ticks(0), SelectionStrategy.WEIGHTED, true, 42L));
    }

    static void invite(TitleManagerApi api, Plugin owner, Player player) {
        var notices = api.announcements(owner);
        notices.send(player, "event").cancel();
        notices.send(List.of(player), new Announcement("Party", null, null, null, List.of("Invite")));
    }
}
