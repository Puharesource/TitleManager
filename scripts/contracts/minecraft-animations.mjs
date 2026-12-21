import {
  MinecraftAnimations, Placeholders, TextMode, TitleManagerCoreApi, runs,
} from "../../modules/core/build/dist/js/productionLibrary/TitleManager-modules-core.mjs"

const file = new URL("../../modules/bukkit/defaults/src/main/resources/DefaultAnimations/left-to-right.txt", import.meta.url)
const source = file.protocol === "file:"
  ? (await import("node:fs/promises")).readFile(file, "utf8")
  : fetch(file).then(response => response.text())

const files = new MinecraftAnimations(TextMode.MINIMESSAGE)
files.file("left-to-right", await source)
const inputs = new Placeholders().evaluate({}, [{name: "name", value: "Alice"}])
const header = files.compile("${left-to-right}", true)
const footer = files.compile("<gold>${text_write:%{name}}</gold>", true, inputs)
const light = runs(header.frameAt(1100).content)
if (light[0].text !== "---------" || light[1].style.color !== "aqua") throw Error("Wrong highlight")
const name = runs(footer.frameAt(1100).content)[0]
if (name.text !== "A" || name.style.color !== "gold") throw Error("Wrong reveal")
if (header.frameAt(2100).remainingMillis !== 250) throw Error("Missed restart")
const legacy = TitleManagerCoreApi.getInstance().createAnimationTimelineWithTimingScale("[4]Blue\nGold\n[2]Pink", 50)
if (legacy.frameAt(450).text !== "Pink" || legacy.frameAt(0).text !== "Blue") throw Error("Wrong seek")
const portrait = files.compile("${text_write:<head:%{name}:false>}", true, inputs)
const head = runs(portrait.frameAt(1000).content)[0].element
if (head?.source !== "Alice" || head.hat !== false) throw Error("Split or lost the player's head")

// An hour-long countdown requires an explicit budget. The last second and restart must survive.
let rejected = false
try {
  files.compile("${countdown:2001}", true)
} catch (error) {
  if (!error.message.includes("2000")) throw error
  rejected = true
}
if (!rejected) throw Error("Missing default countdown limit")
const longCountdown = new MinecraftAnimations(TextMode.LEGACY, undefined, 3600)
const hour = longCountdown.compile("${countdown:3600}", true)
if (hour.frameAt(3599999).content.plainText() !== "1" || hour.frameAt(3600000).content.plainText() !== "3600") {
  throw Error("Truncated countdown")
}
