import catalogue from "../../vendor/commands.json" with { type: "json" }

type Action = {
  name: string
  args: string
  help: string
  examples: string[]
}
function action(name: string, args: string, help: string, examples: string[] = [""]): Action {
  return { name, args, help, examples }
}
type Command = {
  name: string
  summary: string
  notes: string[]
  related: [string, string]
  actions: Action[]
}
const targets =
  "To limit a broadcast, place one option before the message or ID, such as `-world=world_nether` or `-radius=32`. A radius needs a sender with a location. Invalid or conflicting targets cancel the broadcast."
const broadcast =
  "Players can also use `-world` for their current world. Console broadcasts with a radius now send nothing. Name a world to limit delivery. Omit targeting options to reach everyone."
const families: Command[] = [
  {
    name: "title",
    summary: "Send a Title and optional subtitle to a player or broadcast them to a group.",
    notes: [
      "Separate the lines with `<nl>`. Begin the message with `<nl>` to send just the subtitle. The separators `{nl}` and `%nl%` also work.",
      "Set `-fadein`, `-stay` and `-fadeout` in ticks before the player or message. At 20 TPS, `-stay=60` holds the Title for three seconds.",
      targets,
      broadcast,
    ],
    related: ["Welcome Titles", "/docs/getting-started/#example-welcome-delivery"],
    actions: [
      action(
        "send",
        "[options] <player> <text>",
        "Send one online player a Title. The second example sends a subtitle on its own.",
        ["Steve &aLevel up<nl>&fLevel 32", "-stay=60 Alex <nl>Checkpoint reached"],
      ),
      action(
        "broadcast",
        "[options] <text>",
        "Show the same Title to everyone in the selected audience. Omit targeting flags for the whole server.",
        ["-world=world -fadein=10 -stay=60 -fadeout=10 &6Race starts<nl>Meet at spawn"],
      ),
    ],
  },
  {
    name: "actionbar",
    summary:
      "Send a line above the hotbar, display a saved message or inspect the message a player sees.",
    notes: [
      "Use `-duration=5s` for a timed message. Choose `-expiration=clear` or `-expiration=fade`. Use `-persistent` on its own for a message that stays until replaced or cleared.",
      "Timed and persistent messages accept `-animationMode=loop` or `-animationMode=hold`. For a saved message use `-message=checkpoint` in place of literal text.",
      targets,
      broadcast,
    ],
    related: ["Define checkpoint in actionbar.yml", "/docs/actionbar/#example-actionbar-messages"],
    actions: [
      action(
        "send",
        "[options] <player> <text>",
        "Send a message to one player. Literal text accepts legacy color codes.",
        ["-duration=5s -expiration=fade Steve &aCheckpoint reached", "-message=checkpoint Alex"],
      ),
      action(
        "broadcast",
        "[options] <text>",
        "Send a line to the server or restrict it to a world or radius.",
        ["-world=world -duration=10s Race starts soon", "-message=checkpoint"],
      ),
      action(
        "show",
        "[options] <player> <id>",
        "Use the message name from actionbar.yml after the player name.",
        ["Steve checkpoint"],
      ),
      action("list", "", "List the available named messages from actionbar.yml."),
      action(
        "active",
        "<player>",
        "Check the current message, remaining time and background state.",
        ["Steve"],
      ),
      action(
        "clear",
        "<player>",
        "Clear the foreground message for one player so the background can appear again.",
        ["Steve"],
      ),
      action("clearall", "", "Clear foreground messages for all online players."),
    ],
  },
  {
    name: "bossbar",
    summary: "Show a named Boss bar, start a temporary bar or control an active broadcast.",
    notes: [
      "Choose a timed or controlled definition for `show` or `-bar`. With `schemaVersion: 1` in `config.yml`, these commands work even when automatic bars are off.",
      "For a new bar, set `-duration=30s` to expire it or `-id=raid` to control it by name. Customize it with `-color=red`, `-progress=75` or `-mandatory`.",
      targets,
    ],
    related: ["Define the raid bar", "/docs/boss-bar/#example-boss-bars-timed"],
    actions: [
      action("list", "", "List configured bars to find a bar ID."),
      action(
        "show",
        "[options] <player> <id>",
        "Activate a named bar for a single online player.",
        ["Steve raid"],
      ),
      action(
        "send",
        "[options] <player> [text]",
        "Create a personal bar or choose a saved bar with `-bar`. Use only one source.",
        ["-duration=30s -color=green Steve Double XP", "-bar=raid Alex"],
      ),
      action(
        "broadcast",
        "[options] [text]",
        "Start a named or custom bar. A broadcast without a world or radius includes players who join while it is active.",
        ["-bar=raid", "-id=goal -color=blue -progress=70 Community goal"],
      ),
      action(
        "active",
        "[player]",
        "Inspect the audience and remaining time of managed bars. Add a player to narrow the results.",
        ["", "Steve"],
      ),
      action(
        "hide",
        "<player> <id>",
        "Hide a current bar for just one player. Other viewers keep seeing it.",
        ["Steve raid"],
      ),
      action("remove", "<id>", "Stop an active broadcast by ID for all its viewers.", ["goal"]),
      action(
        "clear",
        "<player>",
        "Stop personal bars for this player and exclude them from current broadcasts. Configured persistent bars stay.",
        ["Steve"],
      ),
      action(
        "clearall",
        "",
        "Stop all managed temporary and controlled bars. Configured persistent bars stay.",
      ),
    ],
  },
  {
    name: "toggle",
    summary: "See your available display preferences and switch individual displays on or off.",
    notes: [
      "Run `/tm toggle` in game to see each available choice and its current state. Run a choice once to change it and again to reverse it. Your choices persist across visits.",
      "Fresh and upgraded servers allow these choices by default. An explicit permission denial hides the choice and also blocks its old shortcuts.",
      "Preferences apply when the server provides the display. They cannot start automatic displays in API-only mode or take over another plugin’s display.",
    ],
    related: ["Configure the Sidebar", "/docs/sidebar/#settings"],
    actions: [
      action("sidebar", "", "Show or hide your configured Sidebar."),
      action(
        "playerlist",
        "",
        "Show or hide the Player list header and footer. The player names stay visible.",
      ),
      action("welcome-title", "", "Turn the Welcome Title and subtitle on or off."),
      action(
        "welcome-actionbar",
        "",
        "Turn the Welcome Actionbar on or off. Both Actionbar choices use the same permission.",
      ),
      action(
        "background-actionbar",
        "",
        "Change the background line without clearing a persistent foreground message.",
      ),
      action(
        "bossbar",
        "",
        "Show or hide optional Boss bars on Minecraft 1.9 and later. Mandatory bars remain visible.",
      ),
    ],
  },
  {
    name: "announce",
    summary: "Preview and send named Announcements or control a running schedule.",
    notes: [
      "Use a message ID from `messages` for a delivery and a schedule name from `schedules` for rotation controls. The examples use the market message and news schedule in announcements.yml.",
      "Private previews work with automatic delivery disabled. Enable automatic delivery for schedule controls.",
      targets,
    ],
    related: [
      "Define the news schedule and its messages",
      "/docs/announcements/#example-announcements-rotation",
    ],
    actions: [
      action("list", "", "List named messages available for delivery."),
      action(
        "preview",
        "[-schedule=<schedule>] <id>",
        "Show a message only to yourself. For a schedule, use a unique entry ID or its position starting at `#1`.",
        ["market", "-schedule=news #1"],
      ),
      action("send", "<player> <id>", "Send one named message to an online player.", [
        "Alex market",
      ]),
      action(
        "broadcast",
        "[options] <id>",
        "Send a named message to all online players or a selected group.",
        ["-world=world market"],
      ),
      action(
        "schedules",
        "",
        "Show the next delivery time or paused or disabled state for each schedule.",
      ),
      action(
        "pause",
        "<schedule>",
        "Hold future deliveries and preserve the time left until the next one.",
        ["news"],
      ),
      action("resume", "<schedule>", "Continue a paused schedule from its remaining time.", [
        "news",
      ]),
      action(
        "next",
        "<schedule>",
        "Advance the rotation now and restart the interval for the next delivery.",
        ["news"],
      ),
      action(
        "reset",
        "<schedule>",
        "Reset the selection history and use the initial delay again.",
        ["news"],
      ),
      action(
        "cancel",
        "<schedule>",
        "Cancel the current delivery. Use pause to stop future deliveries.",
        ["news"],
      ),
    ],
  },
  {
    name: "countdown",
    summary: "Start, inspect and adjust shared or personal Countdowns.",
    notes: [
      "By default commands address a global timer. For a personal timer put `-player=Alex` before the ID. Use an online name or a UUID for an existing offline timer.",
      "A relative timer runs for a duration such as `5m` or `100t`. Keep adjustments on the same clock. A deadline timer ends at a fixed instant.",
    ],
    related: ["Global, personal and deadline timers", "/docs/countdown/#settings"],
    actions: [
      action(
        "list",
        "[-player=<name or UUID>]",
        "List the timer IDs available to the server or one player.",
        ["", "-player=Alex"],
      ),
      action(
        "start",
        "<id> [duration]",
        "Start a configured timer by name. Supplying a duration creates an ad hoc timer under a new ID.",
        ["event", "-player=Alex trial", "warmup 30s"],
      ),
      action("status", "<id>", "Read the current state and remaining time.", [
        "event",
        "-player=Alex trial",
      ]),
      action("pause", "<id>", "Freeze a running relative timer. Fixed deadlines cannot pause.", [
        "event",
      ]),
      action("resume", "<id>", "Continue a paused timer with the time it had left.", ["event"]),
      action("add", "<id> <duration>", "Extend an active relative timer by a positive duration.", [
        "event 30s",
      ]),
      action(
        "subtract",
        "<id> <duration>",
        "Shorten an active relative timer. Supply a positive amount.",
        ["event 10s"],
      ),
      action(
        "setdeadline",
        "<id> <timestamp>",
        "Change the end of an active deadline timer. Include an explicit offset or Z for UTC.",
        ["final 2030-07-12T19:30:00+02:00"],
      ),
      action(
        "cancel",
        "<id>",
        "Cancel the active timer and trigger its configured onCancel message.",
        ["event"],
      ),
      action("reset", "<id>", "Return the timer to idle without starting a new run.", ["event"]),
      action("restart", "<id>", "Reset the timer and immediately start another run.", ["event"]),
    ],
  },
  {
    name: "reload",
    summary: "Apply changes to TitleManager’s configuration files and animations.",
    notes: [
      "Run this after editing a file under `plugins/TitleManager/`. A successful reload reports the elapsed time. If validation fails, the previous configuration stays active.",
    ],
    related: ["Troubleshoot a reload error", "/docs/troubleshooting/"],
    actions: [
      action(
        "",
        "[-silent]",
        "Use `-silent` to suppress the start and success messages. Configuration errors are still reported.",
        ["", "-silent"],
      ),
    ],
  },
  {
    name: "diagnostics",
    summary:
      "Inspect the current runtime, display support, integrations and configuration warnings.",
    notes: [
      "For a missing value, look for the integration that supplies it. For a missing display, check the runtime capability and any warning that names the file or setting.",
    ],
    related: ["Diagnose missing displays", "/docs/troubleshooting/"],
    actions: [
      action(
        "",
        "",
        "Run in chat or the console. The report goes to the sender and leaves the active configuration unchanged.",
      ),
    ],
  },
  {
    name: "version",
    summary: "Check the installed TitleManager version.",
    notes: [
      "When an update is available, the command also reports the available version. Automatic update notices have a separate permission, `titlemanager.update.notify`.",
    ],
    related: ["Update checks in config.yml", "/docs/configuration/#example-config-runtime"],
    actions: [action("", "", "Read the version of the plugin currently running on the server.")],
  },
  {
    name: "animations",
    summary: "List the animations registered with TitleManager on this server.",
    notes: [
      "Use a name from the list inside an animation expression such as `${cycle:sunset}`. Each animation accepts its own arguments.",
    ],
    related: ["Look up animation arguments", "/reference/animations/"],
    actions: [
      action(
        "",
        "",
        "Read the number of registered animations and their names. After adding a file, reload TitleManager before checking the list.",
      ),
    ],
  },
]

// The plugin supplies all paths, permissions and sender restrictions. The site adds prose and examples.
export const commandPages = catalogue.map(({ name, actions }) => {
  const family = families.find((guide) => guide.name === name)
  if (!family) throw new Error("Missing command guide for " + name)
  const href = "/docs/commands/" + name + "/"
  const references = actions.map((definition) => {
    const command = ["/tm", name, definition.name].filter(Boolean).join(" ")
    const item = family.actions.find((guide) => guide.name === definition.name)
    if (!item) throw new Error("Missing command examples for " + command)
    const id = definition.name || "usage"
    return {
      ...item,
      ...definition,
      id,
      href: href + "#" + id,
      command,
      examples: item.examples.map((args) => [command, args].filter(Boolean).join(" ")),
    }
  })
  return { ...family, href, actions: references }
})
export const commandActions = commandPages.flatMap((page) => page.actions)
