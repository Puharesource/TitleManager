import { spriteIcon, playerHead, inlineSprites } from "./minecraft-assets"
import { core, previewAnimation } from "../generated/hud.mjs"
export { core }
export { Gradient, NamedGradient, parseColorRgb } from "../generated/hud.mjs"
export const palette = ["#ffefa5", "#ffffff", "#9effe1", "#70e1ff"]
// These are the inline objects and shadow wrappers used by our sample templates.
// The fixed texture catalog is bundled with the site.
const inlineTags = new RegExp(
  "(<(?:sprite:(?:" +
    [...inlineSprites.keys()].join("|") +
    ")|head:[a-zA-Z0-9_]{1,16}|shadow:#[a-fA-F0-9]{8}|/shadow)>)",
  "g",
)
export function* textRuns(text: string) {
  let shadow = ""
  for (const token of text.split(inlineTags)) {
    if (!token) continue
    if (token.startsWith("<shadow:#") && token.endsWith(">")) {
      shadow = token.slice(8, -1)
      continue
    }
    if (token === "</shadow>") {
      shadow = ""
      continue
    }
    const sprite = token.startsWith("<sprite:") && inlineSprites.get(token.slice(8, -1))
    if (sprite) {
      yield { sprite }
      continue
    }
    if (/^<head:[a-zA-Z0-9_]{1,16}>$/.test(token)) {
      yield { head: token.slice(6, -1) }
      continue
    }
    for (const part of core.renderLegacyText(token)) {
      yield { text: part.text, style: textStyle(part, shadow) }
    }
  }
}

export interface HudRun {
  text: string
  sprite?: string
  atlas?: string
  head?: string
  hat?: boolean
  color?: string | null
  shadow?: number
  bold?: boolean
  italic?: boolean
  underlined?: boolean
  strikethrough?: boolean
}

const namedColors = new Map([
  ["black", "#000"],
  ["dark_blue", "#00a"],
  ["dark_green", "#0a0"],
  ["dark_aqua", "#0aa"],
  ["dark_red", "#a00"],
  ["dark_purple", "#a0a"],
  ["gold", "#fa0"],
  ["gray", "#aaa"],
  ["dark_gray", "#555"],
  ["blue", "#55f"],
  ["green", "#5f5"],
  ["aqua", "#5ff"],
  ["red", "#f55"],
  ["light_purple", "#f5f"],
  ["yellow", "#ff5"],
  ["white", "#fff"],
])

function textStyle(part: HudRun, shadow: string) {
  return {
    color: part.color || undefined,
    fontWeight: part.bold ? "bold" : undefined,
    fontStyle: part.italic ? "italic" : undefined,
    textShadow: shadow ? "var(--shadow-offset) " + shadow : undefined,
    textDecorationLine:
      [part.underlined ? "underline" : "", part.strikethrough ? "line-through" : ""]
        .join(" ")
        .trim() || undefined,
  } as const
}

// Decoded packet text is literal. Only typed images may address a bundled texture.
function* packetRuns(runs: HudRun[]) {
  for (const run of runs) {
    if (run.head) {
      yield { head: run.head, hat: run.hat }
    } else if (run.sprite) {
      const key = run.sprite.replace(/^minecraft:/, "")
      const atlas = run.atlas?.replace(/^minecraft:/, "")
      const sprite = inlineSprites.get(atlas === "particles" ? "particles:" + key : key)
      if (sprite) yield { sprite }
      else yield { text: "□" }
    } else if (run.text.includes("§")) {
      for (const part of core.renderLegacyText(run.text)) {
        yield { text: part.text, style: textStyle(part, "") }
      }
    } else {
      const color = namedColors.get(run.color ?? "") ?? run.color
      const argb = ((run.shadow ?? 0) >>> 0).toString(16).padStart(8, "0")
      const shadow = run.shadow == null ? "" : "#" + argb.slice(2) + argb.slice(0, 2)
      yield { text: run.text, style: textStyle({ ...run, color }, shadow) }
    }
  }
}

export function formattedText(text: string, runs?: HudRun[]) {
  const element = document.createDocumentFragment()
  for (const run of runs ? packetRuns(runs) : textRuns(text)) {
    if (run.sprite) element.append(spriteIcon(run.sprite))
    else if (run.head) {
      const head = playerHead(run.head)
      if ("hat" in run && run.hat === false) head.style.backgroundImage = "none, var(--skin)"
      element.append(head)
    } else {
      const span = document.createElement("span")
      span.textContent = run.text ?? ""
      Object.assign(span.style, run.style)
      element.append(span)
    }
  }
  return element
}
export const motions = ["Aurora", "Flare", "Shine", "Decode", "Wave", "Pulse", "Type", "Still"]
export function timeline(lines: string) {
  const result = core.createAnimationTimelineWithTimingScale(lines, 50)
  if (!result.isSuccess || !result.frames.length)
    throw Error("Check the text and animation length.")
  return { lines, items: result.frames }
}
export function frames(
  text: string,
  colors: string[],
  space: string,
  motion: string,
  ticks: number,
  format: string,
  splitAt = 0,
) {
  const lines = previewAnimation(text, colors, space, motion, ticks, format, splitAt)
  return timeline(lines)
}
