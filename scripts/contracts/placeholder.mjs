import {
  Placeholders, mapPlaceholder, placeholder, richText, RichStyle
} from "../../engine/placeholder/build/dist/js/productionLibrary/TitleManager-engine-placeholder.mjs"

const expected = richText("Council", RichStyle.empty().withItalic(true))
const registry = new Placeholders()
  .provider("game:role", (recipient, group) => group === "guild" ? recipient.role : null)
  .alias("badge", placeholder("game:role", "guild"))
const viewer = registry.evaluate({role: expected}, [{name: "name", value: "<red>%{badge}"}])
if (viewer.display(placeholder("badge")) !== expected) throw new Error("Lost structured text")
if (viewer.display(placeholder("name")).plainText() !== "<red>%{badge}") throw new Error("Reparsed name")
const level = mapPlaceholder(placeholder("level").orElse(20), value => value + 1)
if (viewer.value(level) !== 21) throw new Error("Missing level bonus")
