import { clip, drawHud, HudPreview } from "./hud"
import { shop } from "./shop"
import { showSidebar } from "./sidebar"
import { choice } from "./choices"

export function shopClip(root: HTMLElement): ReturnType<typeof clip> {
  const viewer = choice("viewer")
  const time = document.getElementById("shop-time")!
  // Start on a readable frame and hold the finished heading for a second.
  const times = [175, 225, 25, 75, 125]
  const starts = [0, 500, 1500, 2000, 2500]
  let frame = 0
  let player: "Alice" | "Bob" = "Alice"
  function render() {
    const elapsed = times[frame]
    const hud = new HudPreview()
    showSidebar(hud, shop(player, elapsed))
    drawHud(root, hud)
    time.textContent = "Elapsed time " + elapsed + " ms"
  }
  viewer.addEventListener("valuechange", (event) => {
    player = event.detail.value === "Bob" ? "Bob" : "Alice"
    render()
  })
  function paint(target: HTMLElement, elapsed = 0) {
    frame = starts.findLastIndex((start) => start <= elapsed % 3000)
    if (target.dataset.frame === String(frame)) return
    target.dataset.frame = String(frame)
    render()
  }
  return Object.assign(paint, {
    adjacent(delta: number) {
      return starts[(frame + delta + starts.length) % starts.length]
    },
  })
}
