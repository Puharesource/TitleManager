import registered from "../generated/effects.json"
import { inlineSprites } from "./minecraft-assets"

const groups = {
  Text: "typewriter text_write text_delete scramble split dissolve morph flipboard glitch marquee bounce words decode",
  Lighting:
    "gradient cgradient shine flare aurora wave pulse cycle sparkle comet embers ripple heartbeat lightning",
  Motion: "equalizer radar roulette transfer spinner ticker motion",
  Numbers: "counter odometer progress timer countdown",
  Minecraft: "enchanting mining regen shuffle projectile loot",
}
export function category(id: string) {
  return Object.entries(groups).find(([, ids]) => ids.split(" ").includes(id))?.[0] ?? "Text"
}
const labels: Record<string, string> = {
  motion: "Compose",
  split: "Split reveal",
  words: "Word reveal",
  regen: "Regeneration",
  shuffle: "Item shuffle",
  loot: "Loot reveal",
  timer: "Warning timer",
  flipboard: "Flipboard",
}
const captions: Record<string, string> = {
  typewriter: "To the lobby",
  scramble: "Rare drop",
  split: "Last team standing",
  dissolve: "Invisibility",
  morph: "Night falls",
  flipboard: "Next match",
  glitch: "Signal lost",
  bounce: "Server news",
  words: "Race starts",
  decode: "Hidden room",
  flare: "Round won",
  aurora: "Northern lights",
  wave: "Ocean temple",
  pulse: "Safe zone",
  sparkle: "Sharpness V",
  comet: "Meteor shower",
  embers: "Fortress ahead",
  ripple: "Sculk sensor",
  heartbeat: "Hold to revive",
  lightning: "Storm brewing",
  counter: "Coins",
  odometer: "Blocks mined",
  progress: "Quest progress",
  equalizer: "Now playing",
  radar: "Nearby players",
  roulette: "Mystery prize",
  transfer: "Trade offer",
  spinner: "Compass",
  ticker: "Next game",
  timer: "Gates open",
  enchanting: "Enchantment table",
  mining: "Break the vein",
  regen: "Health restored",
  shuffle: "Pick a slot",
  projectile: "Ender throw",
  loot: "Legendary drop",
  motion: "Chained effects",
}
const simple = [
  "gradient",
  "cgradient",
  "cycle",
  "shine",
  "countdown",
  "marquee",
  "text_write",
  "text_delete",
]
export const effects = registered
  .filter((e) => e.syntax.includes(":") && !simple.includes(e.id))
  .map((e) => {
    const id = e.id
    const label = labels[id] ?? id[0].toUpperCase() + id.slice(1)
    const source = e.syntax
      .slice(id.length + 3, -1)
      .replace(/^\[[^\]]+\]/, "")
      .replaceAll(/<sprite:item\/(\w+)>/g, ":$1:")
    return { ...e, label, source, category: category(id), caption: captions[id] }
  })
// The built-in motion composer can run Shine with the editor's color stops.
export const playgroundEffects = [
  ...effects,
  {
    id: "shine",
    label: "Shine",
    source: "Welcome",
    description: "Sweep a highlight across the text",
  },
].sort((a, b) => a.label.localeCompare(b.label))
export const effectById = new Map(playgroundEffects.map((e) => [e.id, e]))
export const inputLabels: Record<string, string> = {
  morph: "First word and second word",
  counter: "Starting and final values",
  odometer: "Starting and final values",
  progress: "Current and maximum values",
  regen: "Heart count",
  timer: "Seconds",
  roulette: "Choices, prize last",
  radar: "Marker positions",
  ticker: "Rotating messages",
  spinner: "Rotating symbols",
  transfer: "Item in transit",
  shuffle: "Item slots",
  projectile: "Projectile",
  mining: "Tool",
}
export function usesDisplayText(id: string) {
  return !inputLabels[id] && id !== "equalizer"
}
export const defaultSettings = {
  steps: "scramble~split~shine~sparkle~dissolve",
  direction: "forward",
  ease: "linear",
  delay: "0",
  hold: "12",
  repeat: "1",
  intensity: "100",
  width: "8",
  cursor: "on",
  symbols: "X7?4#!9@",
}
// MotionPlan reads these settings only for particular effects.
export function usesSetting(id: string, key: string) {
  if (id === "motion") return true
  switch (key) {
    case "steps":
      return false
    case "cursor":
      return id === "typewriter"
    case "width":
      return [
        "bounce",
        "progress",
        "equalizer",
        "radar",
        "transfer",
        "mining",
        "projectile",
      ].includes(id)
    case "symbols":
      return ["scramble", "decode", "glitch", "loot"].includes(id)
    case "hold":
      return (
        category(id) !== "Lighting" &&
        !["spinner", "ticker", "equalizer", "radar", "glitch"].includes(id)
      )
    default:
      return true
  }
}
export function effectExpression(
  id: string,
  input: string,
  settings: typeof defaultSettings,
  colors: string[],
  space: string,
  ticks: number,
  format: string,
) {
  if (!effectById.has(id)) throw Error("Use a listed animation.")
  const options = { ...defaultSettings, ...settings }
  if (id === "motion" && !/^[a-z+~]+$/.test(options.steps))
    throw Error("Use lowercase effect names with + or ~.")
  if (usesSetting(id, "symbols") && /[[\]$%<>\n,{}&]/.test(options.symbols))
    throw Error("Use simple symbols for the scramble.")
  const params: string[] = []
  if (id === "shine") params.push("steps=shine")
  if (id === "motion") params.push("steps=" + options.steps)
  // Omit defaults from MotionSpec so the YAML stays easy to edit by hand.
  for (const [name, value] of Object.entries(options)) {
    if (
      name === "steps" ||
      !usesSetting(id, name) ||
      value === defaultSettings[name as keyof typeof defaultSettings]
    )
      continue
    if (!value || /[,[\]{}\n]/.test(value)) throw Error("Use a value for each motion control.")
    params.push(name + "=" + value)
  }
  if (ticks !== 2 && id !== "timer") params.push("ticks=" + ticks)
  if (space !== "OKLCH") params.push("space=" + space)
  params.push("colors=" + colors.join("/"))
  if (format) params.push("style=" + format.replaceAll("&", ""))
  if (/[&§$%<>\n{}]/.test(input) || !input.trim())
    throw Error("Use plain text or item names such as :diamond:.")
  const source = input.replace(/:(\w+):/g, (_, name) => {
    if (!inlineSprites.has("item/" + name))
      throw Error("Use an available item such as :diamond:, :emerald: or :bow:.")
    return "<sprite:item/" + name + ">"
  })
  return "${" + (id === "shine" ? "motion" : id) + ":[" + params.join(",") + "]" + source + "}"
}

const worlds = [1, 0, 3, 2, 4, 5]
export const builtInTiles = effects.map(({ id, label, description }, i) => ({
  id,
  label,
  description,
  background: "/showcase/" + worlds[i % worlds.length] + ".svg",
}))
