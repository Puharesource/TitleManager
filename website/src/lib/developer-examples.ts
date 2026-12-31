import { exampleServer } from "./content"
import { languageSamples } from "./snippets"

export const descriptor = `name: LevelUp
version: 1.0.0
main: dev.example.levels.LevelUp
depend: [TitleManager]`

const imports = [
  "dev.tarkan.titlemanager.bukkit.api.TitleManager",
  "dev.tarkan.titlemanager.bukkit.api.TitleManagerServices",
  "org.bukkit.event.EventHandler",
  "org.bukkit.event.Listener",
  "org.bukkit.event.player.PlayerLevelChangeEvent",
  "org.bukkit.plugin.java.JavaPlugin",
].map((path) => "import " + path)

const levelText = "&e&lLEVEL %{level}"
const progressText = "  &7/  &a%{xp-percentage}% XP"
export const message = levelText + progressText
const levelCall = (actionbars: string) => `api.${actionbars}.send(player,
    "${levelText}" +
    "${progressText}"
)`
export const firstCall = languageSamples(
  levelCall("getActionbars()") + ";",
  levelCall("actionbars"),
)
export const listener = languageSamples(
  `package dev.example.levels;

${imports.join(";\n")};

public final class LevelUp extends JavaPlugin implements Listener {
    private TitleManager api;

    @Override
    public void onEnable() {
        api = TitleManagerServices.requireFor(this);
        getServer().getPluginManager().registerEvents(this, this);
    }

    @EventHandler
    public void onLevelChange(PlayerLevelChangeEvent event) {
        if (event.getNewLevel() <= event.getOldLevel()) return;

        var player = event.getPlayer();
        ${levelCall("getActionbars()").replaceAll("\n", "\n        ")};
    }
}`,
  `package dev.example.levels

${imports.join("\n")}

class LevelUp : JavaPlugin(), Listener {
    private lateinit var api: TitleManager

    override fun onEnable() {
        api = TitleManagerServices.requireFor(this)
        server.pluginManager.registerEvents(this, this)
    }

    @EventHandler
    fun onLevelChange(event: PlayerLevelChangeEvent) {
        if (event.newLevel <= event.oldLevel) return

        val player = event.player
        ${levelCall("actionbars").replaceAll("\n", "\n        ")}
    }
}`,
)

export const configurable = "&b&lLEVEL UP!  &f%{name} &7• &e%{level}"
export const fromConfig = languageSamples(
  `var text = getConfig().getString("level-message");
if (text != null) {
    api.getActionbars().send(player, text);
}`,
  `config.getString("level-message")?.let { text ->
    api.actionbars.send(player, text)
}`,
)

export const title = "&6&lLevel %{level}"
export const subtitle = "&fNice work, &b%{name}&f!"
export const titleExample = languageSamples(
  `var timing = Timing.Companion
    .splitTimingsAndText("[200;2400;400]")
    .getFirst();

api.getTitles().show(player,
    "${title}",
    "${subtitle}",
    timing
);`,
  `api.titles.show(player,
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
api.getSidebars().show(player, "${sidebar.title}", lines);`,
  `val lines = listOf(
${rows}
)
api.sidebars.show(player, "${sidebar.title}", lines)`,
)

export const header = "&bWelcome, &f%{name}&b!"
export const footer = "&e" + exampleServer + "  &7•  &a%{online} online"
const listCall = (lists: string, name: string) => `api.${lists}.show(
    player,
    "${header.replace("%{name}", '" + ' + name + ' + "')}",
    "${footer}"
)`
export const playerListExample = languageSamples(
  listCall("getPlayerLists()", "player.getName()") + ";",
  listCall("playerLists", "player.name"),
)

export const cleanup = languageSamples(
  `var session = api.getPlayerLists().show(
    player, "&6Level up!", "&eLevel %{level}"
);

api.after(100L, session::close);`,
  `val session = api.playerLists.show(
    player, "&6Level up!", "&eLevel %{level}"
)

api.after(100L) { session.close() }`,
)

export const optional = languageSamples(
  `if (getServer().getPluginManager()
        .isPluginEnabled("TitleManager")) {
    var api = TitleManagerServices.findFor(this);
    if (api != null) {
        api.getActionbars().send(player, "&aLevel up!");
        return;
    }
}
player.sendMessage("Level up!");`,
  `val api = if (server.pluginManager
        .isPluginEnabled("TitleManager")) {
    TitleManagerServices.findFor(this)
} else null

if (api != null) {
    api.actionbars.send(player, "&aLevel up!")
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
var bar = api.getBossBars().show(player, display);

api.after(100L, bar::close);`,
  `val level = event.newLevel
val goal = ${levelGoal}
val display = bossBarDisplay(
    "Level $level / $goal",
    (100.0 * level / goal).coerceAtMost(100.0),
    BossBarColor.BLUE,
    BossBarStyle.SEGMENTED_10
)
val bar = api.bossBars.show(player, display)

api.after(100L) { bar.close() }`,
)

export const timedText = ["&a&lLevel up!", "&eLevel %{level}  &7•  &f%{name}"]
export const timedExample = languageSamples(
  `var session = api.getActionbars().send(
    player, "${timedText[0]}",
    TitleManagerDuration.seconds(5)
);

api.after(40L, () -> session.setText("${timedText[1]}"));`,
  `val session = api.actionbars.send(
    player, "${timedText[0]}",
    TitleManagerDuration.seconds(5)
)

api.after(40L) { session.text = "${timedText[1]}" }`,
)
