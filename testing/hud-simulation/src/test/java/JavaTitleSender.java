package dev.tarkan.titlemanager.simulation;

import dev.tarkan.titlemanager.bukkit.api.TitleManager;
import dev.tarkan.titlemanager.text.RichText;
import org.bukkit.entity.Player;

final class JavaTitleSender {
    static void send(TitleManager api, Player player) {
        var greeting = RichText.builder("Welcome ").color("gold").font("hud:heading").bold(true)
            .append(RichText.builder("Alice").color("green").bold(false).build())
            .append("!")
            .build();
        api.getTitles().show(player, greeting);
    }
}
