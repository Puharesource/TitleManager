import "@ui-sdk/web/slider"
import "@ui-sdk/web/segmented-control"
import "@ui-sdk/web/select"
import { onAction } from "./actions"
import { initial, render, sidebarLayouts } from "./examples"
import { drawHud, exampleHud, progressStep } from "./hud"
import { cues } from "./content"

const reduced = matchMedia("(prefers-reduced-motion: reduce)").matches
for (const { id, label } of cues) {
  const scene = document.querySelector<HTMLElement>("[data-feature=" + id + "]")!
  const hud = scene.querySelector<HTMLElement>(".minecraft")!
  const play = scene.querySelector<HTMLButtonElement>("[data-play]")!
  const count = scene.querySelector("output")
  const timer = scene.querySelector("ui-slider")
  const footer = scene.querySelector("ui-select")
  const selection = scene.querySelector("ui-segmented-control")
  const phases =
    id === "hint"
      ? Array.from(scene.querySelectorAll("ui-segmented-control-item"), (item) =>
          item.getAttribute("value")!,
        )
      : []
  let draft = initial(id)
  let preview = render(draft)
  let remaining = 45000
  let frame = 0
  let playing = !reduced
  let visible = false
  let elapsed = 0

  function paint(step = 0) {
    drawHud(hud, exampleHud(preview, frame, remaining / 60000), step)
    if (timer) {
      const seconds = Math.ceil(remaining / 1000)
      progressStep(timer, step && seconds <= Number(timer.value) ? 1000 : 0)
      if (count!.value !== seconds + "s") {
        timer.value = seconds
        count!.value = seconds + "s"
      }
    }
    if (phases.length) {
      const phase = Math.floor(frame / preview.items.length)
      if (selection!.value !== phases[phase]) selection!.value = phases[phase]
    }
  }
  function playback(active: boolean) {
    playing = active
    play.toggleAttribute("data-playing", active)
    play.setAttribute("aria-label", (active ? "Pause " : "Play ") + label + " preview")
    paint()
  }
  onAction(play, () => playback(!playing))
  selection?.addEventListener("valuechange", (e) => {
    const value = e.detail.value
    if (!value) return
    elapsed = 0
    if (id === "hint") {
      // Keep the label at the same point in its wave when the player switches readings.
      frame = phases.indexOf(value) * preview.items.length + (frame % preview.items.length)
      playback(false)
      return
    }
    if (id === "sidebar") {
      const layout = sidebarLayouts.find((item) => item.layout === value)
      preview = render({ ...draft, ...layout })
    } else {
      draft = initial(value)
      preview = render(draft)
    }
    frame = 0
    paint()
  })
  timer?.addEventListener("valuechange", (e) => {
    remaining = Number(e.detail.value) * 1000
    playback(false)
  })
  footer?.addEventListener("valuechange", (e) => {
    draft.detail = String(e.detail.value)
    preview = render(draft)
    paint()
  })
  playback(playing)
  new IntersectionObserver(([entry]) => {
    visible = entry.isIntersecting
  }).observe(hud)
  let last = performance.now()
  setInterval(() => {
    const now = performance.now()
    const delta = now - last
    last = now
    if (!playing || !visible || document.hidden || delta > 1000) return
    elapsed += delta
    if (timer) {
      remaining -= delta
      if (remaining < 0) remaining += 60000
    }
    if (elapsed < preview.playback[frame].stayMilliseconds) return
    while (elapsed >= preview.playback[frame].stayMilliseconds) {
      elapsed -= preview.playback[frame].stayMilliseconds
      frame = (frame + 1) % preview.playback.length
    }
    paint(preview.playback[frame].stayMilliseconds)
  }, 50)
}
