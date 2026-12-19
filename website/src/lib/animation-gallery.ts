import "@ui-sdk/web/toolbar"
import { HudPreview, drawHud } from "./hud"
import { effects } from "./effects"
import { timeline } from "./engine"
import { onAction } from "./actions"

type Render = (root: HTMLElement, elapsed: number) => void

export function effectClip(id: string): Render {
  const effect = effects.find((effect) => effect.id === id)!
  const { items } = timeline(effect.syntax)
  const duration = items.at(-1)!.endMilliseconds!
  let prior = -1
  const offset =
    id === "dissolve"
      ? duration * 0.1
      : id === "motion"
        ? duration * 0.6
        : [
              "scramble",
              "decode",
              "flipboard",
              "enchanting",
              "loot",
              "motion",
              "words",
              "split",
            ].includes(id)
          ? duration * 0.8
          : duration * 0.38
  return (root, elapsed) => {
    const at = (elapsed + offset) % duration
    const index = items.findIndex((item) => at < item.endMilliseconds!)
    if (index === prior) return
    prior = index
    const hud = new HudPreview()
    hud.welcome(items[index].text, "&f" + effect.caption)
    drawHud(root, hud, 0, ["typewriter", "split", "words"].includes(id) ? effect.source : undefined)
  }
}
export function mountGallery(makeClip: (id: string) => Render, select: (id: string) => void) {
  const gallery = document.getElementById("animation-gallery")!
  const toggle = gallery.querySelector<HTMLButtonElement>("#galleryToggle")!
  const visible = new Set<Element>()
  const observer = new IntersectionObserver((entries) => {
    for (const entry of entries) {
      if (entry.isIntersecting) visible.add(entry.target)
      else visible.delete(entry.target)
    }
    update()
  })
  const clips = [...gallery.querySelectorAll<HTMLButtonElement>("[data-preset]")].map((button) => {
    const id = button.dataset.preset!
    button.onclick = () => select(id)
    const root = button.querySelector<HTMLElement>(".minecraft")!
    observer.observe(root)
    let clip: Render | undefined
    return {
      root,
      button,
      render(ms: number) {
        clip ??= makeClip(id)
        clip(root, ms)
      },
    }
  })
  const filters = gallery.querySelectorAll<HTMLButtonElement>("[data-category]")
  for (const filter of filters)
    filter.onclick = () => {
      const group = filter.dataset.category
      for (const b of filters) b.setAttribute("aria-pressed", String(b === filter))
      for (const { button } of clips) {
        const hidden = group !== "All" && button.dataset.group !== group
        button.closest("ui-toolbar-button")!.hidden = hidden
        button.disabled = hidden
      }
    }
  let playing = !matchMedia("(prefers-reduced-motion: reduce)").matches
  let elapsed = 0
  let timer: number | undefined
  function draw() {
    for (const clip of clips) if (visible.has(clip.root)) clip.render(elapsed)
  }
  // Compile one row at a time so the main preview stays interactive as the gallery fills.
  let next = 0
  function prepareRow() {
    const end = Math.min(next + 4, clips.length)
    while (next < end) clips[next++].render(elapsed)
    if (next < clips.length) requestAnimationFrame(prepareRow)
  }
  requestAnimationFrame(prepareRow)
  function update() {
    toggle.textContent = playing ? "Pause gallery" : "Play gallery"
    window.clearInterval(timer)
    if (playing && !document.hidden && visible.size) {
      timer = window.setInterval(() => {
        elapsed += 50
        draw()
      }, 50)
    }
  }
  onAction(toggle, () => {
    playing = !playing
    update()
  })
  document.addEventListener("visibilitychange", update)
  update()
}
