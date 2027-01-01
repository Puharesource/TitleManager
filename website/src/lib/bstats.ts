export const source = "https://bstats.org/plugin/bukkit/TitleManager/7318"
const api = "https://bstats.org/api/v1/plugins/7318/charts/"
export const halfHour = 30 * 60 * 1000
export type Metric = "servers" | "players"
export type Sample = { time: number; count: number }
export type Group = { name: string; count: number }

const enabled = new Map([
  ["true", "Enabled"],
  ["false", "Disabled"],
])
const configured = new Map([
  ["true", "Configured"],
  ["false", "Not configured"],
])
const present = new Map([
  ["true", "Present"],
  ["false", "Absent"],
])
const formats = new Map([
  ["legacy", "Legacy"],
  ["minimessage", "MiniMessage"],
  ["mixed", "Mixed"],
])

export const breakdowns = {
  minecraftVersion: ["Minecraft version"],
  javaVersion: ["Java version"],
  serverSoftware: ["Server software"],
  pluginVersion: ["TitleManager version"],
  location: ["Server location"],
  servers_using_config: ["Automatic displays", enabled],
  servers_using_player_list: ["Player list", enabled],
  servers_using_scoreboard: ["Sidebar", enabled],
  servers_using_announcer: ["Announcements", enabled],
  servers_using_bungeecord_features: ["BungeeCord", enabled],
  servers_using_welcomes: ["Welcomes", enabled],
  servers_using_background_actionbar: ["Background Actionbar", enabled],
  servers_using_boss_bars: ["Boss bars", enabled],
  servers_using_countdowns: ["Countdowns", configured],
  servers_using_placeholderapi: ["PlaceholderAPI requests", configured],
  servers_using_vault: ["Vault placeholders", configured],
  servers_using_legacy_config: ["Legacy configuration", present],
  servers_using_custom_animations: ["Custom animations", configured],
  text_format: ["Text format", formats],
} satisfies Record<string, [label: string, names?: Map<string, string>]>

export const formatCount = (value: number) => value.toLocaleString("en-US")

export class NoReports extends Error {}

async function chart(name: string, query = ""): Promise<unknown> {
  const response = await fetch(api + name + "/data" + query, {
    credentials: "omit",
    referrerPolicy: "no-referrer",
    signal: AbortSignal.timeout(8000),
  })
  if (response.status === 404) throw new NoReports()
  if (!response.ok) throw Error("bStats unavailable")
  return response.json()
}

function isCount(value: unknown): value is number {
  return typeof value === "number" && Number.isSafeInteger(value) && value >= 0
}

export function readSamples(data: unknown, now = Date.now()): Sample[] {
  if (!Array.isArray(data)) throw Error("Expected bStats history")
  const counts = new Map<number, number>()
  for (const point of data) {
    if (!Array.isArray(point)) continue
    const [time, count] = point
    if (isCount(time) && time > 0 && time <= now + 60000 && isCount(count)) counts.set(time, count)
  }
  if (!counts.size) throw Error("No bStats samples")
  return Array.from(counts, ([time, count]) => ({ time, count })).sort((a, b) => a.time - b.time)
}

export async function historyFor(metric: Metric, limit: number) {
  return readSamples(await chart(metric, "?maxElements=" + limit))
}

export function readGroups(data: unknown): Group[] {
  if (data && typeof data === "object" && "seriesData" in data) data = data.seriesData
  if (!Array.isArray(data)) throw Error("Expected a bStats breakdown")
  const groups: Group[] = []
  for (const row of data) {
    if (typeof row?.name !== "string" || !row.name.trim() || !isCount(row.y))
      throw Error("Incomplete bStats breakdown")
    if (row.y) groups.push({ name: row.name, count: row.y })
  }
  if (!groups.length) throw new NoReports()
  return groups.sort((a, b) => b.count - a.count)
}

export async function groupsFor(name: keyof typeof breakdowns) {
  const groups = readGroups(await chart(name))
  const [, names] = breakdowns[name]
  if (!names) return groups
  return groups.map((group) => ({ ...group, name: names.get(group.name) ?? group.name }))
}
