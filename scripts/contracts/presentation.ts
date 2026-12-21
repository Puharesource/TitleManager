import { graphemes, InlineIcon, RichStyle, richText, runs, typewriter } from "@titlemanager/animation"
import { Gradient } from "@titlemanager/color"

const gradient = new Gradient(["#004400", "#ff4400"], "RGB")
const color = "#" + gradient.sampleRgb(8 / 15).toString(16)
const key = new InlineIcon({ item: "key" }, "[key]")
const label = richText("e", RichStyle.empty().withColor(color).withBold(true), [
  richText("\u0301", RichStyle.empty().withBold(false)),
  richText("👩🏽‍💻"),
  richText("", undefined, [], key),
  richText("!"),
])
const reveal = typewriter(label, 50).prepare()
const players = { 1000: reveal.startAt(1000), 1100: reveal.startAt(1100) }

function sample(start: keyof typeof players, now: number) {
  const { content, remainingMillis } = players[start].frameAt(now)
  const spans = runs(content).map((run) => {
    const item = run.element === key ? key.value.item : run.text
    return [item, run.style.color, run.style.bold].join(":")
  })
  const line = [
    `${start}@${now}`,
    remainingMillis ?? "done",
    graphemes(content).length,
    content.plainText(),
    spans.join(","),
  ]
  document.body.append(line.join("|") + "\n")
}

sample(1000, 1000)
sample(1000, 1173)
sample(1100, 1173)
sample(1000, 1100)
players[1000].close()
sample(1100, 1300)
players[1100].close()
