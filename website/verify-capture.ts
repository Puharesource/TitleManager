import assert from "node:assert/strict"
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs"
import { tmpdir } from "node:os"
import { join } from "node:path"

const sample = "../testing/hud-simulation/capture"
const folder = mkdtempSync(join(tmpdir(), "hud capture "))
function capture(player: string, label: string, design = sample + "/design") {
  const output = join(folder, label)
  const result = Bun.spawnSync({
    cmd: [
      "bun",
      "capture.ts",
      design,
      sample + "/two-players.json",
      player,
      "1.20.4",
      "1.20.4",
      "7",
      output,
    ],
    cwd: import.meta.dir,
  })
  return { output, code: result.exitCode, log: result.stderr.toString() }
}

try {
  const frames = ["Alice", "Bob", "Alice"].map((recipient, index) => {
    const { output, code, log } = capture(recipient, String(index))
    assert.equal(code, 0, log)
    const png = readFileSync(join(output, "frame.png"))
    assert.equal(png.toString("hex", 0, 8), "89504e470d0a1a0a")
    assert.equal(png.readUInt32BE(16), 1280)
    assert.equal(png.readUInt32BE(20), 720)
    return png
  })
  assert(!frames[0].equals(frames[1]), "Changing the selected recipient must change the screenshot")
  assert(frames[0].equals(frames[2]), "Replaying Alice must reproduce her screenshot")
  const bad = join(folder, "broken")
  mkdirSync(bad)
  writeFileSync(join(bad, "sidebar.yml"), "rows: ['${missing}']")
  const failed = capture("Alice", "invalid", bad)
  assert.notEqual(failed.code, 0)
  assert.match(readFileSync(join(failed.output, "diagnostics.json"), "utf8"), /animation\.missing/)
  for (const artifact of ["frame.png", "frame.json", "packets.json"]) {
    assert(!existsSync(join(failed.output, artifact)))
  }
} finally {
  rmSync(folder, { recursive: true })
}
