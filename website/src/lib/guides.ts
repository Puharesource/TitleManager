import { commandPages } from "./commands"
import tables from "../generated/reference.json"

export type Topic = { id: string; name: string; href: string; description: string; group?: string }

function chapter(
  label: string,
  url: string,
  icon: string,
  topics: [string, string, string, string, string?][],
) {
  const sections: Topic[] = topics.map(([id, name, slug, description, group]) => ({
    id,
    name,
    href: slug ? url + slug + "/" : url,
    description,
    group,
  }))
  return { label, url, icon, sections }
}

const server = chapter("Server admins", "/docs/", "server", [
  [
    "getting-started",
    "Getting Started",
    "getting-started",
    "Configure welcome.yml, set a firstJoin override and verify the messages for first and subsequent connections to a Minecraft server.",
  ],
  [
    "displays",
    "How displays work",
    "server",
    "Learn how TitleManager turns your YAML settings into Minecraft displays, chooses what players see and fills in live values.",
  ],
  [
    "guide-0",
    "Install and verify",
    "install",
    "Install TitleManager on your Minecraft server, check the plugin and set up a welcome for new and returning players.",
  ],
  [
    "configuration",
    "Configuration basics",
    "configuration",
    "Set a default Actionbar message, override it by world and apply TitleManager configuration changes with tm reload.",
  ],
  [
    "formatting",
    "Colors and formatting",
    "formatting",
    "Style Minecraft messages with MiniMessage, legacy color codes or mixed text. Compare working TitleManager examples.",
    "Writing messages",
  ],
  [
    "placeholders",
    "Placeholders",
    "placeholders",
    "Use built-in player and server values in actionbar.yml or add placeholders from other plugins with PlaceholderAPI.",
  ],
  [
    "formats",
    "Locales, numbers and dates",
    "formats",
    "Choose a locale, format Vault balances and server dates, and write timestamps for TitleManager Countdown deadlines.",
  ],
  [
    "placeholderapi",
    "PlaceholderAPI",
    "placeholderapi",
    "Install a PlaceholderAPI expansion, combine its values with TitleManager placeholders and set a fallback for missing values.",
  ],
  [
    "animations",
    "Animations",
    "animations",
    "Set the text, colors and step time of a built-in wave animation in actionbar.yml.",
  ],
  [
    "sidebar",
    "Sidebar",
    "sidebar",
    "Configure the Sidebar title, row labels and values in sidebar.yml. Check the row order and hide row numbers.",
    "Displays",
  ],
  [
    "actionbar",
    "Actionbar",
    "actionbar",
    "Show a message above the Minecraft hotbar and keep it up to date with placeholders in actionbar.yml.",
  ],
  [
    "boss-bar",
    "Boss bar",
    "boss-bar",
    "Configure a persistent or timed Minecraft boss bar in TitleManager. Preview its color, segments and progress.",
  ],
  [
    "player-list",
    "Player list",
    "player-list",
    "Set the Player list header and footer in player-list.yml. Use placeholders and override settings by world.",
  ],
  [
    "announcements",
    "Announcements",
    "announcements",
    "Schedule broadcasts in announcements.yml and preview a named TitleManager message before it goes live.",
  ],
  [
    "countdown",
    "Countdown",
    "countdown",
    "Set up shared or personal Minecraft countdowns, timed actionbar warnings and a final title.",
  ],
  [
    "showcase",
    "Use a Showcase design",
    "showcase",
    "Install a Showcase ZIP or merge individual settings and animation files into an existing TitleManager configuration.",
    "Server management",
  ],
  [
    "guide-1",
    "Migrate from 2.x",
    "migration",
    "Migrate TitleManager 2.x settings from config.yml to feature files. Check unsupported options and find the converted settings.",
  ],
  [
    "guide-8",
    "Troubleshooting",
    "troubleshooting",
    "Diagnose missing welcomes, animation names, colors and configuration errors on a TitleManager server.",
  ],
  [
    "commands",
    "Commands and permissions",
    "commands",
    "Look up TitleManager commands for server diagnostics, reloading settings, announcements and player displays.",
    "Commands",
  ],
  ...commandPages.map(({ name, summary }): [string, string, string, string] => [
    "command-" + name,
    "/tm " + name,
    "commands/" + name,
    "/tm " + name + " in TitleManager. " + summary,
  ]),
])
const developers = chapter("Developers", "/developers/", "code-xml", [
  [
    "getting-started",
    "Getting Started",
    "getting-started",
    "Connect a Java or Kotlin plugin to the TitleManager Bukkit API and send an Actionbar from an event listener.",
  ],
  [
    "bukkit-api",
    "Build setup",
    "",
    "Add the TitleManager Bukkit API to your plugin with Gradle Kotlin DSL, Gradle Groovy DSL or Maven.",
  ],
  [
    "connect",
    "Bukkit service",
    "bukkit-service",
    "Declare a plugin dependency and get the TitleManager Bukkit service when your Java or Kotlin plugin starts.",
  ],
  [
    "level-up",
    "Actionbar",
    "actionbar",
    "Register a Bukkit level change listener in Java or Kotlin and send an Actionbar only when the player gains a level.",
  ],
  [
    "messages",
    "Configurable messages",
    "messages",
    "Read an Actionbar message from config.yml and resolve player placeholders with the Bukkit API.",
    "Messages and displays",
  ],
  [
    "titles",
    "Titles and subtitles",
    "titles",
    "Use the TitleManager Bukkit API to send a title and subtitle together with custom timings in Java or Kotlin.",
  ],
  [
    "sidebar",
    "Sidebar",
    "sidebar",
    "Use setSidebar to show player stats, order rows and manage a Minecraft sidebar from your plugin.",
  ],
  [
    "player-list",
    "Player list",
    "player-list",
    "Set the player list header and footer for an individual viewer from a Bukkit plugin in Java or Kotlin.",
  ],
  [
    "boss-bar",
    "Boss bars",
    "boss-bar",
    "Set Boss bar progress for one player in Java or Kotlin. Set progress, choose segments and close it on the Bukkit scheduler.",
  ],
  [
    "timed-messages",
    "Timed messages",
    "timed-messages",
    "Choose server ticks or elapsed time for an Actionbar using TitleManagerDuration. Change the message without restarting its timer.",
    "Managing displays",
  ],
  [
    "sessions",
    "Session cleanup",
    "sessions",
    "End a temporary display with TitleManagerSession and clean up player sessions when your plugin stops.",
  ],
  [
    "api-only",
    "API-only mode",
    "api-only",
    "Use TitleManager as a Bukkit library. Set usingConfig to false in advanced.yml to disable automatic displays while keeping the API available.",
    "Integration",
  ],
  [
    "optional",
    "Optional integration",
    "optional",
    "Use softdepend and check the Bukkit service to support servers with or without TitleManager installed.",
  ],
  [
    "troubleshooting",
    "Troubleshooting",
    "troubleshooting",
    "Resolve TitleManager build dependencies, Bukkit service registration and player listener issues.",
  ],
  [
    "api-links",
    "API reference",
    "api",
    "Browse TitleManager Bukkit API methods, session types, Javadoc and Dokka documentation for the shared core.",
  ],
])
type ReferenceDetails = { note: string; guideUrl: string; guideName: string; sample?: string }
const details: Record<string, ReferenceDetails> = {
  "config.yml": {
    note: "Keep schemaVersion at 1 for the modern global format. A config.yml without that marker is a 2.x migration source.",
    guideUrl: "/docs/configuration/",
    guideName: "Choose global settings",
  },
  "placeholders.yml": {
    note: "Keep aliases, named formats and refresh intervals together. Set global date and number formats in config.yml.",
    guideUrl: "/docs/placeholders/",
    guideName: "Use placeholders in a display",
  },
  "advanced.yml": {
    note: "Set usingConfig to false to disable automatic displays and schedules while keeping the Bukkit API available. Set textFormat to minimessage for tags, legacy for ampersand codes or mixed for both.",
    guideUrl: "/docs/formatting/",
    guideName: "Choose a text format",
  },
  "player-list.yml": {
    note: "Set the header above the Player list and the footer below it. Use a world’s exact name under worlds to show a different message there.",
    guideUrl: "/docs/player-list/",
    guideName: "Configure the Player list header and footer",
    sample: "list",
  },
  "placeholder.yml": {
    note: "Give a placeholder a shorter name or change how its value appears. This file also controls the formatting of dates and numbers.",
    guideUrl: "/reference/placeholders/",
    guideName: "Browse available placeholders",
  },
  "welcome.yml": {
    note: "Choose what players see when they join or change worlds. Use firstJoin for new players. To rotate greetings, put them under variants and choose how to select one.",
    guideUrl: "/docs/getting-started/",
    guideName: "Set up a welcome for new and returning players",
    sample: "welcome",
  },
  "welcome-title.yml": {
    note: "Set the Title for servers that keep welcome messages in separate files. If welcome.yml has content, edit the Title there instead.",
    guideUrl: "/reference/welcome/",
    guideName: "Combined welcome settings",
    sample: "return",
  },
  "actionbar.yml": {
    note: "Set the background message above the hotbar. Named messages can replace it temporarily. A timed message can loop its animation or hold the last frame.",
    guideUrl: "/docs/actionbar/",
    guideName: "Show the current biome above the hotbar",
    sample: "hint",
  },
  "boss-bars.yml": {
    note: "Define each Boss bar by name under bars. Persistent bars appear automatically. Timed bars expire after a duration. Controlled bars stay until you stop them.",
    guideUrl: "/docs/boss-bar/",
    guideName: "Track a goal with a Boss bar",
    sample: "hunt",
  },
  "welcome-actionbar.yml": {
    note: "Set the greeting above the hotbar for servers with separate welcome files. If welcome.yml has content, edit the Actionbar there instead.",
    guideUrl: "/reference/welcome/",
    guideName: "Combined welcome settings",
    sample: "hint",
  },
  "sidebar.yml": {
    note: "List up to 15 Sidebar rows from top to bottom. Blank lines count as rows. A world can replace the whole list with its own layout.",
    guideUrl: "/docs/sidebar/",
    guideName: "Build a Sidebar with player stats",
    sample: "sidebar",
  },
  "gradients.yml": {
    note: "Name a set of colors to reuse in text and animations. Supply at least two colors. Choose OKLCH for more even changes in lightness or OKLCH Long to pass through more hues.",
    guideUrl: "/reference/animations/",
    guideName: "Look up animation syntax",
    sample: "animate",
  },
  "styles.yml": {
    note: "Give a group of colors and decorations a name. Use <style:accent>News</style> to apply the bundled accent.",
    guideUrl: "/docs/formatting/",
    guideName: "Reuse a named style",
  },
  "icons.yml": {
    note: "Name a sprite or player head and give it readable fallback text. Use <icon:diamond> to insert the bundled example.",
    guideUrl: "/docs/formatting/",
    guideName: "Show an icon beside a message",
  },
  "announcements.yml": {
    note: "Define reusable Announcements under messages. A schedule chooses which messages to send and how often. Several schedules can use the same message.",
    guideUrl: "/docs/announcements/",
    guideName: "Schedule an Announcement",
    sample: "announce",
  },
  "integrations.yml": {
    note: "Choose whether TitleManager checks for CombatLogX. Run /tm diagnostics to see the hook status.",
    guideUrl: "/docs/commands/",
    guideName: "Check integrations with diagnostics",
  },
  "countdowns.yml": {
    note: "Set a duration for a relative Countdown or a deadline for a fixed end time. Use global for a shared timer or player for a separate timer per player.",
    guideUrl: "/docs/countdown/",
    guideName: "Start a shared Countdown",
    sample: "countdown",
  },
  "Registered values": {
    note: "This table lists TitleManager placeholders. Names on the same row are interchangeable. PlaceholderAPI expansions supply additional values from other plugins.",
    guideUrl: "/docs/placeholders/",
    guideName: "Use player and server placeholders",
  },
  "Registered animations": {
    note: "Copy a built-in effect into a message, then change the words inside the braces. Effects that call a saved animation need a matching file in the animations folder.",
    guideUrl: "/docs/animations/",
    guideName: "Animate a message",
  },
  "Minecraft compatibility": {
    note: "A plus sign marks the first Minecraft version with a feature. Check the exceptions for older releases and the client or adapter requirements for specific effects.",
    guideUrl: "/docs/install/",
    guideName: "Install and verify TitleManager",
  },
}
export const referenceDetails = tables.map(({ title }) => {
  if (!details[title]) throw new Error("Missing reference description for " + title)
  return details[title]
})

const reference = chapter("Reference", "/reference/", "book-open", [
  [
    "settings",
    "Find a setting",
    "",
    "Look up TitleManager YAML settings, placeholders, animation syntax and Minecraft compatibility. See default values and in-game examples.",
  ],
  ...tables.map(({ title }, i): [string, string, string, string] => {
    const slug =
      title === "placeholders.yml"
        ? "placeholder-settings"
        : title.endsWith(".yml")
          ? title.slice(0, -4)
          : title === "Registered values"
            ? "placeholders"
            : title === "Registered animations"
              ? "animations"
              : "compatibility"
    return [
      "file-" + i,
      title,
      slug,
      title + " in TitleManager. " + referenceDetails[i].note.split(/(?<=\.) /, 1)[0],
    ]
  }),
])
export const referenceFiles = reference.sections.slice(1)
export const guides = [server, developers, reference]
