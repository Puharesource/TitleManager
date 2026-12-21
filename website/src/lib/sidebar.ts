import {
  Content,
  Placeholders,
  richText,
  SidebarDefinition,
  type SidebarState,
} from "@titlemanager/sidebar"
import type { HudPreview } from "./example-hud"

// Keep markup intact until the HUD renderer applies the example's text format.
export function previewSidebar(
  hud: HudPreview,
  title: string,
  rows: { text: string; value?: string }[],
  elapsed: number,
  customValues: boolean,
  legacy = false,
) {
  const field = (text: string) => new Content(() => ({ content: richText(text) }))
  const design = new SidebarDefinition(
    field(title),
    rows.map(({ text, value }) => ({ text: field(text), value: value ? field(value) : null })),
    legacy,
  )
  const inputs = new Placeholders<string>().evaluate("Steve")
  showSidebar(hud, design.frameAt(elapsed, inputs, customValues))
}

export function showSidebar(hud: HudPreview, state: SidebarState) {
  const rows = Array.from({ length: state.rowCount }, (_, index) => state.row(index))
  hud.sidebar(
    state.heading.plainText(),
    rows.map((row) => row.text.plainText()),
    rows.map((row) => (row.value ? (row.custom ? "" : "&c") + row.value.plainText() : "")),
  )
}
