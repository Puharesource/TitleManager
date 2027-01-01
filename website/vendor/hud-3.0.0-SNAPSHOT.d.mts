import type { TitleManagerCoreApi } from "./core-3.0.0-SNAPSHOT.mjs"
export { Gradient, NamedGradient, parseColorRgb } from "./core-3.0.0-SNAPSHOT.mjs"
export const core: ReturnType<typeof TitleManagerCoreApi.getInstance>
export function previewAnimation(
  text: string,
  colors: string[],
  space: string,
  motion: string,
  ticks: number,
  format: string,
  splitAt?: number,
): string
export class HudPreview {
  welcome(title: string, subtitle: string): void
  actionbar(text: string): void
  sidebar(title: string, rows: string[], values?: string[]): void
  bossBar(text: string, progress: number, color: string, style?: string): void
  playerList(header: string, footer: string, names: string[], latency: Int32Array): void
  readonly title: string | null
  readonly subtitle: string | null
  readonly action: string | null
  readonly boardTitle: string | null
  readonly rowValues: string[] | null
  readonly rows: string[] | null
  readonly barText: string | null
  readonly barColor: string | null
  readonly barSegments: number | null
  readonly progress: number | null
  readonly header: string | null
  readonly footer: string | null
  readonly players: string[] | null
  readonly ping: Int32Array | null
}
