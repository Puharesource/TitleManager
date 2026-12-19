import { backdrop, featureFor } from "./features"
import { guideDraft } from "./guide-examples"
import { detailOf, featurePicker } from "./feature-settings"
import { defaultSettings, effectById, inputLabels, usesDisplayText, usesSetting } from "./effects"
import "@ui-sdk/web/field"
import "@ui-sdk/web/checkbox"
import "@ui-sdk/web/input"
import "@ui-sdk/web/number-input"
import "@ui-sdk/web/color-picker"
import "@ui-sdk/web/popover"
import "@ui-sdk/web/slider"
import "@ui-sdk/web/toggle"
import "@ui-sdk/web/collapsible"
import { choice } from "./choices"
import { onAction } from "./actions"
import { playgroundDraft, render, setMotion, announcements } from "./examples"
import { drawHud, exampleHud, HudPreview, progressStep, sample } from "./hud"
import { core, timeline } from "./engine"
import { downloadYaml } from "./zip"
import { stringify } from "yaml"
import { liveCode } from "./live-code"
const $ = (id: string) => document.getElementById(id)!
const checkbox = (id: string) =>
  document.querySelector<HTMLElementTagNameMap["ui-checkbox"]>("#" + id)!
const parent = document.querySelector<HTMLElement>(".editor")!
const slider = parent.querySelector<HTMLElementTagNameMap["ui-slider"]>("#frame")!
const ticks = parent.querySelector<HTMLElementTagNameMap["ui-number-input"]>("#ticks")!
const milestone = parent.querySelector("ui-toggle")!
const template = (id: string) =>
  document.importNode((document.getElementById(id) as HTMLTemplateElement).content, true)
const params = new URLSearchParams(location.search)
const productDemo = params.get("demo") === "titlemanager"
const setYaml = liveCode($("yaml"), "yaml")
const linked = params.get("example")
const selected = featureFor(params.get("feature") ?? linked)
let d =
  params.get("source") === "docs"
    ? guideDraft(selected.id)
    : playgroundDraft(selected.id, productDemo)
if (d.feature && linked === "return") d.feature.visit = "return"
if (d.feature && linked === "hunt") d.feature.barType = "timed"
if (linked === "animate") setMotion(d, "decode")
let items: ReturnType<typeof render>["items"] = []
let result: ReturnType<typeof render>
let frame = 0,
  playing = !matchMedia("(prefers-reduced-motion: reduce)").matches,
  elapsed = 0
let online: number | undefined
let previewTime = 0
function barDuration() {
  return d.id === "hunt" && d.feature?.barType === "timed" ? d.feature.duration * 1000 : 0
}
let yaml = ""
function show(step = 0) {
  if (!items.length) return
  if (milestone.pressed && "countdowns" in result.config) {
    const hud = new HudPreview()
    hud.actionbar(sample(items[frame].text))
    drawHud($("scene"), hud)
  } else {
    const duration = barDuration()
    const progress = duration
      ? 1 - (previewTime % duration) / duration
      : 1 - items[frame].startMilliseconds / items.at(-1)!.endMilliseconds!
    drawHud(
      $("scene"),
      exampleHud(result, frame, progress, online, previewTime),
      step,
      d.motion === "typewriter" ? d.text + "_" : undefined,
    )
  }
  $("number").textContent =
    items.length > 1 ? (items[frame].startMilliseconds / 1000).toFixed(1) + "s" : ""
  progressStep(slider, step)
  slider.value = frame
  const label = playing && (items.length > 1 || barDuration()) ? "Pause" : "Play"
  $("toggle").textContent = label
  $("toggle").setAttribute("aria-label", label + " animation")
}
function update() {
  previewTime = 0
  items = []
  frame = 0
  elapsed = 0
  $("problem").textContent = ""
  $("exports").hidden = true
  $("scene").replaceChildren()
  $("toggle").closest("ui-button")!.disabled = slider.disabled = true
  try {
    result = render(d)
    items = result.playback
    $("duration").textContent = ""
    $("filename").textContent = d.file
    yaml = stringify(result.config, { lineWidth: 0 })
    setYaml(yaml)
    $("test").textContent =
      (
        {
          hunt: d.feature
            ? d.feature.barType === "timed"
              ? "Run /tm bb bc -bar=main to start the timer."
              : ""
            : "Run /tm bb bc -bar=hunt to start the one-minute hunt.",
          countdown:
            "Run /tm cd start event to test this countdown. Five seconds before the final Title, the Actionbar shows “" +
            d.detail +
            "”.",
          announce: "Preview the message with /tm announce preview event.",
          list: "Press Tab in game to check the header and footer.",
        } as Record<string, string>
      )[d.id] ?? ""
    if (milestone.pressed && "countdowns" in result.config) {
      const warnings = Object.values(result.config.countdowns.event.milestones)
      items = timeline(warnings.map((w) => "[0;20;0]" + w.actionbar).join("\n")).items
      $("duration").textContent =
        "Five Actionbar warnings, one per second. Animation controls edit the final Title."
    }
    $("exports").hidden = false
    slider.disabled = items.length === 1
    $("toggle").closest("ui-button")!.disabled = items.length === 1 && !barDuration()
    slider.max = Math.max(1, items.length - 1)
    if (!playing && !milestone.pressed && items.length > 1) {
      // Start paused reveals on the readable hold. Scrubbing still reaches frame zero.
      if (d.motion === "typewriter") frame = Math.floor(items.length / 2)
      if (["words", "split", "scramble", "decode", "enchanting", "flipboard"].includes(d.motion))
        frame = d.settings.direction === "reverse" ? 0 : items.length - 1
      previewTime = items[frame].startMilliseconds
    }
    show()
  } catch (err) {
    $("problem").textContent =
      err instanceof Error && err.message.startsWith("Use ")
        ? err.message
        : "Check each color. Try #70e1ff or oklch(0.8 0.1 155)."
  }
}
function warning(showWarning: boolean) {
  milestone.pressed = showWarning
  $("milestone").textContent = showWarning ? "Show final Title" : "Show 5-second warning"
}
milestone.addEventListener("pressedchange", (e) => {
  queueMicrotask(() => {
    warning(e.detail.value)
    update()
  })
})
const settings = parent.querySelectorAll<HTMLInputElement>("[data-setting]")
const payload = $("payload").closest("ui-input")!
payload.addEventListener("valuechange", (event) => {
  d.input = event.detail.value
  update()
})
for (const input of settings)
  input.closest("ui-input")!.addEventListener("valuechange", (event) => {
    d.settings[input.dataset.setting as keyof typeof defaultSettings] = event.detail.value
    update()
  })
for (const key of ["direction", "ease", "cursor"] as const)
  choice(key).addEventListener("valuechange", (e) => {
    d.settings[key] = String(e.detail.value)
    update()
  })
for (const [action, field, separator] of [
  ["appendStep", "nextEffect", "~"],
  ["appendLight", "nextLight", "+"],
])
  onAction($(action), () => {
    d.settings.steps += separator + choice(field).value
    controls()
  })
function motionControls() {
  const effect = effectById.get(d.motion)
  const label = inputLabels[d.motion]
  $("motionOptions").hidden = !effect
  $("palette").hidden = !effect
  $("speed").hidden = !effect || d.motion === "timer"
  $("textField").hidden = !usesDisplayText(d.motion)
  $("effectInput").hidden = !label
  $("composer").hidden = d.motion !== "motion"
  if (!effect) return
  $("effectHelp").textContent =
    effect.description +
    "." +
    (label && effect.source.includes(";") ? " Separate entries with a semicolon." : "")
  $("inputLabel").textContent = label ?? "Values"
  payload.value = d.input
  for (const key of ["direction", "ease", "cursor"] as const) choice(key).value = d.settings[key]
  choice("cursor").hidden = !usesSetting(d.motion, "cursor")
  for (const input of settings) {
    const key = input.dataset.setting as keyof typeof defaultSettings
    input.closest("ui-field")!.hidden = !usesSetting(d.motion, key)
    input.closest("ui-input")!.value = d.settings[key]
  }
}
function controls() {
  motionControls()
  warning(false)
  $("milestone").hidden = d.id !== "countdown"
  $("detailLabel").textContent =
    d.id === "countdown"
      ? "5-second Actionbar warning"
      : d.id === "list"
        ? "Footer"
        : d.id === "sidebar"
          ? "Online count label"
          : "Subtitle"
  $("message").closest("ui-input")!.value = d.text
  const image = $("scene-background")
  const scene = backdrop(d.id)
  if (image.getAttribute("src") !== scene) image.setAttribute("src", scene)
  $("detail").closest("ui-input")!.value = detailOf(d)
  $("second").hidden = ["hunt", "hint"].includes(d.id) || (!!d.feature && d.id === "sidebar")
  ticks.value = d.ticks
  for (const key of ["space", "motion"] as const) choice(key).value = d[key]
  for (const key of ["bold", "italic", "underline"] as const) checkbox(key).checked = d[key]
  $("stops").replaceChildren(
    ...d.colors.map((color, i) => {
      const row = template("color-stop")
      const input = row.querySelector("input")!
      const pick = row.querySelector("ui-popover-trigger button")! as HTMLButtonElement
      const picker = row.querySelector("ui-color-picker")!
      const remove = row.querySelector("ui-button button")! as HTMLButtonElement
      picker.setAttribute("aria-label", "Gradient stop " + (i + 1))
      row.querySelector("ui-popover-content")!.setAttribute("aria-label", "Choose color " + (i + 1))
      input.value = color
      remove.closest("ui-button")!.disabled = d.colors.length <= 2
      for (const el of [input, pick, remove])
        el.setAttribute(
          "aria-label",
          (el === input ? "Edit" : el === pick ? "Pick" : "Remove") + " color " + (i + 1),
        )
      const colorField = input.closest("ui-field")!
      const swatch = (value: string) => {
        try {
          picker.value = "#" + core.parseColorRgb(value).toString(16).padStart(6, "0")
          colorField.invalid = undefined
        } catch {
          colorField.invalid = true
        }
      }
      swatch(color)
      picker.addEventListener("valuechange", (e) => {
        colorField.invalid = undefined
        d.colors[i] = input.closest("ui-input")!.value = e.detail.value
        update()
      })
      input.closest("ui-input")!.addEventListener("valuechange", (e) => {
        d.colors[i] = e.detail.value.trim()
        swatch(d.colors[i])
        update()
      })
      onAction(remove, () => {
        d.colors.splice(i, 1)
        controls()
      })
      return row
    }),
  )
  $("add").closest("ui-button")!.disabled = d.colors.length >= 6
  update()
}
onAction($("add"), () => {
  d.colors.push("#ff859a")
  controls()
})
onAction($("download"), () => {
  downloadYaml(d.file, yaml)
})
onAction($("toggle"), () => {
  playing = !playing
  show()
})
slider.addEventListener("valuechange", (e) => {
  playing = false
  frame = Number(e.detail.value)
  elapsed = 0
  previewTime = items[frame].startMilliseconds
  show()
})
for (const key of ["message", "detail"] as const) {
  $(key)
    .closest("ui-input")!
    .addEventListener("valuechange", (e) => {
      if (key === "detail" && d.feature?.visit === "return")
        d.feature.returningSubtitle = e.detail.value
      else d[key === "message" ? "text" : "detail"] = e.detail.value
      update()
    })
}
choice("motion").addEventListener("valuechange", (e) => {
  setMotion(d, String(e.detail.value))
  controls()
})
choice("space").addEventListener("valuechange", (e) => {
  d.space = String(e.detail.value)
  update()
})
ticks.addEventListener("valuechange", (e) => {
  d.ticks = Number(e.detail.value)
  update()
})
for (const key of ["bold", "italic", "underline"] as const) {
  checkbox(key).addEventListener("checkedchange", (e) => {
    d[key] = e.detail.value === true
    update()
  })
}
featurePicker(
  d,
  (next) => {
    online = undefined
    d = next
    controls()
  },
  update,
)
function parameter(name: string, min: number, max: number) {
  if (productDemo || !params.has(name)) return
  const n = Number(params.get(name))
  if (Number.isInteger(n) && n >= min && n <= max) return n
}
const news = parameter("news", 0, announcements.length - 1)
if (d.id === "list" && news !== undefined) d.detail = announcements[news]
if (d.id === "sidebar") online = parameter("online", 1, 100)
const requested = effectById.get(params.get("effect") ?? "")
if (requested) {
  setMotion(d, requested.id)
  if (usesDisplayText(requested.id)) d.text = requested.source
}
controls()
const start = parameter("frame", 0, items.length - 1)
if (start !== undefined && (d.id === "hunt" || d.id === "hint")) {
  playing = false
  const remaining = parameter("seconds", 0, 60)
  if (d.id === "hunt" && remaining !== undefined) previewTime = (60 - remaining) * 1000
  frame = start
  show()
}
setInterval(() => {
  if (!playing || !items.length || document.hidden) return
  // The timer keeps running across text loops, even with a still title.
  const duration = barDuration()
  previewTime += 50
  if (items.length > 1) elapsed += 50
  if (items.length > 1 && elapsed >= items[frame].stayMilliseconds) {
    elapsed = 0
    frame = (frame + 1) % items.length
    show(frame === 0 ? 0 : items[frame].stayMilliseconds)
  } else if (duration && previewTime % 100 === 0) show(100)
}, 50)
