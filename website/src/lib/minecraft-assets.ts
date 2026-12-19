// Fixed sample data. Player names entered in the editor never leave the browser.
export const samplePlayers = [
  { name: "Steve", skin: "wide/steve", ping: 28 },
  { name: "Alex", skin: "slim/alex", ping: 72 },
  { name: "Ari", skin: "wide/ari", ping: 189 },
  { name: "Efe", skin: "slim/efe", ping: 62 },
  { name: "Kai", skin: "wide/kai", ping: 326 },
  { name: "Makena", skin: "slim/makena", ping: 95 },
  { name: "Noor", skin: "slim/noor", ping: 40 },
  { name: "Sunny", skin: "wide/sunny", ping: 136 },
  { name: "Zuri", skin: "wide/zuri", ping: 173 },
  { name: "Puharesource", skin: "custom/puharesource", ping: 32 },
]
const skins = new Map(samplePlayers.map(({ name, skin }) => [name, skin]))
export const hotbarItems = [
  "diamond_sword",
  "diamond_pickaxe",
  "bow",
  "",
  "compass_16",
  "",
  "ender_pearl",
  "",
  "golden_apple",
]
export const inlineSprites = new Map([
  ...hotbarItems.filter(Boolean).map((id) => ["item/" + id, "item/" + id] as const),
  ["item/diamond", "item/diamond"],
  ["item/emerald", "item/emerald"],
  ["item/experience_bottle", "item/experience_bottle"],
  ["particles:heart", "particle/heart"],
])
export const textures = Array.from(
  new Set([
    ...Array.from(inlineSprites.values(), (sprite) => sprite + ".png"),
    ...Array.from(skins.values(), (skin) => "entity/player/" + skin + ".png"),
  ]),
)

export function spriteIcon(sprite: string, decorative = false) {
  const icon = document.createElement("img")
  const item = sprite.startsWith("item/")
  icon.className = item ? "mc-item" : "mc-heart"
  icon.src = "/minecraft/" + sprite + ".png"
  icon.alt = decorative ? "" : sprite.split("/")[1].replaceAll("_", " ")
  icon.width = icon.height = item ? 16 : 8
  return icon
}

export function playerHead(name: string, decorative = false) {
  const head = document.createElement("span")
  head.className = "mc-head"
  const skin = skins.get(name) ?? skins.get("Steve")!
  head.style.setProperty("--skin", 'url("/minecraft/entity/player/' + skin + '.png")')
  if (decorative) head.setAttribute("aria-hidden", "true")
  else {
    head.setAttribute("role", "img")
    head.setAttribute("aria-label", skin.split("/")[1] + " head")
  }
  return head
}
