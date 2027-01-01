package dev.tarkan.titlemanager.simulation;

import dev.tarkan.titlemanager.bukkit.api.Sidebar;
import dev.tarkan.titlemanager.bukkit.api.Sidebars;
import dev.tarkan.titlemanager.bukkit.api.TitleManager;
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSession;
import org.bukkit.entity.Player;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;

final class SidebarExample {
    // Link the exact bottom-first overload on the owner-bound service.
    static TitleManagerSession legacyBinary(TitleManager api, Player player) throws Throwable {
        var signature = MethodType.methodType(TitleManagerSession.class, Player.class, String.class, List.class);
        var method = MethodHandles.publicLookup().findVirtual(Sidebars.class, "show", signature);
        return (TitleManagerSession) method.invokeExact(api.getSidebars(), player, "&bLegacy", List.of("Bottom", "Top"));
    }

    static TitleManagerSession show(TitleManager api, Player player) {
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
        return api.getSidebars().show(player, sidebar);
    }
}
