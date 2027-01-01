import { test, expect } from "@playwright/test"
import { unzipSync } from "fflate"
import { execFileSync } from "node:child_process"
import { mkdirSync, readFileSync, writeFileSync } from "node:fs"
import { join } from "node:path"

// Normal website development does not need Java or a server simulation.
for (const [choice, heading] of [
  ["Classic", "Mining log"],
  ["Skyhaven", "Status"],
])
  test(`a customised ${choice} Showcase ZIP installs and replays on modern and legacy clients`, async ({
    page,
  }, testInfo) => {
    test.skip(process.env.TITLEMANAGER_SITE_BUILD !== "1", "Requires the release build")
    test.setTimeout(240_000)
    await page.goto("/showcase/?design=" + choice)
    await page.locator("#name").fill("North Star")
    const pending = page.waitForEvent("download")
    await page.locator("#zip").click()
    const files = unzipSync(readFileSync(await (await pending).path()))
    const design = testInfo.outputPath("design")
    mkdirSync(join(design, "animations"), { recursive: true })
    for (const [path, bytes] of Object.entries(files)) {
      expect(path).toMatch(/^(?:[\w-]+\.yml|animations\/[\w.-]+\.txt)$/)
      writeFileSync(join(design, path), bytes)
    }
    for (const version of ["1.20.4", "1.8.8"]) {
      const output = testInfo.outputPath(version)
      execFileSync("../gradlew", [
        "-p",
        "..",
        "--offline",
        "--max-workers=2",
        "--quiet",
        ":testing:hud-simulation:captureHud",
        "-Pcapture.design=" + design,
        "-Pcapture.scenario=" + join(process.cwd(), "../testing/hud-simulation/capture/steve.json"),
        "-Pcapture.recipient=Steve",
        "-Pcapture.server=" + version,
        "-Pcapture.client=" + version,
        "-Pcapture.tick=40",
        "-Pcapture.output=" + output,
      ])
      const frame = JSON.parse(readFileSync(join(output, "frame.json"), "utf8"))
      expect(frame.title.replace(/§./g, "")).toContain("North Star")
      expect(frame.subtitle).toContain("Steve")
      expect(frame.sidebar.title.replace(/§./g, "")).toContain(heading)
    }
  })
