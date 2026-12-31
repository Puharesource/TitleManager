export const repo = "https://github.com/Puharesource/TitleManager"
export const revision = "ad122bc5270dcb11b07c70eb899dbaf17a652383"
export const exampleServer = "TM Example Server"
const showcaseNames = new Map([
  ["Ravenhold", "Economy"],
  ["Cirrus", "Skyblock"],
  ["Clash", "KitPvP"],
  ["Grove", "Survival"],
  ["Orbit", "Minigames"],
  ["Classic", "Classic"],
])
export const designs = Array.from(showcaseNames.values())
// Keep existing theme and scenery indices stable. Unknown links open the shipped design.
export const shippedIndex = -1
export function designIndex(requested: string) {
  return designs.indexOf(showcaseNames.get(requested) ?? requested)
}
export const primaryDestinations = {
  Showcase: "/showcase/",
  Playground: "/playground/",
  Documentation: "/docs/",
  "Configure with AI": "/ai/",
}
export const destinations = {
  Features: "/#features",
  ...primaryDestinations,
  Download: "/download/",
  Performance: "/performance/",
  "Plugin stats": "/stats/",
  Developers: "/developers/getting-started/",
  "Settings and placeholders": "/reference/",
}
export const cues = [
  { label: "Welcome", id: "welcome" },
  { label: "Sidebar", id: "sidebar" },
  { label: "Actionbar", id: "hint" },
  { label: "Boss bar", id: "hunt" },
  { label: "Player list", id: "list" },
] as const
