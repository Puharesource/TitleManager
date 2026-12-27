package dev.tarkan.titlemanager.simulation;

import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi;
import dev.tarkan.titlemanager.text.RichText;
import org.bukkit.entity.Player;

final class JavaTitleSender {
    static void send(TitleManagerApi api, Player player) {
        var greeting = RichText.builder("Welcome ").color("gold").font("hud:heading").bold(true)
            .append(RichText.builder("Alice").color("green").bold(false).build())
            .append("!")
            .build();
        api.showTitle(player, greeting);
    }
}
