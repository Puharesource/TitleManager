export type Example = {
  id: string
  name: string
  summary: string
  related?: { href: string; label: string; file: string }
  config: Record<string, unknown>
}
export type Settings = {
  guide: string
  descriptions: Record<string, string>
  examples: Example[]
}
export function example(
  id: string,
  name: string,
  summary: string,
  config: Example["config"],
  related?: Example["related"],
): Example {
  return { id, name, summary, config, related }
}
export const textFormat =
  "Choose `minimessage` for tags, `legacy` for ampersand codes or `mixed` for both. Omit this key to use the server default."
export const updateInterval =
  "Use 50ms for elapsed time or 1t for a server tick. A bare whole number counts ticks. Omit updateIntervalMilliseconds in this layout."
export const updateIntervalMilliseconds =
  "Set the time between updates in milliseconds. Use 50 for one update per tick at 20 TPS, or 1000 for one per second."
export const selection =
  "Use sequential for list order, shuffle to visit each entry once per round, random for equal chances or weighted for relative chances."
export const avoidRepeats =
  "Exclude the previous choice when another is available. With two entries this forces alternation, even with unequal weights."
export const timings = { fadeIn: "10t", stay: "3s", fadeOut: "10t" }
export const messageFields = {
  title: "Set the large line in the center of the screen.",
  subtitle: "Set the smaller line below the Title.",
  timings:
    "Set the three Title phases in ticks or elapsed time. At 20 TPS, 10t takes half a second.",
  "timings.fadeIn": "Set how long the Title takes to appear. Use 0t to show it immediately.",
  "timings.stay": "Keep both lines at full opacity for this long.",
  "timings.fadeOut": "Set how long both lines take to disappear.",
  delay: "Wait this long before delivering the message.",
  actionbar:
    "Show text above the hotbar. Use a map with text and duration to control how long it stays.",
  bossBar:
    "Use a name from boss-bars.yml or define the bar here. Enable Boss bars in boss-bars.yml for this part to appear.",
}
export const cleanName = (file: string) => file.replace(/\.yml$/, "")
