import { Gradient, richText, typewriter } from "@titlemanager/engine"

const gradient = new Gradient(["#004400", "#ff4400"], "RGB")
const label = "Key " + gradient.sampleRgb(8 / 15).toString(16)
const frame = typewriter(richText(label), 50).frameAt(473)
if (frame.content.plainText() !== "Key 88440" || frame.remainingMillis !== 27) {
  throw new Error("Unexpected frame")
}
