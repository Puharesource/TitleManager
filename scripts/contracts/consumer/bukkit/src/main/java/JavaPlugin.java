package consumer;

import dev.tarkan.titlemanager.bukkit.api.Announcement;
import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay;
import dev.tarkan.titlemanager.bukkit.api.BossBarOptions;
import dev.tarkan.titlemanager.bukkit.api.HudText;
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices;
import dev.tarkan.titlemanager.bukkit.titles.BukkitTitles;
import dev.tarkan.titlemanager.engine.placeholder.AnimationCall;
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar;
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition;
import dev.tarkan.titlemanager.minecraft.hud.title.Title;
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel;
import dev.tarkan.titlemanager.text.RichText;
import dev.tarkan.titlemanager.time.TitleManagerDuration;
import org.bukkit.plugin.Plugin;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

public final class JavaPlugin {
    public static void check(ServerMock server, Plugin installed) {
        RichText text = HudText.parse("<bold>Java</bold>");
        if (!"Java".equals(text.runs().getFirst().getText())) {
            throw new AssertionError(text);
        }
        var call = MinecraftGrammar.QUALIFIED.parse("${fx::wave:Hi}").getFirst();
        if (!new AnimationCall("fx:wave", "Hi").equals(call)) {
            throw new AssertionError(call);
        }
        KotlinPluginKt.checkExpressions();
        KotlinPluginKt.checkIcon();
        KotlinPluginKt.checkGradient();
        var recipient = server.addPlayer("Alex");
        try (var titles = new BukkitTitles(recipient)) {
            var message = new Title(new dev.tarkan.titlemanager.engine.text.RichText("Java"));
            if (titles.show(message, 0).getLevel() != SupportLevel.FULL || !"Java".equals(recipient.nextTitle())) {
                throw new AssertionError("Java Title was not delivered");
            }
        }
        KotlinPluginKt.checkTitle(recipient);

        var owner = MockBukkit.createMockPlugin("Arena");
        if (TitleManagerServices.findFor(owner) != null) {
            throw new AssertionError("Unexpected provider before installation");
        }
        try {
            TitleManagerServices.requireFor(owner);
            throw new AssertionError("Required lookup accepted a missing provider");
        } catch (IllegalStateException expected) {
            // The installed plugin has not been enabled yet.
        }
        server.getPluginManager().enablePlugin(installed);
        var manager = TitleManagerServices.requireFor(owner);
        // Joining after enable loads the optional Boss bar preference before the first request.
        var player = server.addPlayer("Sam");
        try (var timer = manager.getCountdowns().serverWide("round", TitleManagerDuration.ticks(20))) {
            var seconds = new java.util.ArrayList<Long>();
            timer.start();
            var bar = manager.getBossBars().broadcast("gate", new BossBarOptions("Gate {seconds}"), timer);
            if (!bar.isVisible(player)) {
                throw new AssertionError("Missing linked Java Boss bar");
            }
            timer.observeSeconds(reading -> seconds.add(reading.getRemaining().getQuantity()));
            server.getScheduler().performTicks(20);
            if (bar.isActive()) {
                throw new AssertionError("Java Boss bar survived completion");
            }
            if (!seconds.equals(java.util.List.of(20L, 0L))) {
                throw new AssertionError(seconds);
            }
        }
        var welcome = new Announcement(null, null, null, null, java.util.List.of("Welcome"));
        try (var activation = manager.getAnnouncements().send(player, welcome)) {
            if (!"Welcome".equals(player.nextMessage())) {
                throw new AssertionError("Missing Java Announcement");
            }
        }
        KotlinAnnouncementsKt.checkAnnouncements(manager, player);
        var sidebar = SidebarDefinition.legacyBuilder().heading("Shop").row("Coins").build();
        try (var board = manager.getSidebars().show(player, sidebar)) {
            if (board.getSupport().getLevel() != SupportLevel.FULL || player.getScoreboard().getObjectives().isEmpty()) {
                throw new AssertionError("Java Sidebar was not delivered");
            }
            board.update(SidebarDefinition.builder().heading("Exit").build());
        }
        var guest = server.addPlayer("Steve");
        var guide = MockBukkit.createMockPlugin("Guide");
        var first = TitleManagerServices.requireFor(guide);
        var greeting = first.getTitles().show(guest, "Welcome", "Guide");
        var literal = first.getTitles().show(guest, HudText.parse("Ready"));
        if (!greeting.isClosed()) {
            throw new AssertionError("Literal Title did not replace both lines");
        }
        var previous = java.util.List.of(
            literal,
            first.getPlayerLists().show(guest, "Guide", ""),
            first.getActionbars().send(guest, "Travel"),
            first.getSidebars().show(guest, "Map", java.util.List.of("Bottom", "Top"))
        );
        var guideBar = first.getBossBars().show(guest, new BossBarDisplay("Guide"));
        KotlinOwnershipKt.checkReplacement(guest, guide, manager, previous, guideBar);
        var message = new Title(new dev.tarkan.titlemanager.engine.text.RichText("Arena"));
        try (var session = manager.getTitles().show(player, message)) {
            if (!"Arena".equals(player.nextTitle())) {
                throw new AssertionError("No installed Java Title");
            }
            KotlinPluginKt.checkInstalled(owner, player, manager);
        }
        var list = manager.getPlayerLists().show(player, "Lobby", "");
        if (!server.dispatchCommand(server.getConsoleSender(), "tm reload")
                || TitleManagerServices.findFor(owner) != manager || list.isClosed()) {
            throw new AssertionError("Reload disrupted the installed service or its Player list");
        }
        KotlinPlayerListsKt.checkPlayerLists(manager, player);
        if (!list.isClosed()) {
            throw new AssertionError("Replaced Java Player list is still open");
        }
        var quest = manager.getActionbars().send(player, "Quest");
        KotlinActionbarsKt.checkActionbars(manager, player);
        if (!quest.isClosed()) {
            throw new AssertionError("Replaced Java Actionbar is still open");
        }
        if (player.nextTitle() != null) {
            throw new AssertionError("Replaced Java Title cleared its successor");
        }
        var active = manager.getActionbars().showPersistent(player, "Overtime");
        server.getPluginManager().disablePlugin(owner);
        if (!active.isClosed()) {
            throw new AssertionError("Disabling the caller left a live Actionbar");
        }
        var observer = MockBukkit.createMockPlugin("Observer");
        TitleManagerServices.requireFor(observer);
        server.getPluginManager().disablePlugin(installed);
        if (TitleManagerServices.findFor(observer) != null) {
            throw new AssertionError("Disabled TitleManager still offered services");
        }
    }
}
