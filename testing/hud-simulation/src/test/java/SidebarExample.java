package dev.tarkan.titlemanager.simulation;

import dev.tarkan.titlemanager.bukkit.api.Sidebar;
import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi;
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSession;
import org.bukkit.entity.Player;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;

final class SidebarExample {
    // Link the exact descriptor used by plugins compiled before structured Sidebars.
    static TitleManagerSession legacyBinary(TitleManagerApi api, Player player) throws Throwable {
        var signature = MethodType.methodType(TitleManagerSession.class, Player.class, String.class, List.class);
        var method = MethodHandles.publicLookup().findVirtual(TitleManagerApi.class, "setSidebar", signature);
        return (TitleManagerSession) method.invokeExact(api, player, "&bLegacy", List.of("Bottom", "Top"));
    }

    static TitleManagerSession show(TitleManagerApi api, Player player) {
        var sidebar = Sidebar.builder()
            .title("&bStats")
            .showScores(true)
            .scoreStyle("&8")
            .row(Sidebar.rowBuilder().text("First").scoreStyle("&6&l").build())
            .row("Second")
            .row(Sidebar.rowBuilder().text("Caption").showScore(false).build())
            .row("Empty", "")
            .row(Sidebar.rowBuilder().value("&b%{name}").fallback("Player %{name}").build())
            .build();
        return api.setSidebar(player, sidebar);
    }
}
