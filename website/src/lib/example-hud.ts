import { previewSidebar } from "./sidebar"
import { HudPreview } from "../../vendor/hud-3.0.0-SNAPSHOT.mjs"
import type { render } from "./examples"
import { sample, players, latency } from "./sample"
export { HudPreview, sample }

export function roster(hud: HudPreview, header: string, footer: string) {
  hud.playerList(header, footer, players, latency)
}

type Preview = ReturnType<typeof render>
export function exampleHud(
  { config, returning, items, tracks, main, rotation, customValues }: Preview,
  frame: number,
  progress = 0.7,
  online?: number,
  time = items[frame % items.length].startMilliseconds,
) {
  const hud = new HudPreview()
  const resolve = (template: string) => {
    if (rotation && template.includes(rotation.expression)) {
      const ms = time % rotation.items.at(-1)!.endMilliseconds!
      const current = rotation.items.find((item) => ms < item.endMilliseconds!)!
      template = template.replaceAll(rotation.expression, () => current.text)
    }
    return sample(
      template
        .replaceAll(main, () => items[frame % items.length].text)
        .replace(/\$\{([a-z-]+)\}/g, (token, key) => tracks[key]?.items[frame]?.text ?? token),
      returning,
      online,
    )
  }
  if ("rows" in config)
    previewSidebar(
      hud,
      resolve(config.title),
      config.rows.map(({ text, value }) => ({ text: resolve(text), value: resolve(value ?? "") })),
      time,
      customValues,
    )
  else if ("bars" in config) {
    const bar = Object.values(config.bars)[0]
    hud.bossBar(
      resolve(bar.text),
      typeof bar.progress === "number" ? bar.progress / 100 : progress,
      resolve(bar.color),
      bar.style,
    )
  } else if ("header" in config) roster(hud, resolve(config.header), resolve(config.footer))
  else if ("text" in config) hud.actionbar(resolve(config.text))
  else if ("countdowns" in config) {
    const end = config.countdowns.event.onComplete
    hud.welcome(resolve(end.title), resolve(end.subtitle))
  } else {
    const greeting =
      "messages" in config
        ? config.messages.event
        : returning
          ? config
          : { ...config, ...config.firstJoin }
    hud.welcome(resolve(greeting.title), resolve(greeting.subtitle))
  }
  return hud
}
