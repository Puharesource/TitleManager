import "@ui-sdk/web/segmented-control"
import "@ui-sdk/web/slider"
import "@ui-sdk/web/meter"
import { onAction } from "./actions"
import { choice } from "./choices"
import {
  breakdowns,
  formatCount,
  groupsFor,
  halfHour,
  historyFor,
  NoReports,
  type Group,
  type Metric,
  type Sample,
} from "./bstats"

const byId = (id: string) => document.getElementById(id)!
const period = document.querySelector("ui-segmented-control")!
const slider = document.querySelector("ui-slider")!
const menu = choice("breakdown")
const metrics = ["servers", "players"] as const
const history: Record<Metric, Sample[]> = { servers: [], players: [] }
const dateTime = new Intl.DateTimeFormat("en-GB", {
  timeZone: "UTC",
  day: "numeric",
  month: "short",
  hour: "2-digit",
  minute: "2-digit",
})
const shortDate = new Intl.DateTimeFormat("en-GB", {
  timeZone: "UTC",
  day: "numeric",
  month: "short",
})
const shortTime = new Intl.DateTimeFormat("en-GB", {
  timeZone: "UTC",
  hour: "2-digit",
  minute: "2-digit",
})
let start = 0
let steps = 0
const charts = metrics.map((metric) => {
  const row = byId(metric)
  const plot = row.querySelector<HTMLElement>(".plot")!
  const cursor = plot.querySelector<HTMLElement>(".time-marker")!
  const values = new Map<number, number>()
  let bottom = 0,
    top = 0
  const y = (value: number) => (top - value) / (top - bottom)

  function draw() {
    const samples = history[metric].filter((p) => p.time >= start)
    row.hidden = !samples.length
    values.clear()
    if (!samples.length) return
    const counts = samples.map((p) => p.count)
    const min = Math.min(...counts),
      max = Math.max(...counts)
    const unit = 10 ** Math.max(0, Math.floor(Math.log10(Math.max(1, max - min))) - 1)
    bottom = Math.max(0, Math.floor(min / unit - 1) * unit)
    top = Math.ceil(max / unit + 1) * unit
    plot.querySelector(".low")!.textContent = formatCount(bottom)
    plot.querySelector(".high")!.textContent = formatCount(top)
    let line = "",
      area = "",
      previous = -2,
      lastX = 0
    for (const { time, count } of samples) {
      const step = Math.round((time - start) / halfHour)
      values.set(step, count)
      const x = (step / steps) * 1000
      const point = x.toFixed(2) + " " + (y(count) * 200).toFixed(2)
      // Leave holes where bStats missed a reading.
      if (step !== previous + 1) {
        if (area) area += "L" + lastX + " 200Z"
        area += "M" + x + " 200"
        line += "M" + point
      } else line += "L" + point
      area += "L" + point
      previous = step
      lastX = x
    }
    plot.querySelector("[data-line]")!.setAttribute("d", line)
    plot.querySelector("[data-area]")!.setAttribute("d", area + "L" + lastX + " 200Z")
  }
  function show(step: number) {
    const value = values.get(step)
    row.querySelector("strong")!.textContent = value === undefined ? "—" : formatCount(value)
    cursor.hidden = value === undefined
    if (value !== undefined) cursor.style.setProperty("--y", y(value) * 100 + "%")
  }
  function inspect(event: PointerEvent) {
    if (event.pointerType !== "mouse" && !event.buttons) return
    const box = plot.getBoundingClientRect()
    const step = Math.round(steps * Math.min(1, Math.max(0, (event.clientX - box.x) / box.width)))
    if (step !== slider.value) select(step)
  }
  plot.addEventListener("pointermove", inspect)
  plot.addEventListener("pointerdown", inspect)
  return { draw, show, values, metric }
})

function timestamp(step: number) {
  return dateTime.format(start + step * halfHour) + " UTC"
}
function select(step: number) {
  slider.value = step
  byId("timeline").style.setProperty("--x", (step / steps) * 100 + "%")
  byId("reading").textContent = (step === steps ? "Latest · " : "") + timestamp(step)
  for (const series of charts) series.show(step)
}
function render() {
  const data = metrics.flatMap((metric) => history[metric])
  if (!data.length) return
  const end = Math.max(...data.map((p) => p.time))
  steps = Number(period.value) * 48
  start = end - steps * halfHour
  slider.max = steps
  slider.setAttribute("large-step", String(steps / 8))
  for (const series of charts) series.draw()
  slider.format = (step: number) =>
    [
      timestamp(step),
      ...charts.map(
        ({ values, metric }) =>
          (values.has(step) ? formatCount(values.get(step)!) : "No data for") + " " + metric,
      ),
    ].join(", ")
  const dates = byId("dates")
  const format = steps === 48 ? shortTime : shortDate
  dates.replaceChildren(
    ...[0, steps / 2, steps].map((step) => {
      const span = document.createElement("span")
      span.textContent = format.format(start + step * halfHour)
      return span
    }),
  )
  select(steps)
}
slider.addEventListener("valuechange", (event) => select(Number(event.detail.value)))
period.addEventListener("valuechange", () => queueMicrotask(render))

async function loadActivity() {
  const samples = await Promise.allSettled(metrics.map((metric) => historyFor(metric, 30 * 48 + 1)))
  const failed: Metric[] = []
  samples.forEach((result, index) => {
    const metric = metrics[index]
    if (result.status === "fulfilled") history[metric] = result.value
    else failed.push(metric)
  })
  const status = byId("activity-status")
  const latest = Math.max(...metrics.map((metric) => history[metric].at(-1)?.time ?? 0))
  byId("timeline").hidden = !latest
  byId("timeline").inert = false
  period.disabled = !latest
  if (!latest) {
    byId("reading").textContent = ""
    status.textContent = "Couldn’t load activity from bStats. Refresh stats to try again."
    return
  }
  status.textContent = failed.length
    ? "Couldn’t update " + failed.join(" or ") + ". Try refreshing the stats."
    : Date.now() - latest > 2 * halfHour
      ? "bStats hasn’t reported in the past hour. Showing the last available readings."
      : ""
  render()
}

const cache = new Map<string, Group[]>()
const more = byId("more")
const ranking = byId("ranking")
let expanded = false
let request = 0
function rank(groups: Group[]) {
  const total = groups.reduce((sum, g) => sum + g.count, 0)
  const population = formatCount(total) + (total === 1 ? " server" : " servers")
  byId("group-status").textContent = population + " reported this detail."
  more.hidden = groups.length <= 6
  more.textContent = expanded ? "Show fewer" : "Show all " + groups.length
  more.setAttribute("aria-expanded", String(expanded))
  const rows = expanded ? groups : groups.slice(0, 6)
  const template = document.querySelector<HTMLTemplateElement>("#row")!
  ranking.replaceChildren(
    ...rows.map((group) => {
      const row = document.importNode(template.content, true)
      const meter = row.querySelector("ui-meter")!
      meter.max = total
      meter.value = group.count
      row.querySelector("ui-meter-label")!.textContent = group.name
      row.querySelector(".count")!.textContent = formatCount(group.count)
      meter.format = { style: "percent", maximumFractionDigits: 1 }
      meter.getValueLabel = (count, { formatted }) =>
        `${formatCount(count)} of ${population} (${formatted})`
      return row
    }),
  )
}
async function loadBreakdown() {
  const name = String(menu.value) as keyof typeof breakdowns
  const current = ++request
  const cached = cache.get(name)
  if (cached) return rank(cached)
  more.hidden = true
  ranking.replaceChildren()
  byId("group-status").textContent = "Loading breakdown…"
  try {
    const groups = await groupsFor(name)
    if (current !== request) return
    cache.set(name, groups)
    rank(groups)
  } catch (error) {
    if (current !== request) return
    byId("group-status").textContent =
      error instanceof NoReports
        ? `No data available for ${breakdowns[name][0]}. Choose another grouping.`
        : "Couldn’t load this breakdown. Choose another grouping or refresh stats."
  }
}
menu.addEventListener("valuechange", () => {
  expanded = false
  queueMicrotask(loadBreakdown)
})
onAction(more, () => {
  expanded = !expanded
  void loadBreakdown()
})
const refresh = byId("refresh").closest("ui-button")!
let lastUpdate = 0
async function update() {
  if (refresh.disabled) return
  refresh.disabled = true
  cache.clear()
  lastUpdate = Date.now()
  try {
    await Promise.all([loadActivity(), loadBreakdown()])
  } finally {
    refresh.disabled = false
  }
}
onAction(byId("refresh"), update)
function check() {
  if (!document.hidden && Date.now() - lastUpdate >= halfHour) void update()
}
document.addEventListener("visibilitychange", check)
setInterval(check, 60000)
void update()
