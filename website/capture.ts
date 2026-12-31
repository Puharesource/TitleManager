import { captureScreenshot } from "./capture-page"
import { resolve } from "node:path"
import type { drawFrame } from "./src/lib/hud"

const args = Bun.argv.slice(2)
if (args.length !== 7) {
  throw Error(
    "Usage: bun website/capture.ts DESIGN SCENARIO RECIPIENT SERVER CLIENT TICK NEW_OUTPUT_DIRECTORY",
  )
}
const [design, scenario, recipient, server, client, tick, folder] = args
const output = resolve(folder)
const options = {
  design: resolve(design),
  scenario: resolve(scenario),
  recipient,
  server,
  client,
  tick,
  output,
}
process.chdir(import.meta.dir)
const result = Bun.spawnSync({
  cmd: [
    process.platform === "win32" ? "gradlew.bat" : "./gradlew",
    "--offline",
    "--no-scan",
    "--max-workers=2",
    "--quiet",
    ":testing:hud-simulation:captureHud",
    ...Object.entries(options).map(([key, value]) => `-Pcapture.${key}=${value}`),
  ],
  cwd: "..",
  stdout: "inherit",
  stderr: "inherit",
})
if (result.exitCode !== 0) process.exit(result.exitCode)

await import("./prepare")
const frame: Parameters<typeof drawFrame>[1] = await Bun.file(output + "/frame.json").json()

const png = await captureScreenshot(async (page) => {
  await page.evaluate(async (state) => {
    const { drawFrame: draw }: typeof import("./src/lib/hud") = await import(
      new URL("/hud.js", location.href).href
    )
    draw(document.querySelector<HTMLElement>(".minecraft")!, state)
  }, frame)
})
await Bun.write(output + "/frame.png", png)
