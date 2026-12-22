import {
  InlineObject, MinecraftText, TextMode, richText, runs
} from "../../minecraft/formatting/build/dist/js/productionLibrary/TitleManager-minecraft-formatting.mjs"

const formatter = MinecraftText.getInstance()
const message = formatter.parse("<gold><tm_0><icon:key>!", TextMode.MINIMESSAGE, [richText("<red>&a")])
const [value, icon, end] = runs(message)
if (value.text !== "<red>&a" || value.style.color !== "gold" || end.style.color !== "gold")
  throw Error("Injected text changed the style")
if (!(icon.element instanceof InlineObject.NamedIcon) || icon.element.name !== "key")
  throw Error("Named icon lost before rendering")
