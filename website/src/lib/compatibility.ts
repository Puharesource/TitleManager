import { java } from "../generated/compatibility.json"
import tables from "../generated/reference.json"

// Early patch releases can alternate between complete and partial routes.
const matrix = tables.find((table) => table.title === "Minecraft compatibility")!
const compare = new Intl.Collator("en", { numeric: true }).compare
const patchFeatures = ["actionbar", "playerList", "titleTiming"] as const
const releases = matrix.rows
  .flatMap(([versions, list, bar, color, timing, bossBar]) =>
    versions.split(", ").map((version) => ({
      version,
      playerList: list === "yes",
      actionbar: bar === "yes",
      titleTiming: timing === "custom",
      rgb: color === "RGB",
      bossBar: bossBar === "yes",
    })),
  )
  .sort((a, b) => compare(a.version, b.version))

const earliest = releases[0].version
export const minecraftVersions = releases.map(({ version }) => version)

function minimum(since: string) {
  return { since, range: since + "+" }
}
function displaySupport(name: string, key: (typeof patchFeatures)[number]) {
  const first = releases.findIndex((entry) => entry[key])
  const gaps = releases.slice(first).filter((entry) => !entry[key])
  const continuous = releases[releases.findLastIndex((entry) => !entry[key]) + 1].version
  const since = releases[first].version
  return {
    name,
    since,
    continuous,
    range: since + "+" + (gaps.length ? " (exceptions)" : ""),
    detail: gaps.length
      ? "Every listed server from " +
        continuous +
        " supports this feature. Earlier exceptions are " +
        gaps.map(({ version }) => version).join(", ") +
        "."
      : "Available on all listed servers from this release.",
  }
}

// See BossBarSupport, PlayerContext, the runtime scoreboard adapters and
// testing/hud-simulation/MODERN.md. A protocol threshold alone doesn't select an adapter.
export const support = {
  minecraft: {
    name: "Minecraft adapters",
    since: earliest,
    range: earliest + " – " + minecraftVersions.at(-1),
    detail:
      "TitleManager checks the APIs available on your Minecraft Java Edition server. Server forks can expose different APIs for the same release. Run `/tm diagnostics` to check the selected adapter and available displays.",
  },
  java: {
    name: "Java",
    ...minimum(java),
    detail:
      "This is the plugin minimum. Check the tested Java version for your server. Older launchers can reject newer JVMs, and recent servers can require a newer JVM.",
  },
  title: {
    name: "Titles",
    ...minimum(earliest),
    detail:
      "Every listed server supports Titles and subtitles. The title-only Spigot fallback uses default fade-in, stay and fade-out times.",
  },
  titleTiming: displaySupport("Custom Title timing", "titleTiming"),
  actionbar: displaySupport("Actionbar", "actionbar"),
  playerList: displaySupport("Player list", "playerList"),
  bossBar: {
    name: "Boss bars",
    ...minimum(releases.find((row) => row.bossBar)!.version),
    detail:
      "Requires Bukkit’s Boss bar API. On 1.8, TitleManager skips configured bars and continues delivering the other parts of a message.",
  },
  effects: {
    name: "Separate fog and music",
    ...minimum("1.13.1"),
    detail:
      "On 1.9 through 1.13.0, turning on either effect turns on both. Darkening the sky is independent.",
  },
  sidebar: {
    name: "Sidebar",
    ...minimum(earliest),
    detail: "Every listed server supports a heading and up to 15 rows, including blank lines.",
  },
  lengths: {
    name: "Longer text",
    ...minimum("1.13"),
    detail:
      "Through 1.12.2, the heading fits 32 UTF-16 units and each row has two fields of 16, including formatting codes. From 1.13 the string adapter allows 128 for the heading and 64 per field.",
  },
  scores: {
    name: "Score formatting",
    ...minimum("1.20.3"),
    detail:
      "Right-aligned values and hidden or styled numbers need Paper’s per-score number formats. Without them, the ordering number stays visible and TitleManager uses the fallback row or joins the label and value inline.",
  },
  rgb: {
    name: "RGB colors",
    ...minimum(releases.find((row) => row.rgb)!.version),
    detail:
      "Both server and client need RGB support for exact hex colors and gradients. Earlier versions use the nearest of Minecraft’s 16 legacy colors.",
  },
  fonts: {
    name: "Custom fonts",
    ...minimum("1.16"),
    detail:
      "The client needs the font and the display must preserve font keys. Paper components do. On Spigot, Actionbars and chat can keep fonts, as can direct Player list packets on 1.16.1. String-only displays use the default font or the configured fallback.",
  },
  shadows: {
    name: "Text shadows",
    ...minimum("1.21.4"),
    detail:
      "Custom shadows need this version on both server and client, plus an adapter that carries shadow colors. Otherwise Minecraft draws its usual shadow and keeps the supported text styles.",
  },
  icons: {
    name: "Native icons",
    ...minimum("1.21.9"),
    detail:
      "Sprites and player heads need this version on both server and client, plus a Paper adapter with object components. Otherwise players see the configured fallback, an available player name or a readable vanilla sprite name.",
  },
  atlas: {
    name: "Items atlas",
    ...minimum("1.21.11"),
    detail:
      "Vanilla item sprites use `minecraft:blocks` on 1.21.9 and 1.21.10, then `minecraft:items`. Omit `atlas` for automatic selection. An explicit atlas stays fixed.",
  },
  swimming: {
    name: "Swimming state",
    ...minimum("1.13"),
    detail:
      "The %{is-swimming} placeholder returns `unavailable` when the server lacks the swimming API. Use %{is-swimming|default:Unknown} to supply a label.",
  },
  clipboard: {
    name: "Copy to clipboard",
    ...minimum("1.15"),
    detail:
      "For Announcement chat, `copy_to_clipboard` copies the value when clicked. Earlier servers show the value beside the line. Chat sends only the first frame of an animation on every version.",
  },
}
export type Capability = keyof typeof support
export const compatibilityUrl = "/reference/compatibility/"
export function supportLink(id: Capability) {
  return compatibilityUrl + "#support-" + id
}

const fileFeatures: Record<string, Capability[]> = {
  "welcome.yml": ["title"],
  "sidebar.yml": ["sidebar"],
  "player-list.yml": ["playerList"],
  "actionbar.yml": ["actionbar"],
  "welcome-actionbar.yml": ["actionbar"],
  "boss-bars.yml": ["bossBar"],
  "welcome-title.yml": ["title"],
  "gradients.yml": ["rgb"],
}
export function fileSupport(file: string): Capability[] {
  return fileFeatures[file] ?? ["minecraft"]
}

export function commandSupport(command: string): Capability[] {
  const displays: Record<string, Capability> = {
    title: "title",
    sidebar: "sidebar",
    actionbar: "actionbar",
    bossbar: "bossBar",
    playerlist: "playerList",
  }
  return [displays[command] ?? "minecraft"]
}

// Additional constraints only. Common requirements are shown once per file.
export function fieldSupport(file: string, path: string): Capability[] {
  const key = path.split(".").at(-1)!
  if (["fadeIn", "stay", "fadeOut", "timings"].includes(key)) return ["titleTiming"]
  if (key === "actionbar" || key === "bossBar") return [key]
  if (file === "boss-bars.yml" && (key === "playMusic" || key === "fog")) return ["effects"]
  if (file === "sidebar.yml") {
    if (key === "title" || key === "content") return ["lengths"]
    if (["value", "showScore", "showScores", "scoreStyle", "inheritScoreStyle"].includes(key))
      return ["scores"]
  }
  if (file === "announcements.yml" && key === "chat") return ["clipboard"]
  if (file === "config.yml" && path === "formatting.fontFallbacks") return ["fonts"]
  if (file === "advanced.yml" && path === "fontFallbacks") return ["fonts"]
  if (file === "icons.yml") {
    if (key === "atlas") return ["atlas"]
    if (key === "sprite" || key === "head") return ["icons"]
  }
  if (file === "styles.yml") {
    if (path === "styles.*.color") return ["rgb"]
    if (path.startsWith("styles.*.shadow")) return ["shadows"]
    if (path === "styles.*.font") return ["fonts"]
  }
  if (file === "Registered values") {
    if (path.includes("%{is-swimming}")) return ["swimming"]
    if (path.includes("%{gradient:") || path.includes("%{color:")) return ["rgb"]
  }
  if (file === "Registered animations") {
    if (path.includes("<sprite:") || path.includes("<head:")) return ["icons"]
    if (/^\$\{(c?gradient|cycle):/.test(path)) return ["rgb"]
  }
  return []
}

// A rendered example can use optional effects beyond the display's minimum.
export function sampleSupport(source: string): Capability[] {
  const features: Capability[] = []
  if (/^\s*actionbar:/m.test(source)) features.push("actionbar")
  if (/^\s*bossBar:/m.test(source)) features.push("bossBar")
  if (/#[a-f\d]{6}/i.test(source)) features.push("rgb")
  if (/^\s*showScores:/m.test(source)) features.push("scores")
  if (/<shadow:/i.test(source)) features.push("shadows")
  if (/<(sprite|head|icon):/.test(source)) features.push("icons")
  return features
}

type Release = (typeof releases)[number]
function unavailable(release: Release) {
  return (Object.keys(support) as Capability[]).filter((key) => {
    if (key === "java") return false
    if (
      key === "actionbar" ||
      key === "playerList" ||
      key === "titleTiming" ||
      key === "rgb" ||
      key === "bossBar"
    )
      return !release[key]
    return compare(release.version, support[key].since) < 0
  })
}

// Early adapters can alternate from patch to patch. Keep those runs together
// and offer a precise choice only when capabilities depend on it.
function groupReleases() {
  const groups: Release[][] = []
  const boundaries = new Set(Object.values(support).map((rule) => rule.since))
  for (const [index, release] of releases.entries()) {
    const previous = releases[index - 1]
    const patchChange =
      previous &&
      compare(release.version, support.actionbar.continuous) >= 0 &&
      patchFeatures.some((key) => release[key] !== previous[key])
    if (!previous || boundaries.has(release.version) || patchChange) groups.push([])
    groups.at(-1)!.push(release)
  }
  return groups.reverse().map((group) => {
    const first = group[0].version
    const last = group.at(-1)!.version
    const mixed = patchFeatures.filter((key) => group.some((row) => row[key] !== group[0][key]))
    return {
      value: first,
      label: first === last ? first : first + " – " + last,
      missing: unavailable(group[0]).filter((key) => !mixed.some((id) => id === key)),
      mixed,
      patches: mixed.length ? group.slice().reverse() : [],
    }
  })
}
export const minecraftGroups = groupReleases()
