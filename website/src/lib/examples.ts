import { sample } from "./sample"
import { featureSettings, type FeatureSettings } from "./features"
import { defaultSettings, effectById, effectExpression, usesDisplayText } from "./effects"
import { exampleServer } from "./content"
import { core, frames, palette, timeline } from "./engine"
export const locationReadings = {
  Biome: "%{biome}",
  Coords: "%{coordinates}",
  Direction: "Facing %{direction}",
  Dimension: "%{dimension}",
}
export const announcements = [
  "Treasure hunt at spawn",
  "Double XP weekend",
  "Build contest at sunset",
]
export const examples = [
  {
    id: "welcome",
    label: "Welcome Steve",
    file: "welcome.yml",
    text: exampleServer,
    detail: "Welcome, %{name}!",
  },
  {
    id: "return",
    label: "Greet Alex on return",
    file: "welcome.yml",
    text: exampleServer,
    detail: "Welcome back, %{name}!",
  },
  {
    id: "animate",
    label: "Animate a server name",
    file: "welcome.yml",
    text: exampleServer,
    detail: "Welcome, %{name}!",
  },
  {
    id: "sidebar",
    label: "Show online players",
    file: "sidebar.yml",
    text: exampleServer,
    detail: "Online",
  },
  {
    id: "hint",
    label: "Show location in the Actionbar",
    file: "actionbar.yml",
    text: "Location",
    detail: "",
  },
  {
    id: "hunt",
    label: "Treasure hunt Boss bar",
    file: "boss-bars.yml",
    text: "Treasure hunt",
    detail: "",
  },
  {
    id: "list",
    label: "Player list",
    file: "player-list.yml",
    text: exampleServer,
    detail: announcements[0],
  },
  {
    id: "announce",
    label: "Schedule an announcement",
    file: "announcements.yml",
    text: "Meet at spawn",
    detail: "The hunt begins soon!",
  },
  {
    id: "countdown",
    label: "Event countdown",
    file: "countdowns.yml",
    text: "Hunt started!",
    detail: "Get ready!",
  },
]
// Lift the logo's crimson and deep blue for the sunlit HUD. Keep its ice-blue highlight.
const crimson = "#ff3458"
const sky = "#2799e2"
const ice = "#95d2eb"
const frost = "#f7fcff"
const productExamples: Record<
  string,
  { text: string; detail?: string; label?: string; motion: string; colors: string[] }
> = {
  welcome: {
    text: "TitleManager",
    motion: "Flare",
    colors: [crimson, "#fb5268", sky, "#418bfa"],
  },
  sidebar: {
    text: "TitleManager",
    detail: "Players",
    motion: "Aurora",
    colors: ["#3993f5", ice, frost],
  },
  hint: {
    text: "TitleManager",
    motion: "Wave",
    colors: [crimson, "#ffa1ba", "#ffffff", ice, sky],
  },
  hunt: {
    text: "TitleManager event timer",
    label: "Timed Boss bar",
    motion: "Pulse",
    colors: [sky, frost],
  },
  list: {
    text: "TitleManager",
    detail: "%{online} players online",
    motion: "Shine",
    colors: ["#418bfa", sky, "#f65374", crimson],
  },
}
// A white sweep needs a visibly darker resting colour, even in grayscale.
const shineColors = ["#36a17f", "#4297d6", "#a47ce9"]
const flareColors = ["#e45479", "#d9712d", "#e45479"]
const looks: Record<string, [string, string[]]> = {
  welcome: ["Wave", ["#ec608a", "#ffd899", "#fffde6", "#67e4fa", "#8977eb"]],
  return: ["Flare", flareColors],
  animate: ["Decode", ["#38a481", "#4096cc", "#a47ee5"]],
  sidebar: ["Shine", shineColors],
  hint: ["Wave", ["#55c9ef", "#8ceade", "#f0fffc", "#87f0cd", "#56ceae"]],
  hunt: ["Aurora", ["#e45479", "#ffbb82", "#fffada", "#ff9ac6"]],
  list: ["Wave", ["#a17bea", "#55c7e9", "#bdffdf", "#fffbd5"]],
  announce: ["Pulse", ["#d9712d", "#fffbe2"]],
  countdown: ["Decode", ["#ec5677", "#d17b40", "#d17c45"]],
}

function defaultTicks(motion: string, id: string) {
  if (motion === "Shine") return 1
  if (["Decode", "Flare", "Type"].includes(motion)) return 2
  if (motion === "Wave" && id === "list") return 4
  return 3
}
export function initial(id: string, productDemo = false) {
  const base = examples.find((x) => x.id === id) ?? examples[0]
  const [defaultMotion, colors] = looks[base.id] ?? ["Wave", palette]
  const demo = productDemo ? productExamples[base.id] : undefined
  const motion = demo?.motion ?? defaultMotion
  return {
    ...base,
    ...demo,
    productDemo: !!demo,
    feature: undefined as FeatureSettings | undefined,
    colors: [...(demo?.colors ?? colors)],
    ticks: defaultTicks(motion, base.id),
    motion,
    space: "OKLCH",
    settings: { ...defaultSettings },
    input: "",
    bold: ["sidebar", "list"].includes(base.id),
    italic: false,
    underline: false,
  }
}
export type Draft = ReturnType<typeof initial>

export function playgroundDraft(id: string, demo = false) {
  const draft = initial(id, demo)
  draft.motion = draft.motion.toLowerCase()
  draft.feature = featureSettings()
  if (id === "hunt" && demo) draft.feature.barType = "timed"
  if (demo) return draft
  if (id === "list") draft.detail = "&a%{online} players online"
  if (id === "hint") draft.text = "Welcome to spawn"
  if (id === "hunt") draft.text = "Double XP"
  if (id === "announce") draft.detail = "Welcome, %{name}!"
  if (id === "countdown") {
    draft.text = "Go!"
    draft.motion = "flare"
  }
  return draft
}
// Preserve hand-picked colours and timing when changing the preset.
export function setMotion(draft: Draft, motion: string) {
  const preset = (name: string) => name[0].toUpperCase() + name.slice(1)
  const paletteFor = (name: string) => {
    name = preset(name)
    const demo = draft.productDemo && productExamples[draft.id]
    if (demo && name === demo.motion) return demo.colors
    const [usual, colors] = looks[draft.id]
    if (name === usual) return colors
    if (name === "Shine") return shineColors
    if (name === "Flare") return flareColors
    if (name === "Decode") return looks.animate[1]
    if (name === "Pulse") return looks.announce[1]
    return looks.welcome[1]
  }
  const current = paletteFor(draft.motion)
  if (draft.colors.length === current.length && draft.colors.every((c, i) => c === current[i]))
    draft.colors = [...paletteFor(motion)]
  if (draft.ticks === defaultTicks(preset(draft.motion), draft.id))
    draft.ticks = defaultTicks(preset(motion), draft.id)
  if (motion !== draft.motion) {
    draft.input = effectById.get(motion)?.source ?? ""
    draft.settings.width = motion === "bounce" ? "9" : defaultSettings.width
  }
  draft.motion = motion
}

export const sidebarLayouts = [
  { layout: "Survival" },
  {
    layout: "Arena",
    text: "Crystal Arena",
    motion: "Aurora",
    ticks: 3,
    colors: ["#ec5a55", "#ffd35c", "#fffada", "#ff9fca", "#a079e4"],
  },
  {
    layout: "Quests",
    text: "Daily Quests",
    motion: "Wave",
    ticks: 3,
    colors: ["#cb6f28", "#ffdb6b", "#fffbe1", "#98f78d", "#309571"],
  },
]
export function render(d: Draft & { layout?: string }) {
  if (usesDisplayText(d.motion)) {
    if (/[<>]/.test(d.text)) throw Error("Use plain text without angle brackets in this field.")
    if (!d.text.trim() || /[&§\n]|[$%]\{/.test(d.text) || d.text.length > 48)
      throw Error(
        "Use 1–48 plain characters in this field. Add formatting codes or placeholders in the configuration file.",
      )
  }
  if (!Number.isInteger(d.ticks) || d.ticks < 1 || d.ticks > 100)
    throw Error("Use 1 to 100 ticks per frame in this editor.")
  if (d.colors.length < 2 || d.colors.length > 6)
    throw Error("Use two to six color stops in this editor.")
  const format = (d.bold ? "&l" : "") + (d.italic ? "&o" : "") + (d.underline ? "&n" : "")
  const splitAt =
    d.productDemo && d.text === "TitleManager" && d.motion === "Flare" ? "Title".length : 0
  const feature = d.feature
  function build() {
    if (feature && d.motion === "Still") return timeline(format + d.text)
    if (feature && !effectById.has(d.motion)) throw Error("Use a built-in animation.")
    if (!effectById.has(d.motion))
      return frames(d.text, d.colors, d.space, d.motion, d.ticks, format, splitAt)
    const source = usesDisplayText(d.motion) ? d.text : d.input
    if (["counter", "progress", "odometer"].includes(d.motion)) {
      if (!/^-?\d+;-?\d+$/.test(source))
        throw Error("Use two whole numbers separated by a semicolon, such as 5;10.")
      const [from, to] = source.split(";").map(Number)
      if (Math.max(Math.abs(from), Math.abs(to)) > 999999999)
        throw Error("Use numbers between −999,999,999 and 999,999,999.")
      if (d.motion === "progress" && (to < 1 || from < 0 || from > to))
        throw Error("Use a positive maximum and a current value between zero and that maximum.")
    }
    if (d.motion === "timer" || d.motion === "regen") {
      const limit = d.motion === "timer" ? 120 : 24
      if (!/^\d+$/.test(source) || Number(source) < 1 || Number(source) > limit)
        throw Error("Use a whole number from 1 to " + limit + ".")
    }
    const colors = d.colors.map(
      (value) => "#" + core.parseColorRgb(value).toString(16).padStart(6, "0"),
    )
    const line = effectExpression(d.motion, source, d.settings, colors, d.space, d.ticks, format)
    try {
      return timeline(line)
    } catch {
      throw Error("Use valid effect names, timing and colors. Check the motion controls.")
    }
  }
  const animation = build()
  const animated = animation.items.length > 1
  const tracks: Record<string, ReturnType<typeof timeline>> = {}
  // Keep the accessory tracks on the same clock, including when a visitor scrubs.
  function track(name: string, phases: string[]) {
    if (!animated) return phases[0]
    const duration = animation.items.at(-1)!.endMilliseconds!
    const lines = animation.items
      .map(({ startMilliseconds, stayMilliseconds }) => {
        // A long hold can straddle a phase boundary. Sample its midpoint.
        const phase = Math.floor(
          ((startMilliseconds + stayMilliseconds / 2) * phases.length) / duration,
        )
        return "[0;" + stayMilliseconds / 50 + ";0]" + phases[phase]
      })
      .join("\n")
    tracks[name] = timeline(lines)
    return "${" + name + "}"
  }
  const main = feature ? animation.lines : animated ? "${first-light}" : animation.items[0].text
  let rotation: { expression: string; items: typeof animation.items } | undefined
  function rotate(values: string[], ticks: number) {
    const expression = "${spinner:[ticks=" + ticks + "]" + values.join(";") + "}"
    rotation = { expression, items: timeline(sample(expression)).items }
    return expression
  }
  const shadow =
    d.productDemo || d.id === "hint"
      ? "#040613ff"
      : ["hunt", "announce", "countdown"].includes(d.id)
        ? "#531335ed"
        : "#21144dec"
  const withShadow = (message: string) => "<shadow:" + shadow + ">" + message + "</shadow>"
  const text = feature ? main : withShadow(main)
  const common = { textFormat: "mixed", enabled: true }
  const diamond = "<sprite:item/diamond>",
    emerald = "<sprite:item/emerald>",
    xp = "<sprite:item/experience_bottle>"
  const jewel = feature
    ? d.id !== "welcome" || feature.decoration === "none"
      ? ""
      : feature.decoration === "diamond"
        ? diamond
        : rotate([diamond, emerald, diamond, xp], 8)
    : ["welcome", "return", "animate", "announce"].includes(d.id)
      ? track(
          "gem-cycle",
          d.productDemo ? [diamond, "<sprite:particles:heart>"] : [diamond, emerald, diamond, xp],
        )
      : diamond
  const subtitle = (message: string) =>
    jewel && message ? jewel + " &f" + message + " " + jewel : message
  const greeting = { title: text, subtitle: subtitle(d.detail) }
  function pulse(name: string, label: string, colors: string[]) {
    const pulseFrames = frames(label, colors, "OKLCH", "Pulse", d.ticks, "")
    return track(
      name,
      pulseFrames.items.map(({ text }) => text),
    )
  }
  function sidebarRows() {
    if (d.id !== "sidebar") return []
    if (feature) return feature.rows.map(({ text, value }) => (value ? { text, value } : { text }))
    if (d.layout === "Arena") {
      const bonus = pulse("arena-bonus", "&lDouble XP", ["#d57328", "#fff9c9"])
      return [
        { text: "&7First to 25 kills" },
        { text: "" },
        { text: "&e1  <head:Alex> &fAlex", value: "&e21" },
        { text: "&72  <head:%{name}> &b%{name}", value: "&b18" },
        { text: "&63  <head:Puharesource> &fPuharesource", value: "&f14" },
        { text: "" },
        { text: xp + " " + bonus + " " + xp },
      ]
    }
    if (d.layout === "Quests") {
      const reward = pulse("quest-reward", "+250 XP", ["#30a47c", "#fff7aa"])
      function objective(label: string, color: string, done: number, goal: number) {
        const filled = Math.round((60 * done) / goal)
        return [
          { text: label, value: "&f" + done + "&7/" + goal },
          { text: color + "|".repeat(filled) + "&8" + "|".repeat(60 - filled) },
          { text: "" },
        ]
      }
      return [
        ...objective(diamond + " &bMine diamonds", "&b", 8, 10),
        ...objective(emerald + " &aTrade with villagers", "&a", 2, 5),
        { text: xp + " &6Reward  " + reward },
      ]
    }
    const marker = track("compass", [
      "&b» &f%{biome}",
      "&e» &f%{direction}",
      "&d» &f%{coordinates}",
    ])
    return [
      { text: "<head:%{name}> &f%{name}", value: "&a%{ping} ms" },
      { text: "<sprite:particles:heart> &fHealth", value: "&c%{health}&7/&c%{max-health}" },
      { text: xp + " &fLevel", value: "&e%{level}" },
      { text: emerald + " &f" + d.detail, value: "&b%{online}" },
      { text: "" },
      { text: diamond + " &b&l%{dimension}" },
      { text: marker },
    ]
  }
  function locationTrack() {
    if (d.id !== "hint") return ""
    if (feature && feature.reading !== "rotate")
      return locationReadings[feature.reading as keyof typeof locationReadings] ?? ""
    const readings = Object.values(locationReadings)
    if (feature) return rotate(readings, 32)
    if (!animated) return "&f" + readings[0]
    // One complete pass of the name per reading (4.8 seconds for the default wave).
    const duration = animation.items.at(-1)!.endMilliseconds!
    const light = core.createGradient(["#b1c6de", "#ffffff"], "OKLCH")
    const lines = readings.flatMap((reading) =>
      animation.items.map(({ startMilliseconds, stayMilliseconds }) => {
        const time = startMilliseconds + stayMilliseconds / 2
        const edge = Math.min(time, duration - time)
        const color = light.sampleRgb(Math.min(1, edge / Math.min(550, duration / 4)))
        return (
          "[0;" +
          stayMilliseconds / 50 +
          ";0]" +
          core.legacyRgbIntColorCode(color).replaceAll("§", "&") +
          reading
        )
      }),
    )
    tracks.location = timeline(lines.join("\n"))
    return "${location}"
  }
  const barColor = feature
    ? feature.barColor
    : d.id === "hunt"
      ? track(
          "event-colors",
          d.productDemo ? ["red", "blue"] : ["pink", "purple", "blue", "purple"],
        )
      : "pink"
  const badge = d.text === exampleServer ? emerald : diamond
  const divider = "&3&m" + " ".repeat(8) + "&r"
  const news =
    d.id === "list" && !feature
      ? track("tab-news", [
          diamond + " &b%{dimension}  &8/  &f%{biome}",
          xp + " &aLevel %{level}  &8/  &e%{xp-percentage}% XP",
          emerald + " &f%{ping} ms  &8/  &a%{world-online} in world",
        ])
      : ""
  const reading = locationTrack()
  const bar = {
    type: feature?.barType ?? "timed",
    ...(feature?.barType === "persistent"
      ? {}
      : { duration: feature ? feature.duration + "s" : "1m" }),
    text: feature ? text : diamond + " " + text + " " + diamond,
    color: barColor,
    style: feature?.barStyle ?? "segmented-10",
    progress: feature?.barType === "persistent" ? feature.fill : "remaining",
  }
  const configs = {
    sidebar: {
      ...common,
      updateIntervalMilliseconds: Math.min(100, d.ticks * 50),
      showScores: false,
      title: text,
      rows: sidebarRows(),
    },
    hint: {
      ...common,
      updateIntervalMilliseconds: 50,
      text: feature
        ? main + (reading ? "  &7|  &f" + reading : "")
        : "<sprite:item/compass_16> " + withShadow(main + "  &7|  &f" + reading),
    },
    hunt: {
      ...common,
      bars: { [feature ? "main" : "hunt"]: bar },
    },
    list: {
      ...common,
      updateIntervalMilliseconds: Math.min(100, d.ticks * 50),
      // Gem bookends and dividers keep the header wider than the rotating news.
      header: feature
        ? [text, feature.line].filter(Boolean).join("\n")
        : `${divider}  ${badge}  ${text}  ${badge}  ${divider}\n&7Welcome, &f%{name}!`,
      footer: feature ? d.detail : "&e" + d.detail + "\n" + news,
    },
    announce: {
      ...common,
      messages: { event: { ...greeting } },
      schedules: {
        reminders: { interval: feature ? feature.interval + "m" : "5m", messages: ["event"] },
      },
    },
    countdown: {
      textFormat: "mixed",
      countdowns: {
        event: {
          duration: feature ? feature.duration + "s" : "1m",
          scope: feature?.scope ?? "global",
          start: "manual",
          milestones: Object.fromEntries(
            [5, 4, 3, 2, 1].map((n, i) => [
              n + "s",
              {
                actionbar:
                  xp +
                  " &f" +
                  d.detail +
                  "  " +
                  ["&a", "&b", "&e", "&6", "&c"][i] +
                  "&l" +
                  n +
                  " &8/ &75",
              },
            ]),
          ),
          onComplete: {
            title: text,
            subtitle: feature ? feature.finish : diamond + " &eFind the hidden cache " + diamond,
          },
        },
      },
    },
  }
  const firstJoin =
    d.id === "return"
      ? { title: text, subtitle: diamond + " &fWelcome, %{name}! " + diamond }
      : greeting
  const key = d.id as keyof typeof configs
  return {
    ...animation,
    customValues: feature?.scores !== "basic",
    main: feature && d.motion !== "Still" ? main : "${first-light}",
    rotation,
    playback: tracks.location?.items ?? (!animated && rotation ? rotation.items : animation.items),
    tracks,
    returning: d.id === "return" || feature?.visit === "return",
    config:
      key in configs
        ? configs[key]
        : {
            ...common,
            delay: "1s",
            timings: { fadeIn: "5t", stay: feature ? feature.stay + "t" : "80t", fadeOut: "5t" },
            ...greeting,
            subtitle: feature ? subtitle(feature.returningSubtitle) : greeting.subtitle,
            firstJoin: feature ? { subtitle: greeting.subtitle } : firstJoin,
          },
  }
}
