import assert from "node:assert/strict"
import type { Page } from "@playwright/test"
import { mkdirSync, readFileSync } from "node:fs"
import { resolve } from "node:path"
import { captureScreenshot } from "./capture-page"

// Check actual glyphs. A successful font request alone can still leave text in a system font.
async function checkFonts(page: Page, modern: boolean) {
  const session = await page.context().newCDPSession(page)
  await session.send("DOM.enable")
  await session.send("CSS.enable")
  const { root } = await session.send("DOM.getDocument")
  async function glyphs(selector: string) {
    const { nodeId } = await session.send("DOM.querySelector", {
      nodeId: root.nodeId,
      selector: ".mc-sidebar > " + selector,
    })
    const { fonts } = await session.send("CSS.getPlatformFontsForNode", { nodeId })
    return fonts.map((font) => [
      font.isCustomFont ? font.postScriptName : "fallback",
      font.glyphCount,
    ])
  }
  assert.deepEqual(await glyphs("div:first-child > span"), [["Minecraft-Bold", 8]])
  assert.deepEqual(await glyphs("div:nth-child(3) > span > span"), [["Minecraft", modern ? 7 : 12]])
  if (modern) {
    const rank = await glyphs("div:last-child span span")
    assert(
      rank.some(([face, count]) => face === "fallback" && count === 1),
      "Expected one missing-texture glyph",
    )
  }
}

const output = resolve(Bun.argv[2] ?? "build/hud-frames")
process.chdir(import.meta.dir)
mkdirSync(output)
const sample = "../testing/hud-simulation/capture/"
const revision = Bun.spawnSync(["git", "rev-parse", "HEAD"]).stdout.toString().trim()
assert.match(revision, /^[a-f0-9]{40}$/)
for (const version of ["1.21.11", "1.21.5"]) {
  const modern = version === "1.21.11"
  const folder = output + "/" + version
  const args = [sample + "sidebar", sample + "steve.json", "Steve", version, version, "7"]
  const result = Bun.spawnSync(["bun", "capture.ts", ...args, folder], {
    stdout: "inherit",
    stderr: "inherit",
  })
  assert.equal(result.exitCode, 0)
  const simulated = readFileSync(folder + "/frame.png")
  const { guideDraft } = await import("./src/lib/guide-examples")
  const { render } = await import("./src/lib/examples")
  const { exampleHud } = await import("./src/lib/example-hud")
  const draft = guideDraft("sidebar")
  draft.motion = "Still"
  draft.feature!.rows.push({ text: "□ Rank", value: "" })
  const guide = exampleHud(render(draft), 0, 0.7, 1)
  const rows = modern
    ? guide.rows!
    : [
        "Steve &fSteve",
        "Heart Health",
        "Experience bottle Level",
        "Emerald Online",
        "Diamond &bOverworld",
        "VIP Rank",
      ]
  const website = await captureScreenshot(
    async (page) => {
      await page.evaluate(
        async ({ title, rows, values }) => {
          const { HudPreview, drawHud }: typeof import("./src/lib/hud") = await import(
            new URL("/hud.js", location.href).href
          )
          const hud = new HudPreview()
          hud.sidebar(title, rows, values)
          drawHud(document.querySelector<HTMLElement>(".minecraft")!, hud)
        },
        { title: guide.boardTitle!, rows, values: guide.rowValues! },
      )
    },
    async (page) => {
      const board = page.locator(".mc-sidebar")
      const box = await board.boundingBox()
      assert(
        box &&
          box.x > 0 &&
          Math.abs(box.x + box.width - 1275) < 1 &&
          Math.abs(box.y - 143) < 1 &&
          Math.abs(box.height - 298) < 1,
        "Sidebar position or row spacing changed",
      )
      await checkFonts(page, modern)
      assert.deepEqual(await board.locator(":scope > div").allTextContents(), [
        "Survival",
        modern ? " Steve28 ms" : "Steve Steve28 ms",
        modern ? " Health18/20" : "Heart Health18/20",
        modern ? " Level32" : "Experience bottle Level32",
        modern ? " Online1" : "Emerald Online1",
        modern ? " Overworld" : "Diamond Overworld",
        modern ? "□ Rank" : "VIP Rank",
      ])
      const sprites = await board
        .locator("img")
        .evaluateAll((images) => images.map((image) => image.getAttribute("src")))
      assert.deepEqual(
        sprites,
        modern
          ? [
              "/minecraft/particle/heart.png",
              "/minecraft/item/experience_bottle.png",
              "/minecraft/item/emerald.png",
              "/minecraft/item/diamond.png",
            ]
          : [],
      )
    },
  )
  await Bun.write(folder + "/website.png", website)
  await Bun.write(
    folder + "/evidence.txt",
    `Simulated at ${revision}\ncd website && bun capture.ts ${args.join(" ")} NEW_DIRECTORY\nChromium 1280×720, device scale 1, reduced motion, valley.svg, bundled Minecraft fonts, Player list closed\n`,
  )
  assert(website.equals(simulated), "HUD mismatch: compare frame.png with website.png in " + folder)
}
