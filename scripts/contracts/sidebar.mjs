import { Content, Placeholders, SidebarDefinition, richText }
  from "../../minecraft/sidebar/build/dist/js/productionLibrary/TitleManager-minecraft-sidebar.mjs"

const label = text => new Content(() => ({ content: richText(text) }))
const inputs = new Placeholders().evaluate("Alice")
const design = new SidebarDefinition(label("Legacy"), [{ text: label("End") }, { text: label("Top") }], true)
const state = design.frameAt(0, inputs, true)
if (state.row(0).text.plainText() !== "Top" || state.row(0).value.plainText() !== "1") {
  throw new Error("Expected top row with its visible score")
}
