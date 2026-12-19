import { spriteIcon, playerHead, inlineSprites } from "./minecraft-assets"
import { core, previewAnimation } from "../../vendor/hud-3.0.0-SNAPSHOT.mjs"
export { core }
export { NamedGradient } from "../../vendor/hud-3.0.0-SNAPSHOT.mjs"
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
      const style = {
        color: part.color || undefined,
        fontWeight: part.bold ? "bold" : undefined,
        fontStyle: part.italic ? "italic" : undefined,
        textShadow: shadow ? "var(--shadow-offset) " + shadow : undefined,
        textDecorationLine:
          [part.underlined ? "underline" : "", part.strikethrough ? "line-through" : ""]
            .join(" ")
            .trim() || undefined,
      } as const
      yield { text: part.text, style }
    }
  }
}

export function formattedText(text: string) {
  const element = document.createDocumentFragment()
  for (const run of textRuns(text)) {
    if (run.sprite) element.append(spriteIcon(run.sprite))
    else if (run.head) element.append(playerHead(run.head))
    else {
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
