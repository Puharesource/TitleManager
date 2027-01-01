import { exampleHud, type HudPreview } from "./example-hud"
export { exampleHud, HudPreview, roster, sample } from "./example-hud"
import { drawBars, drawBoard, drawList } from "../generated/hud-dom.js"
import { formattedText, type HudRun } from "./engine"
import { hotbarItems, spriteIcon, playerHead } from "./minecraft-assets"
import { guideDraft } from "./guide-examples"
import { initial, render, setMotion } from "./examples"

function layer(name: string, text?: string, runs?: HudRun[]) {
  const node = document.createElement("div")
  node.className = "mc-" + name
  if (text) node.append(formattedText(text, runs))
  return node
}

// Shrink oversized user text around its in-game anchor without changing the hotbar scale.
function fitText(root: HTMLElement) {
  const width = root.clientWidth
  if (!width) return
  const board = root.querySelector<HTMLElement>(".mc-sidebar")
  const combined = board && root.querySelector(".mc-welcome, .mc-list")
  const boardRoom = combined ? 0.235 : 0.94
  const margin = combined ? Math.min(boardRoom * width, board!.scrollWidth) : 0
  for (const node of root.querySelectorAll<HTMLElement>(
    ".mc-title,.mc-subtitle,.mc-sidebar,.mc-boss>div",
  )) {
    let available = width * 0.94
    if (node === board) available = width * boardRoom
    if (node.matches(".mc-title,.mc-subtitle")) available -= 2 * margin
    node.style.scale = String(Math.min(1, available / Math.max(1, node.scrollWidth)))
  }
}
const fit = new ResizeObserver((entries) => {
  for (const entry of entries) fitText(entry.target as HTMLElement)
})
document.fonts.addEventListener("loadingdone", () => {
  document.querySelectorAll<HTMLElement>(".minecraft").forEach(fitText)
})

export function progressStep(element: HTMLElement, ms: number) {
  element.toggleAttribute("data-advancing", ms > 0)
  element.style.setProperty("--progress-step", ms + "ms")
}

interface Frame {
  title: string | null
  titleRuns?: HudRun[]
  subtitle: string | null
  subtitleRuns?: HudRun[]
  opacity?: number
  action: string | null
  actionRuns?: HudRun[]
  actionOpacity?: number
  sidebar?: {
    title: string
    titleRuns?: HudRun[]
    rows: { text: string; textRuns?: HudRun[]; value: string; valueRuns?: HudRun[] }[]
  }
  bars: {
    text: string
    textRuns?: HudRun[]
    progress: number
    color: string | null
    segments: number | null
  }[]
  playerList?: {
    header: string | null
    headerRuns?: HudRun[]
    footer: string | null
    footerRuns?: HudRun[]
    columns: { name: string; ping: number }[][]
  }
}

export function drawHud(root: HTMLElement, hud: HudPreview, step = 0, fullTitle?: string) {
  const values = hud.rowValues
  const ping = hud.ping
  drawFrame(
    root,
    {
      title: hud.title,
      subtitle: hud.subtitle,
      action: hud.action,
      sidebar:
        hud.boardTitle == null
          ? undefined
          : {
              title: hud.boardTitle,
              rows: hud.rows!.map((text, i) => ({ text, value: values![i] })),
            },
      bars:
        hud.barText != null && hud.progress != null
          ? [
              {
                text: hud.barText,
                progress: hud.progress,
                color: hud.barColor,
                segments: hud.barSegments,
              },
            ]
          : [],
      playerList:
        hud.players == null
          ? undefined
          : {
              header: hud.header,
              footer: hud.footer,
              columns: [hud.players.map((name, i) => ({ name, ping: ping![i] }))],
            },
    },
    step,
    fullTitle,
  )
}

export function drawFrame(root: HTMLElement, hud: Frame, step = 0, fullTitle?: string) {
  const continuing = hud.bars.length && root.querySelector(".mc-boss")
  let hotbar = root.querySelector<HTMLElement>(":scope > .mc-hotbar")
  if (!hotbar) {
    hotbar = layer("hotbar")
    hotbar.setAttribute("aria-hidden", "true")
    for (const [slot, item] of hotbarItems.entries()) {
      if (!item) continue
      const icon = spriteIcon("item/" + item, true)
      icon.style.gridColumn = String(slot + 1)
      hotbar.append(icon)
    }
  }
  root.replaceChildren(hotbar)
  if (hud.title != null) {
    const welcome = layer("welcome")
    if (hud.opacity != null) welcome.style.opacity = String(hud.opacity)
    const title = layer("title", hud.title, hud.titleRuns)
    if (fullTitle) {
      title.dataset.fullTitle = fullTitle
      title.style.fontWeight = title.querySelector("span")?.style.fontWeight ?? ""
    }
    welcome.append(title, layer("subtitle", hud.subtitle ?? "", hud.subtitleRuns))
    root.append(welcome)
  }
  if (hud.action != null) {
    const action = layer("action", hud.action, hud.actionRuns)
    if (hud.actionOpacity != null) action.style.opacity = String(hud.actionOpacity)
    root.append(action)
  }
  if (hud.sidebar) {
    const board = layer("sidebar")
    drawBoard(board, hud.sidebar, formattedText)
    root.append(board)
  }
  if (hud.bars.length) {
    const boss = layer("boss")
    drawBars(
      boss,
      hud.bars.map((bar) => ({ ...bar, runs: bar.textRuns })),
      Infinity,
      formattedText,
    )
    // The renderer replaces the fill on every frame. Interpolate on its stable
    // ancestor, keeping the renderer's whole GUI pixels for manual inspection.
    const percent = hud.bars[0].progress * 100
    const previous = parseFloat(root.style.getPropertyValue("--boss-fill"))
    const advancing = continuing && percent <= previous && step > 0
    progressStep(root, advancing ? step : 0)
    root.style.setProperty("--boss-fill", percent + "%")
    if (advancing) {
      const fill = boss.querySelector<HTMLElement>("[role=progressbar] > div")!
      fill.style.width = "var(--boss-fill)"
    }
    root.append(boss)
  }
  if (hud.playerList) {
    const list = layer("list")
    const columns = hud.playerList.columns.map((column) =>
      column.map((player) => ({
        ...player,
        portrait: playerHead(player.name, true),
      })),
    )
    drawList(list, { ...hud.playerList, columns }, formattedText)
    root.append(list)
  }
  fit.unobserve(root)
  fit.observe(root)
}

export function clip(
  id: string,
  { motion, productDemo, guide }: { motion?: string; productDemo?: boolean; guide?: boolean } = {},
) {
  const draft = guide ? guideDraft(id) : initial(id, productDemo)
  if (motion) setMotion(draft, motion)
  const result = render(draft)
  const { playback: items } = result
  const duration = items.at(-1)!.endMilliseconds!
  let last = -1
  function draw(root: HTMLElement, ms = 0, progress = 0.7, step = 0) {
    const index = Math.max(
      0,
      items.findIndex((frame) => ms % duration < frame.endMilliseconds!),
    )
    if (last === index && id !== "hunt" && root.dataset.clip === id) return
    root.dataset.clip = id
    root.dataset.frame = String(index)
    last = index
    drawHud(
      root,
      exampleHud(result, index, progress),
      step,
      draft.motion === "Type" ? draft.text : undefined,
    )
  }
  return Object.assign(draw, {
    adjacent(delta: number) {
      return items[(last + delta + items.length) % items.length].startMilliseconds
    },
  })
}
