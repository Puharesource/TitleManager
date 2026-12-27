import "@ui-sdk/web/segmented-control"
import { choice } from "./choices"
import { onAction } from "./actions"
import { featureFor, type FeatureSettings } from "./features"
import { playgroundDraft, type Draft } from "./examples"

const byId = (id: string) => document.getElementById(id)!
const fragment = (id: string) =>
  document.importNode((byId(id) as HTMLTemplateElement).content, true)

function sidebar(settings: FeatureSettings, update: () => void) {
  const rows = byId("rows")
  const add = byId("addRow")
  function refresh() {
    rows.replaceChildren()
    const size = settings.rows.length
    byId("rowCount").textContent = size + " / 15"
    add.closest("ui-button")!.disabled = size >= 15
    for (const [index, row] of settings.rows.entries()) {
      const line = fragment("sidebarRow")
      const fields = line.querySelectorAll("ui-input")
      for (const [column, key] of (["text", "value"] as const).entries()) {
        const input = fields[column]
        input
          .querySelector("input")!
          .setAttribute("aria-label", "Row " + (index + 1) + " " + (column ? "value" : "label"))
        input.value = row[key]
        input.addEventListener("valuechange", (event) => {
          row[key] = event.detail.value
          update()
        })
      }
      const remove = line.querySelector("button")!
      remove.setAttribute("aria-label", "Remove row " + (index + 1))
      remove.closest("ui-button")!.disabled = size === 1
      onAction(remove, () => {
        settings.rows.splice(index, 1)
        refresh()
        update()
        rows.querySelectorAll("input")[Math.min(index, settings.rows.length - 1) * 2]?.focus()
      })
      rows.append(line)
    }
  }
  onAction(add, () => {
    settings.rows.push({ text: "", value: "" })
    refresh()
    update()
    rows.lastElementChild?.querySelector("input")?.focus()
  })
  refresh()
}

export function detailOf(d: Draft) {
  return d.feature?.visit === "return" ? d.feature.returningSubtitle : d.detail
}

function settingsFor(d: Draft, update: () => void) {
  const host = byId("featureSettings")
  host.replaceChildren()
  const settings = d.feature
  const visit = choice("visit")
  byId("visits").hidden = !settings || d.id !== "welcome"
  if (!settings) return
  visit.value = settings.visit
  host.append(fragment("settings-" + featureFor(d.id).slug))
  if (d.id === "sidebar") sidebar(settings, update)
  if (d.id === "hunt" || d.id === "countdown") {
    byId(d.id === "hunt" ? "barDuration" : "countdownDuration").append(fragment("durationField"))
  }
  function barVisibility() {
    byId("fillControl").hidden = settings!.barType !== "persistent"
    byId("barDuration").hidden = settings!.barType === "persistent"
  }
  for (const key of [
    "scores",
    "barType",
    "barColor",
    "barStyle",
    "reading",
    "decoration",
    "scope",
  ] as const) {
    const select = choice(key)
    if (!select) continue
    select.value = settings[key]
    select.addEventListener("valuechange", (event) => {
      settings[key] = String(event.detail.value)
      if (key === "barType") barVisibility()
      update()
    })
  }
  for (const key of ["stay", "interval", "duration"] as const) {
    const number = host.querySelector<HTMLElementTagNameMap["ui-number-input"]>(
      "#" + (key === "duration" ? "seconds" : key),
    )
    if (!number) continue
    number.value = settings[key]
    number.addEventListener("valuechange", (event) => {
      settings[key] = Number(event.detail.value)
      update()
    })
  }
  for (const key of ["line", "finish"] as const) {
    const field = host.querySelector("#" + key)?.closest("ui-input")
    if (!field) continue
    field.value = settings[key]
    field.addEventListener("valuechange", (event) => {
      settings[key] = event.detail.value
      update()
    })
  }
  if (d.id === "hunt") {
    barVisibility()
    const fill = host.querySelector("ui-slider")!
    fill.value = settings.fill
    byId("percent").textContent = settings.fill + "%"
    fill.addEventListener("valuechange", (event) => {
      settings.fill = Number(event.detail.value)
      byId("percent").textContent = settings.fill + "%"
      update()
    })
  }
}

export function featurePicker(initial: Draft, select: (draft: Draft) => void, update: () => void) {
  const tabs = document.querySelector("ui-segmented-control")
  if (!tabs) return
  const mobile = choice("feature")
  const edits = new Map<string, Draft>()
  let current = initial
  function display(draft: Draft) {
    const { slug, field } = featureFor(draft.id)
    current = draft
    edits.set(slug, draft)
    tabs!.value = slug
    mobile.value = slug
    byId("textLabel").textContent = field
    settingsFor(draft, update)
  }
  function switchTo(value: string) {
    const { slug, id } = featureFor(value)
    if (featureFor(current.id).slug === slug) return
    const next = edits.get(slug) ?? playgroundDraft(id)
    display(next)
    select(next)
    history.replaceState(null, "", "?feature=" + slug)
  }
  tabs.addEventListener("valuechange", (e) => switchTo(String(e.detail.value)))
  mobile.addEventListener("valuechange", (e) => switchTo(String(e.detail.value)))
  choice("visit").addEventListener("valuechange", (e) => {
    if (!current.feature) return
    current.feature.visit = String(e.detail.value)
    byId("detail").closest("ui-input")!.value = detailOf(current)
    update()
  })
  display(initial)
}
