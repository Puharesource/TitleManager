import { Animation, AnimationEngine, gradient, graphemes, InlineIcon, marquee, RichStyle, richText, runs, shine, typewriter } from "@titlemanager/animation"
import { Gradient } from "@titlemanager/color"

const stops = new Gradient(["#004400", "#ff4400"], "RGB")
const color = "#" + stops.sampleRgb(8 / 15).toString(16)
const key = new InlineIcon({ item: "key" }, "[key]")
const label = richText("e", RichStyle.empty().withColor(color).withBold(true), [
  richText("\u0301", RichStyle.empty().withBold(false)),
  richText("👩🏽‍💻"),
  richText("", undefined, [], key),
  richText("!"),
])
const engine = new AnimationEngine()
const owner = engine.owner()
owner.effect("quest:reveal", (content, step) => {
  const timeline = typewriter(content, step).prepare()
  return elapsed => timeline.frameAt(elapsed)
})
const reveal = engine.define("quest:reveal", label, 50)
owner.close()
engine.close()

const ribbon = richText("Go", RichStyle.empty().withBold(true), [
  richText("", undefined, [], key),
  richText("!"),
])
replay("typewriter", reveal)
replay("marquee", marquee(ribbon, 50, 3))
replay("shine", shine(ribbon, 50, RichStyle.empty().withColor("blue"), RichStyle.empty().withColor("gold")))
replay("gradient", gradient(ribbon, 50, ["#004400", color, "#ff4400"]))

function replay(name: string, definition: Animation) {
  const prepared = definition.prepare()
  const players = { 1000: prepared.startAt(1000), 1100: prepared.startAt(1100) }

  function sample(start: keyof typeof players, now: number) {
    const { content, remainingMillis } = players[start].frameAt(now)
    const spans = runs(content).map((run) => {
      const item = run.element === key ? key.value.item : run.text
      return [item, run.style.color, run.style.bold].join(":")
    })
    const line = [
      name,
      `${start}@${now}`,
      remainingMillis ?? "done",
      graphemes(content).length,
      content.plainText(),
      spans.join(","),
    ]
    const rowText = line.join("|")
    if (typeof document === "undefined") console.log(rowText)
    else document.body.append(rowText + "\n")
  }

  sample(1000, 1000)
  sample(1000, 1173)
  sample(1100, 1173)
  sample(1000, 1100)
  players[1000].close()
  sample(1100, 1300)
  players[1100].close()
}
