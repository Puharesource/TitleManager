package arena;

import dev.tarkan.titlemanager.bukkit.titles.BukkitTitles;
import dev.tarkan.titlemanager.engine.text.RichText;
import dev.tarkan.titlemanager.minecraft.hud.title.Title;
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

@dev.tarkan.titlemanager.ExperimentalTitleManagerApi
public final class RoundTitles implements Listener, AutoCloseable {
    private static final Title READY = new Title(new RichText("Round ready"), null, 0, 60, 0);
    private final Plugin host;
    private final Map<Player, Session> active = new IdentityHashMap<>();

    private boolean closed;

    public static RoundTitles start(Plugin host, Iterable<? extends Player> participants) {
        var titles = new RoundTitles(host);
        try {
            host.getServer().getPluginManager().registerEvents(titles, host);
            participants.forEach(titles::show);
            return titles;
        } catch (RuntimeException | Error failure) {
            titles.close();
            throw failure;
        }
    }

    private RoundTitles(Plugin host) {
        this.host = host;
    }

    @EventHandler
    public void joined(PlayerJoinEvent event) {
        show(event.getPlayer());
    }

    @EventHandler
    public void left(PlayerQuitEvent event) {
        var session = active.get(event.getPlayer());
        if (session != null) session.end(false);
    }

    public void show(Player player) {
        if (closed) throw new IllegalStateException("Round Titles closed");
        var titles = new BukkitTitles(player);
        var support = titles.show(READY, player.getTicksLived());
        if (support.getLevel() != SupportLevel.FULL) {
            titles.close();
            throw new IllegalStateException(support.getReason());
        }
        var previous = active.get(player);
        if (previous != null) previous.end(false);
        var session = new Session(player, titles);
        active.put(player, session);
        try {
            session.expiry = host.getServer().getScheduler().runTaskLater(host, () -> session.end(true), 10);
        } catch (RuntimeException | Error failure) {
            session.end(true);
            throw failure;
        }
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        HandlerList.unregisterAll(this);
        for (var session : List.copyOf(active.values())) session.end(true);
    }

    private final class Session {
        private Player player;
        private final BukkitTitles titles;
        private BukkitTask expiry;

        Session(Player player, BukkitTitles titles) {
            this.player = player;
            this.titles = titles;
        }

        void end(boolean clear) {
            if (!active.remove(player, this)) return;
            player = null;
            if (expiry != null) expiry.cancel();
            try {
                if (clear) titles.clear();
            } finally {
                titles.close();
            }
        }
    }
}
