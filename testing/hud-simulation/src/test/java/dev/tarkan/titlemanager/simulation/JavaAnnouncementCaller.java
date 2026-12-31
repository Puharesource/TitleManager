package dev.tarkan.titlemanager.simulation;

import dev.tarkan.titlemanager.bukkit.api.Announcement;
import dev.tarkan.titlemanager.bukkit.api.AnnouncementScheduleOptions;
import dev.tarkan.titlemanager.bukkit.api.TitleManager;
import dev.tarkan.titlemanager.selection.SelectionEntry;
import dev.tarkan.titlemanager.selection.SelectionStrategy;
import dev.tarkan.titlemanager.time.TitleManagerDuration;
import java.util.List;
import org.bukkit.entity.Player;

final class JavaAnnouncementCaller {
    static void register(TitleManager api) {
        var notices = api.getAnnouncements();
        var common = new Announcement("Sale", "Today", "Ready", null, List.of("Common"));
        notices.register("offers", new AnnouncementScheduleOptions(
            TitleManagerDuration.ticks(4), List.of(
                new SelectionEntry<>("rare", Announcement.named("event")),
                new SelectionEntry<>("common", common, 1000)
            ), TitleManagerDuration.ticks(0), SelectionStrategy.WEIGHTED, true, 42L));
    }

    static void invite(TitleManager api, Player player) {
        var notices = api.getAnnouncements();
        notices.send(player, "event").cancel();
        notices.send(List.of(player), new Announcement("Party", null, null, null, List.of("Invite")));
    }
}
