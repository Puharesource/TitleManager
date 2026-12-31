import { exampleServer } from "../content"
import {
  avoidRepeats,
  example,
  messageFields,
  selection,
  textFormat,
  timings,
  type Settings,
} from "./shared"

const title = `<shadow:#21144dec>%{gradient:[#55ffbb,#ffffaa,#66ccff]${exampleServer}}</shadow>`
export const personalWelcome = `textFormat: mixed
enabled: true
title: "${title}"
subtitle: "<head:%{name}> &fWelcome back, &b%{name}!"
firstJoin:
  title: "${title}"
  subtitle: "<sprite:item/emerald> &fWelcome, &a%{name}!"`

const welcome = {
  enabled: true,
  delay: "1s",
  timings,
  title: "Welcome back, %{name}",
  subtitle: "%{online} online",
  actionbar: "<aqua>%{world}</aqua>",
  bossBar: { text: "Double XP weekend", duration: "6s", color: "yellow" },
}
const newcomers = {
  ...welcome,
  title: "Welcome, %{name}",
  subtitle: "Use /help for commands",
  actionbar: "Visit the spawn portal",
  bossBar: { text: "Beginner area", duration: "4s" },
}
const nether = {
  ...welcome,
  title: "The Nether",
  subtitle: "%{biome}",
  actionbar: "Check your coordinates",
  bossBar: { text: "Fire resistance recommended", duration: "5s", color: "red" },
}
const onJoin = {
  ...nether,
  title: "Back in the Nether",
  actionbar: "Return through the portal to leave",
}
const onEnter = { ...nether, title: "Entering the Nether", actionbar: "Mark your portal" }
function variants(message: typeof newcomers) {
  return {
    selection: "weighted",
    avoidRepeats: false,
    weight: 1,
    variants: {
      info: { ...message, weight: 3 },
      status: { actionbar: "%{online} players online" },
    },
  }
}
const unified: Settings = {
  guide: "getting-started",
  descriptions: {
    ...messageFields,
    textFormat,
    enabled:
      "Set false to silence this greeting or remove a variant from selection without deleting it.",
    actionbarTextFormat:
      "Override the text format just for the Actionbar. Omit it to use the Welcome format.",
    firstJoin:
      "Override the main greeting on the first connection. First joins use this block or the root greeting, even in a configured world.",
    worlds:
      "Set shared fields for a named world. Returning players use that world’s greeting. Only configured destinations greet players on entry.",
    onJoin: "Override the world greeting for returning players who log in here.",
    onEnter: "Override the world greeting when a connected player changes to this world.",
    selection,
    avoidRepeats,
    weight: "Set the default weight for variants without their own weight. Use a positive number.",
    "variants.*.weight":
      "Set the relative chance of this variant in weighted mode. A weight of 3 is three times as likely as 1 when repeats are allowed.",
    variants:
      "Name each alternative. Place the display fields inside the variants and keep shared timing and selection settings outside.",
  },
  examples: [
    example(
      "delivery",
      "Title timing and displays",
      "Wait one second, then show the Title, Actionbar and a six-second Boss bar. Enable Boss bars in boss-bars.yml for the banner to appear.",
      {
        textFormat: "minimessage",
        actionbarTextFormat: "minimessage",
        ...welcome,
      },
    ),
    example(
      "first",
      "First connection",
      "New players get the command hint and a short orientation message. Returning players see the main Title.",
      { title: "Welcome back", firstJoin: newcomers },
    ),
    example(
      "rotation",
      "Weighted greetings",
      "Give the information message three chances in four. The shorter status message uses the default weight of one. Keep the variant names stable so TitleManager can track each player’s previous choice.",
      variants(welcome),
    ),
    example(
      "world",
      "World destinations",
      "Use one greeting for players who log in to the Nether or enter it through a portal. Other worlds keep the main login Title.",
      { title: "Welcome back", worlds: { world_nether: nether } },
    ),
    example(
      "join",
      "Logging in to a world",
      "Change the greeting only for returning players who log in to the Nether. Players arriving through a portal see the shared world Title.",
      { title: "Welcome back", worlds: { world_nether: { title: "The Nether", onJoin } } },
    ),
    example(
      "enter",
      "Changing worlds",
      "Show the portal reminder only when the player enters the Nether. Logging in there uses the normal greeting.",
      { title: "Welcome back", worlds: { world_nether: { onEnter } } },
    ),
    example(
      "first-choices",
      "First join variants",
      "Choose a first-join message separately from the returning player greeting.",
      { title: "Welcome back", firstJoin: variants(newcomers) },
    ),
    example(
      "world-choices",
      "World variants",
      "Choose between the Nether warning and a player count for this destination.",
      { title: "Welcome back", worlds: { world_nether: variants(nether) } },
    ),
    example(
      "join-choices",
      "Login variants by world",
      "Rotate the Nether login message while keeping a fixed Title for portal arrivals.",
      {
        title: "Welcome back",
        worlds: { world_nether: { onEnter: { title: "The Nether" }, onJoin: variants(onJoin) } },
      },
    ),
    example(
      "entry-choices",
      "Portal arrival variants",
      "Rotate the portal reminder and player count only when a player changes worlds.",
      { title: "Welcome back", worlds: { world_nether: { onEnter: variants(onEnter) } } },
    ),
  ],
}
const split = {
  textFormat,
  enabled: "Enable this display for the selected greeting.",
  delay: "Wait in server ticks or elapsed time. Use 20t or 1s and omit delayMilliseconds.",
  delayMilliseconds:
    "Wait this many milliseconds before showing the message. A value of 1000 waits one second.",
  firstJoin: "Set a separate greeting for a player’s first connection.",
  worlds: "Set the greeting for each world using its exact name.",
}
const legacyDelay = example(
  "legacy-delay",
  "Existing millisecond delays",
  "A delayMilliseconds value of 1000 means the same as delay: 1s. Use one spelling in each greeting.",
  {
    delayMilliseconds: 1000,
    firstJoin: { delayMilliseconds: 1500 },
    worlds: { lobby: { delayMilliseconds: 0 } },
  },
)
const splitTitle = {
  enabled: true,
  delay: "500ms",
  title: "Welcome back",
  subtitle: "%{name}",
  fadeIn: "10t",
  stay: "60t",
  fadeOut: "10t",
}
const splitHint = {
  enabled: true,
  delay: "1s",
  title: "Players online %{online}",
  duration: "4s",
}
export const welcomes: Record<string, Settings> = {
  "welcome.yml": unified,
  "welcome-title.yml": {
    guide: "migration",
    descriptions: {
      ...split,
      title: messageFields.title,
      subtitle: messageFields.subtitle,
      fadeIn: "Fade the Title in over this many ticks.",
      stay: "Keep both lines fully visible for this many ticks.",
      fadeOut: "Fade the Title out over this many ticks.",
    },
    examples: [
      example(
        "greetings",
        "Separate Welcome Titles",
        "Use this file only for split Welcomes. A non-empty welcome.yml takes precedence. The delay can use either clock. The Title phases use client ticks.",
        {
          textFormat: "minimessage",
          ...splitTitle,
          firstJoin: { ...splitTitle, title: "Welcome", subtitle: "Use /help for commands" },
          worlds: { world_nether: { ...splitTitle, title: "The Nether", subtitle: "%{biome}" } },
        },
      ),
      legacyDelay,
    ],
  },
  "welcome-actionbar.yml": {
    guide: "migration",
    descriptions: {
      ...split,
      title: "Set the single line above the hotbar. The split file calls this field title.",
      duration:
        "Set the lifetime for this greeting in ticks or elapsed time. Omit it for native expiry.",
    },
    examples: [
      example(
        "greetings",
        "Separate Welcome Actionbars",
        "With split Welcomes, the Actionbar has its own delay. Set the duration separately for the default, first join and each world.",
        {
          textFormat: "minimessage",
          ...splitHint,
          firstJoin: { ...splitHint, title: "Use /help for commands" },
          worlds: { world_nether: { ...splitHint, title: "%{biome}" } },
        },
      ),
      legacyDelay,
    ],
  },
}
