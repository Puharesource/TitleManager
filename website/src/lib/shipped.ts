import { tracks } from "../../vendor/skyhaven.json"
import type { drawFrame } from "./hud"
import type { HudRun } from "./engine"

type Frame = Parameters<typeof drawFrame>[1]
export const shippedName = tracks.playerList.values
  .find((list) => list.headerRuns)!
  .headerRuns!.map((run) => run.text)
  .join("")
export const sampleTick = 34

// Preserve the recorded styling across a different number of characters.
// Edited previews illustrate the colours. The downloaded YAML runs the real animation.
function rename(runs: HudRun[], name: string) {
  const styles = runs.flatMap((run) => Array.from(run.text, () => run))
  return Array.from(name).map((text, i, chars) => ({
    ...styles[Math.floor((i * styles.length) / chars.length)],
    text,
  }))
}

export function shippedFrame(tick: number, name = shippedName) {
  const index = tick % tracks.title.ticks.length
  const field = <T>(track: { ticks: number[]; values: T[] }) => track.values[track.ticks[index]]
  const frame: Frame = {
    title: field(tracks.title),
    subtitle: field(tracks.subtitle),
    opacity: field(tracks.opacity),
    action: field(tracks.action),
    actionOpacity: field(tracks.actionOpacity),
    sidebar: field(tracks.sidebar),
    bars: field(tracks.bars),
    playerList: field(tracks.playerList),
  }
  const titleRuns = field(tracks.titleRuns)
  const subtitleRuns = field(tracks.subtitleRuns)
  const actionRuns = field(tracks.actionRuns)
  if (titleRuns) frame.titleRuns = titleRuns
  if (subtitleRuns) frame.subtitleRuns = subtitleRuns
  if (actionRuns) frame.actionRuns = actionRuns
  if (name !== shippedName) {
    if (frame.titleRuns) {
      frame.title = name
      frame.titleRuns = rename(frame.titleRuns, name)
    }
    const list = frame.playerList
    if (list?.headerRuns)
      frame.playerList = { ...list, header: name, headerRuns: rename(list.headerRuns, name) }
  }
  return frame
}
