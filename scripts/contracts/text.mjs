import { InlineIcon, RichStyle, richText, runs, styleGraphemes } from "../../engine/text/build/dist/js/productionLibrary/TitleManager-engine-text.mjs"

const font = "Guild Hall 12pt"
const icon = new InlineIcon({ guild: 27 }, "[Sun]")
const label = richText("e", RichStyle.empty().withFont(font), [
  richText("\u0301"), richText("", undefined, [], icon), richText("!")
])
const frame = styleGraphemes(label.truncate(2), (i, style) => style.withBold(i === 1))
if (frame.plainText() !== "e\u0301[Sun]") throw new Error("Broken grapheme boundary")
const badge = runs(frame).at(-1)
if (badge.element !== icon || badge.style.font !== font || !badge.style.bold) {
  throw new Error("Lost icon or inherited style")
}
