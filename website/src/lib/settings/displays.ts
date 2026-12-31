import {
  example,
  textFormat,
  updateInterval,
  updateIntervalMilliseconds,
  type Settings,
} from "./shared"

function legacyInterval(worlds = true) {
  return example(
    "legacy-interval",
    "Existing millisecond intervals",
    "Keep the old spelling or replace 500 with updateInterval: 500ms. Use one spelling per layout.",
    {
      updateIntervalMilliseconds: 500,
      ...(worlds ? { worlds: { lobby: { updateIntervalMilliseconds: 250 } } } : {}),
    },
  )
}

const effects = { darkenSky: true, playMusic: false, fog: true }
const countdownGuide = {
  file: "countdowns.yml",
  href: "/docs/countdown/#example-countdowns-warnings",
  label: "Configure the event Countdown",
}
const tracking = { countdown: "event", follow: true }
const ratio = { current: "%{online}", max: "%{max}", transition: "300ms" }
const boss: Settings = {
  guide: "boss-bar",
  descriptions: {
    textFormat,
    updateInterval,
    updateIntervalMilliseconds,
    enabled:
      "Start persistent bars and follow Countdowns automatically. With schemaVersion 1 in config.yml, commands, integrations, Welcomes and Announcements can still request bars when this is off. Older installations require this switch for named bars.",
    maxVisibleBars:
      "Limit the bars shown to each player. Mandatory bars reserve slots first and can exceed this limit.",
    bars: "Give each bar a name without spaces. Use that name to refer to it in commands or other files.",
    "bars.*.enabled": "Turn this bar on or off without changing the others.",
    "bars.*.type":
      "Persistent bars appear automatically. Timed bars run for a duration after activation. Controlled bars stay active until stopped.",
    "bars.*.duration":
      "Set a positive lifetime for a timed bar. Omit it for persistent and controlled bars.",
    "bars.*.order": "Lower numbers appear first. Ties follow file order.",
    "bars.*.mandatory": "Keep this bar visible even when the player hides optional bars.",
    "bars.*.text":
      "Set the line above the bar. Placeholders can show a different value for each player.",
    "bars.*.color": "Choose pink, blue, red, green, yellow, purple or white.",
    "bars.*.style":
      "Use solid for a continuous bar or segmented-6, segmented-10, segmented-12 or segmented-20 for divisions.",
    "bars.*.progress":
      "Use a percentage, a pair of numbers or a Countdown. Choose one source for each bar.",
    "bars.*.progress.value":
      "Set a value from 0 to 100 or a numeric placeholder. Timed bars also accept remaining to drain or elapsed to fill.",
    "bars.*.progress.current":
      "Supply the numerator as a number or a placeholder with no percent sign.",
    "bars.*.progress.max":
      "Set the positive value that fills the bar. With 30 players out of 60 the bar is half full.",
    "bars.*.progress.countdown": "Name a timer in countdowns.yml to use its remaining percentage.",
    "bars.*.progress.follow":
      "On a controlled bar, show it when the Countdown starts, freeze it on pause and hide it when the timer ends or resets.",
    "bars.*.progress.inverted":
      "Reverse the fill. For a Countdown, true shows elapsed time instead of time left.",
    "bars.*.progress.transition":
      "Smooth changes over this duration. Omit it to snap to each new value.",
    "bars.*.effects": "Apply these effects while the player can see the bar.",
    "bars.*.effects.darkenSky": "Dim the sky for viewers of this bar.",
    "bars.*.effects.playMusic": "Request the Ender Dragon music from the client.",
    "bars.*.effects.fog": "Apply boss fog to the viewer’s surroundings.",
    "bars.*.worlds":
      "Override this bar by exact world name. Omitted fields inherit from the bar. A new progress block replaces the previous source.",
  },
  examples: [
    example(
      "visibility",
      "Visibility and order",
      "With one slot available, the mandatory event bar takes it. Raise the limit to two to see both bars in order.",
      {
        enabled: true,
        textFormat: "minimessage",
        updateInterval: "250ms",
        maxVisibleBars: 1,
        bars: {
          level: { enabled: true, type: "persistent", order: 20, text: "Level %{level}" },
          event: { order: 10, mandatory: true, text: "<gold>Double XP</gold>" },
        },
      },
    ),
    example(
      "style",
      "Color and segments",
      "Show each player’s progress toward the next level. Replace %{xp-percentage} with 70 to fill exactly seven segments.",
      {
        enabled: true,
        bars: {
          level: {
            text: "Level %{level}",
            color: "green",
            style: "segmented-10",
            progress: "%{xp-percentage}",
          },
        },
      },
    ),
    example(
      "capacity",
      "Live player count",
      "Divide the online count by the server capacity. The bar eases into its new position as players join or leave.",
      {
        enabled: true,
        bars: { capacity: { text: "Online %{online}/%{max}", progress: ratio } },
      },
    ),
    example(
      "timed",
      "Timed bars and effects",
      "Activate the raid bar to start a two-minute warning. The bar drains as the warning expires and the fog clears when the bar disappears.",
      {
        enabled: true,
        bars: {
          raid: {
            type: "timed",
            duration: "2m",
            text: "Raid in progress",
            color: "red",
            progress: { value: "remaining" },
            effects,
          },
        },
      },
    ),
    example(
      "countdown",
      "Follow a Countdown",
      "Define event in countdowns.yml and run `/tm cd start event`. The bar fills as the timer runs.",
      {
        enabled: true,
        bars: {
          event: {
            type: "controlled",
            text: "Starts in %{countdown:event}",
            progress: { ...tracking, inverted: true },
          },
        },
      },
      countdownGuide,
    ),
    example(
      "worlds",
      "Appearance by world",
      "The portal bar changes color and adds fog in the Nether. It disappears in the End.",
      {
        enabled: true,
        bars: {
          portal: {
            text: "Portal energy",
            progress: 75,
            worlds: {
              world_nether: {
                enabled: true,
                order: 5,
                mandatory: true,
                text: "Nether portal",
                style: "segmented-6",
                color: "red",
                progress: { value: 75 },
                effects,
              },
              world_the_end: { enabled: false },
            },
          },
        },
      },
    ),
    example(
      "world-progress",
      "Progress by world",
      "In the Nether, the capacity bar tracks online players and the event bar fills as time passes. Elsewhere the event bar drains. Both directions follow the same timer in countdowns.yml.",
      {
        enabled: true,
        bars: {
          capacity: {
            text: "Players online",
            enabled: false,
            worlds: { world_nether: { enabled: true, progress: ratio } },
          },
          event: {
            type: "controlled",
            text: "Event",
            progress: tracking,
            worlds: { world_nether: { progress: { ...tracking, inverted: true } } },
          },
        },
      },
      countdownGuide,
    ),
    legacyInterval(false),
  ],
}
const lines = [
  { text: "Level", value: "%{level}", fallback: "Level %{level}" },
  { text: "Players online", value: "%{online}" },
  { text: "%{name}", showScore: false },
]
const sidebar: Settings = {
  guide: "sidebar",
  descriptions: {
    textFormat,
    updateInterval,
    updateIntervalMilliseconds,
    schemaVersion: "Use 1 for the current Sidebar format. Existing files can omit this field.",
    configVersion:
      "Keep this legacy metadata when upgrading. Only `schemaVersion` selects a format.",
    enabled: "Show the configured Sidebar to players.",
    title: "Set the heading above the rows.",
    rows: "List up to 15 rows from top to bottom. A string is a plain row. An empty string reserves a blank line.",
    "rows[].text":
      "Set the left side of the row. It can contain formatted text, placeholders or icons.",
    "rows[].value": "Place a separate value on the right in place of the ordering number.",
    "rows[].fallback": "Supply a complete line for displays that cannot render a separate value.",
    "rows[].showScore": "Override `showScores` for this row. A custom value takes priority.",
    "rows[].scoreStyle":
      "Override the number style for this row only. Use formatting codes without visible text.",
    showScores:
      "Show ordering numbers on rows without a custom value. Structured rows hide these by default.",
    scoreStyle: "Format the ordering numbers. This leaves custom values and row labels unchanged.",
    content:
      "Use a single multiline string in the older bottom-to-top order. Choose either content or rows in each layout.",
    worlds:
      "Use the exact world name. With structured rows, omitted fields inherit the main layout and a new row list replaces the whole list.",
    inheritScoreStyle:
      "Set false in a world to use native numbers without the main layout’s style.",
  },
  examples: [
    example(
      "values",
      "Labels and values",
      "The level and player count appear in a separate column. The player name has no number beside it.",
      {
        enabled: true,
        textFormat: "minimessage",
        updateInterval: "500ms",
        schemaVersion: 1,
        title: "<green>Survival</green>",
        rows: lines,
      },
    ),
    example(
      "scores",
      "Row numbers",
      "Show the ordering numbers as a ranked list. The first row uses gold and the remaining rows use gray.",
      {
        textFormat: "minimessage",
        title: "Top teams",
        showScores: true,
        scoreStyle: "<gray>",
        rows: [{ text: "Red", scoreStyle: "<gold>" }, "Blue", "Green"],
      },
    ),
    example(
      "worlds",
      "World layouts",
      "The Nether has its own layout. The End keeps the default rows with native number styling.",
      {
        textFormat: "minimessage",
        title: "Top teams",
        showScores: true,
        scoreStyle: "<gold>",
        rows: ["Red", "Blue", "Green"],
        worlds: {
          world_nether: {
            enabled: true,
            title: "Nether",
            updateInterval: "500ms",
            showScores: true,
            scoreStyle: "<red>",
            rows: [{ text: "Portal", scoreStyle: "<gold>" }, ...lines],
          },
          world_the_end: { inheritScoreStyle: false },
        },
      },
    ),
    example(
      "content",
      "Legacy line order",
      "In each layout the last line appears at the top. Set the complete layout for each world when using content.",
      {
        configVersion: 1,
        title: "Survival",
        content: "Online %{online}\n%{name}",
        worlds: { world_nether: { title: "Nether", content: "Level %{level}\n%{name}" } },
      },
    ),
    legacyInterval(),
  ],
}

const actionbar: Settings = {
  guide: "actionbar",
  descriptions: {
    textFormat,
    updateInterval,
    updateIntervalMilliseconds,
    enabled: "Enable the background line. Commands, Welcomes and API messages work independently.",
    text: "Set the background text above the hotbar. Temporary messages cover it until they end.",
    animationMode: "Choose loop to repeat the animation or hold to keep its final frame.",
    worlds:
      "Set only the fields that change in each world. Use enabled to turn the background on or off there.",
    messages:
      "Name reusable Actionbars here. In a Welcome or Announcement, set `actionbar.reference` to a name from this map.",
    "messages.*.text": "Set the message that replaces the background line.",
    "messages.*.duration":
      "Keep the message visible for a positive duration. Omit both duration and persistent for Minecraft’s normal expiry.",
    "messages.*.persistent":
      "Keep showing the message until cleared or replaced. Omit duration and expiration for this mode.",
    "messages.*.expiration":
      "Choose clear to remove a timed message immediately at expiry or fade to let the client fade it out.",
    "messages.*.animationMode":
      "Use loop to replay or hold to stop at the last frame. This requires a timed or persistent message.",
  },
  examples: [
    example(
      "background",
      "Background and worlds",
      "The default line shows the biome. In the Nether it shows the world name. In the End only temporary messages appear.",
      {
        enabled: true,
        textFormat: "minimessage",
        text: "<green>%{biome}</green>",
        updateInterval: "500ms",
        animationMode: "loop",
        worlds: {
          world_nether: {
            enabled: true,
            text: "<red>%{world}</red>",
            updateInterval: "250ms",
            animationMode: "hold",
          },
          world_the_end: { enabled: false },
        },
      },
    ),
    example(
      "messages",
      "Timed and persistent messages",
      "Use checkpoint for a short confirmation. Use paused for a message that stays until the game resumes and you clear it.",
      {
        messages: {
          checkpoint: {
            text: "Checkpoint reached",
            duration: "4s",
            expiration: "fade",
            animationMode: "hold",
          },
          paused: { text: "Game paused", persistent: true },
        },
      },
    ),
    legacyInterval(),
  ],
}
const playerList: Settings = {
  guide: "player-list",
  descriptions: {
    textFormat,
    updateInterval,
    updateIntervalMilliseconds,
    enabled: "Show the configured header and footer when players open the list.",
    header:
      "Put one or more lines above the player names. Each viewer sees their own placeholder values.",
    footer: "Put text below the roster. A YAML block preserves each line break.",
    worlds:
      "With schemaVersion 1 in config.yml, worlds inherit omitted settings. Older installations replace the whole list per world.",
  },
  examples: [
    example(
      "roster",
      "Header and footer",
      "A two-line header identifies the player and their world. The footer updates the player count once a second.",
      {
        enabled: true,
        textFormat: "minimessage",
        updateInterval: "1s",
        header: "<aqua>%{name}</aqua>\nWorld %{world}",
        footer: "Online %{online}/%{max}\n%{server-time}",
      },
    ),
    example(
      "worlds",
      "World rosters",
      "The Nether keeps the main footer and interval. The arena changes both. The End hides the list text.",
      {
        enabled: true,
        header: "Survival",
        footer: "Online %{online}",
        worlds: {
          world_nether: { header: "Nether" },
          arena: { footer: "%{biome}", updateInterval: "500ms" },
          world_the_end: { enabled: false },
        },
      },
    ),
    legacyInterval(),
  ],
}
export const displays: Record<string, Settings> = {
  "boss-bars.yml": boss,
  "sidebar.yml": sidebar,
  "actionbar.yml": actionbar,
  "player-list.yml": playerList,
}
