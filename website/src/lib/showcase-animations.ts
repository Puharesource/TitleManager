import { parse } from "yaml"
import { NamedGradient, timeline } from "./engine"

type Gradient = { colors: string[]; colorSpace: string; precision: number }
type Track = (ms: number) => string

function timed(lines: string): Track {
  const { items } = timeline(lines)
  const duration = items.at(-1)!.endMilliseconds!
  return (ms) => {
    const time = ms % duration
    return items.find((frame) => time < frame.endMilliseconds!)!.text
  }
}

// Named gradients use milliseconds, while file, marquee and shine timings are ticks.
function compile(expression: string, gradients: Record<string, Gradient>): Track {
  const match = /^(cycle|c?gradient):\[0;(\d+);0\](?:\[([a-z]+)\](.+)|([a-z]+))$/.exec(expression)
  if (!match) return timed("${" + expression + "}")
  const [, kind, interval, id, label, cycle] = match
  const { colors, colorSpace, precision } = gradients[id ?? cycle]
  const gradient = new NamedGradient(colors, colorSpace)
  const steps = kind === "cgradient" ? gradient.clampedPrecision(label) : precision
  const palette = gradient.sampleColors(steps, true)
  const frames =
    kind === "cycle" ? palette : palette.map((_, i) => gradient.renderFrame(label, "", palette, i))
  return (ms) => frames[Math.floor(ms / Number(interval)) % steps]
}

export function showcaseAnimations(files: Record<string, string>) {
  const { gradients } = parse(files["gradients.yml"])
  const animations = new Map<string, Track>()
  const tracks = new Map<string, Track>()
  for (const [path, data] of Object.entries(files)) {
    const id = /^animations\/(.+)\.txt$/.exec(path)?.[1]
    if (id) animations.set(id.toLowerCase(), timed(data))
  }
  return (template: string, ms: number) =>
    template.replace(/\$\{([^{}]+)\}/g, (_, expression) => {
      let track = tracks.get(expression)
      if (!track) {
        track =
          animations.get(expression.split(":", 1)[0].toLowerCase()) ??
          compile(expression, gradients)
        tracks.set(expression, track)
      }
      return track(ms)
    })
}
