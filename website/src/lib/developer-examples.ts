import { exampleServer } from "./content"
import { languageSamples } from "./snippets"

export const descriptor = `name: LevelUp
version: 1.0.0
main: dev.example.levels.LevelUp
depend: [TitleManager]`

const imports = [
  "dev.tarkan.titlemanager.bukkit.api.TitleManagerApi",
  "dev.tarkan.titlemanager.bukkit.api.TitleManagerServices",
  "org.bukkit.event.EventHandler",
  "org.bukkit.event.Listener",
  "org.bukkit.event.player.PlayerLevelChangeEvent",
  "org.bukkit.plugin.java.JavaPlugin",
].map((path) => "import " + path)

const levelText = "&e&lLEVEL %{level}"
const progressText = "  &7/  &a%{xp-percentage}% XP"
export const message = levelText + progressText
const levelCall = `api.sendActionbar(player,
    "${levelText}" +
    "${progressText}"
)`
export const firstCall = languageSamples(levelCall + ";", levelCall)
export const listener = languageSamples(
  `package dev.example.levels;

${imports.join(";\n")};

public final class LevelUp extends JavaPlugin implements Listener {
    private TitleManagerApi api;

    @Override
    public void onEnable() {
        api = TitleManagerServices.require(this);
        getServer().getPluginManager().registerEvents(this, this);
    }

    @EventHandler
    public void onLevelChange(PlayerLevelChangeEvent event) {
        if (event.getNewLevel() <= event.getOldLevel()) return;

        var player = event.getPlayer();
        ${levelCall.replaceAll("\n", "\n        ")};
    }
}`,
  `package dev.example.levels

${imports.join("\n")}

class LevelUp : JavaPlugin(), Listener {
    private lateinit var api: TitleManagerApi

    override fun onEnable() {
        api = TitleManagerServices.require(this)
        server.pluginManager.registerEvents(this, this)
    }

    @EventHandler
    fun onLevelChange(event: PlayerLevelChangeEvent) {
        if (event.newLevel <= event.oldLevel) return

        val player = event.player
        ${levelCall.replaceAll("\n", "\n        ")}
    }
}`,
)

export const configurable = "&b&lLEVEL UP!  &f%{name} &7• &e%{level}"
export const fromConfig = languageSamples(
  `var text = getConfig().getString("level-message");
if (text != null) {
    api.sendActionbar(player, text);
}`,
  `config.getString("level-message")?.let { text ->
    api.sendActionbar(player, text)
}`,
)

export const title = "&6&lLevel %{level}"
export const subtitle = "&fNice work, &b%{name}&f!"
export const titleExample = languageSamples(
  `var timing = Timing.Companion
    .splitTimingsAndText("[200;2400;400]")
    .getFirst();

api.showTitle(player,
    "${title}",
    "${subtitle}",
    timing
);`,
  `api.showTitle(player,
    "${title}",
    "${subtitle}",
    Timing(200u, 2400u, 400u)
)`,
)

export const sidebar = {
  title: "&b&lPlayer stats",
  lines: ["&7XP  &a%{xp-percentage}%", "&7Level  &e%{level}", "&f%{name}"],
}
const rows = sidebar.lines.map((line) => '    "' + line + '"').join(",\n")
export const sidebarExample = languageSamples(
  `var lines = java.util.List.of(
${rows}
);
api.setSidebar(player, "${sidebar.title}", lines);`,
  `val lines = listOf(
${rows}
)
api.setSidebar(player, "${sidebar.title}", lines)`,
)

export const header = "&bWelcome, &f%{name}&b!"
export const footer = "&e" + exampleServer + "  &7•  &a%{online} online"
const listCall = (name: string) => `api.setPlayerListHeaderAndFooter(
    player,
    "${header.replace("%{name}", '" + ' + name + ' + "')}",
    "${footer}"
)`
export const playerListExample = languageSamples(
  listCall("player.getName()") + ";",
  listCall("player.name"),
)

export const cleanup = languageSamples(
  `var session = api.setPlayerListHeaderAndFooter(
    player, "&6Level up!", "&eLevel %{level}"
);

getServer().getScheduler().runTaskLater(
    this, session::close, 100L
);`,
  `val session = api.setPlayerListHeaderAndFooter(
    player, "&6Level up!", "&eLevel %{level}"
)

server.scheduler.runTaskLater(
    this, Runnable { session.close() }, 100L
)`,
)

export const optional = languageSamples(
  `if (getServer().getPluginManager()
        .isPluginEnabled("TitleManager")) {
    var api = TitleManagerServices.get(this);
    if (api != null) {
        api.sendActionbar(player, "&aLevel up!");
        return;
    }
}
player.sendMessage("Level up!");`,
  `val api = if (server.pluginManager
        .isPluginEnabled("TitleManager")) {
    TitleManagerServices.get(this)
} else null

if (api != null) {
    api.sendActionbar(player, "&aLevel up!")
} else {
    player.sendMessage("Level up!")
}`,
)

export const levelGoal = 40
export const bossExample = languageSamples(
  `var level = event.getNewLevel();
var goal = ${levelGoal};
var display = new BossBarDisplay(
    "Level " + level + " / " + goal,
    Math.min(100.0, 100.0 * level / goal),
    BossBarColor.BLUE,
    BossBarStyle.SEGMENTED_10
);
var bar = api.showBossBar(player, display);

getServer().getScheduler().runTaskLater(
    this, bar::close, 100L
);`,
  `val level = event.newLevel
val goal = ${levelGoal}
val display = BossBarDisplay(
    "Level $level / $goal",
    (100.0 * level / goal).coerceAtMost(100.0),
    BossBarColor.BLUE,
    BossBarStyle.SEGMENTED_10
)
val bar = api.showBossBar(player, display)

server.scheduler.runTaskLater(
    this, Runnable { bar.close() }, 100L
)`,
)

export const timedText = ["&a&lLevel up!", "&eLevel %{level}  &7•  &f%{name}"]
export const timedExample = languageSamples(
  `var session = api.sendActionbar(
    player, "${timedText[0]}",
    TitleManagerDuration.seconds(5)
);

getServer().getScheduler().runTaskLater(
    this,
    () -> session.setText("${timedText[1]}"),
    40L
);`,
  `val session = api.sendActionbar(
    player, "${timedText[0]}",
    TitleManagerDuration.seconds(5)
)

server.scheduler.runTaskLater(
    this,
    Runnable { session.text = "${timedText[1]}" },
    40L
)`,
)
