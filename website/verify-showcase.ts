import assert from "node:assert/strict"
import { shippedIndex } from "./src/lib/content"
import { createHash } from "node:crypto"
import { mkdirSync } from "node:fs"
import { dirname, resolve } from "node:path"

const output = resolve(Bun.argv[2] ?? "build/showcase")
mkdirSync(dirname(output), { recursive: true })
process.chdir(import.meta.dir)
await import("./verify-hud-assets")
const result = Bun.spawnSync({
  cmd: [
    process.platform === "win32" ? "gradlew.bat" : "./gradlew",
    "--offline",
    "--no-scan",
    "--max-workers=2",
    "--quiet",
    ":testing:hud-simulation:recordShowcase",
    "-PshowcaseOutput=" + output,
  ],
  cwd: "..",
  stdout: "inherit",
  stderr: "inherit",
})
assert.equal(result.exitCode, 0)
const workload: Record<string, string> = await Bun.file(output + "/workload.json").json()
const frames: Record<string, unknown>[] = await Bun.file(output + "/frames.json").json()
const packets = await Bun.file(output + "/packets.json").text()
const scenario = await Bun.file("../testing/hud-simulation/capture/skyhaven.json").json()
const sha = (source: string) => createHash("sha256").update(source).digest("hex")

// Most fields stay the same between ticks. Store each distinct value once.
const tracks = Object.fromEntries(
  [...new Set(frames.flatMap(Object.keys))].map((key) => {
    const values: string[] = []
    const ticks = frames.map((frame) => {
      if (!(key in frame)) return -1
      const value = JSON.stringify(frame[key])
      const index = values.indexOf(value)
      return index === -1 ? values.push(value) - 1 : index
    })
    return [key, { ticks, values: values.map((value) => JSON.parse(value)) }]
  }),
)
const recording =
  JSON.stringify({
    files: Object.keys(workload),
    workload: sha(JSON.stringify(workload)),
    scenario,
    packets: sha(packets),
    tracks,
  }) + "\n"
const file = "vendor/skyhaven.json"
if (Bun.argv[3] === "--write") await Bun.write(file, recording)
assert(
  (await Bun.file(file).text()) === recording,
  "Stale Showcase. Review the changes and regenerate with --write.",
)

// Compare the downloaded settings with a fresh installation through the exact same tick.
await import("./prepare")
const { designFiles } = await import("./src/lib/designs")
const { shippedFrame, shippedName, sampleTick } = await import("./src/lib/shipped")
for (const [tick, frame] of frames.entries()) assert.deepEqual(shippedFrame(tick), frame)
const downloaded = designFiles(shippedIndex, shippedName)
assert.deepEqual(downloaded, workload)
for (const [file, contents] of Object.entries(downloaded))
  await Bun.write(output + "/design/" + file, contents)
const folder = output + "/marketplace"
const version = "1.20.4"
const args = [
  output + "/design",
  "../testing/hud-simulation/capture/skyhaven.json",
  "Alice",
  version,
  version,
  String(sampleTick),
]
const capture = Bun.spawnSync(["bun", "capture.ts", ...args, folder], {
  stdout: "inherit",
  stderr: "inherit",
})
assert.equal(capture.exitCode, 0)
const stream = await Bun.file(folder + "/packets.json").json()
assert.deepEqual(
  stream.packets,
  JSON.parse(packets).packets.filter((p: { tick: number }) => p.tick <= sampleTick),
)
assert.deepEqual(shippedFrame(sampleTick), await Bun.file(folder + "/frame.json").json())
const { captureFrame } = await import("./capture-page")
const website = await captureFrame(shippedFrame(sampleTick))
await Bun.write(folder + "/website.png", website)
assert(
  website.equals(await Bun.file(folder + "/frame.png").bytes()),
  "Marketplace frame differs from browser sample",
)
const revision = Bun.spawnSync(["git", "rev-parse", "HEAD"]).stdout.toString().trim()
await Bun.write(
  folder + "/evidence.txt",
  `Simulated at ${revision}
bun website/verify-showcase.ts NEW_DIRECTORY
Scenario testing/hud-simulation/capture/skyhaven.json, Alice, server and client ${version}, tick ${sampleTick}
Chromium 1280×720, device scale 1, reduced motion, valley.svg, bundled Minecraft fonts, Player list open
${stream.packets.length} packets through tick ${sampleTick}, including both recipients. See packets.json.
`,
)
