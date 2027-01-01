import { readFileSync } from "node:fs"
import { expect, test } from "@playwright/test"

test("the manual can switch languages and keep links to individual sections", async ({ page }) => {
  await page.goto("/manual/getting-started/#dependency")
  const group = page.locator("[data-tabs]").first()
  await expect(group.locator("[data-tab='Gradle Kotlin DSL']")).toBeVisible()
  await group.getByText("Maven", { exact: true }).click()
  await expect(group.locator("[data-tab='Maven']")).toBeVisible()
  await expect(group.locator("[data-tab='Gradle Kotlin DSL']")).toBeHidden()
  await expect(page.getByRole("link", { name: "Link to Dependency", exact: true })).toHaveAttribute(
    "href",
    "#dependency",
  )
  await expect(group.locator("[data-tab='Maven'] button[data-copy]")).toBeVisible()
  await page.goto("/manual/configure-with-ai/#check-and-preview-the-files")
  await expect(page.locator("#check-and-preview-the-files")).toBeInViewport()
  await page.locator('main a[href="/showcase/"]').first().click()
  await expect(page.locator("#showcase .mc-title")).toBeVisible()
})

test("live animation previews and gradient controls hydrate with the shared core", async ({
  page,
}) => {
  await page.goto("/manual/animation-playground/")
  const animation = page.getByLabel("Animation text")
  await expect(page.locator("astro-island[ssr]")).toHaveCount(0)
  await animation.fill("Hello world")
  await expect(page.locator(".tm-animation-preview__output")).toHaveText("Hello world")
  await page.getByRole("button", { name: "Countdown", exact: true }).click()
  await expect(animation).toHaveValue("${countdown:10}")
  await page.getByLabel("Timing scale").fill("25")
  await expect(page.getByLabel("Timing scale")).toHaveValue("25")
  await page.goto("/manual/gradient-colors/")
  const palette = page.getByLabel("Palette")
  await palette.scrollIntoViewIfNeeded()
  await expect(page.locator(".tm-comparison__row")).toHaveCount(4)
  await expect(page.locator("astro-island[ssr]")).toHaveCount(0)
  await palette.selectOption({ label: "Across zero" })
  await expect(page.locator(".tm-comparison__stops")).toContainText("350")
})

test("copy the versioned prompt from the release guide on a narrow screen", async ({
  page,
  context,
}) => {
  await context.grantPermissions(["clipboard-read", "clipboard-write"])
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto("/manual/configure-with-ai/")
  await page.getByRole("button", { name: "Copy prompt" }).click()
  const prompt = await page.request.get("/hud-designer/titlemanager-hud-prompt.txt")
  await expect
    .poll(() => page.evaluate(() => navigator.clipboard.readText()))
    .toBe(await prompt.text())
  await expect(page.locator("body")).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
})

test("inspect and save an edited animation timeline with reduced motion", async ({ page }) => {
  await page.goto("/manual/animation-playground/")
  await expect(page.locator("astro-island[ssr]")).toHaveCount(0)
  const source = "[0;20;0]Before\n[0;20;0]After"
  await page.getByLabel("Animation text").fill(source)
  await page.getByLabel("Timing scale").fill("25")
  const output = page.locator(".tm-animation-preview__output")
  await expect(output).toHaveText("Before")
  const position = page.getByRole("slider", { name: "Position in milliseconds" })
  await expect(position).toHaveAttribute("max", "999", { timeout: 3000 })
  await position.fill("500")
  await expect(output).toHaveText("After")
  await page.getByRole("button", { name: "Restart" }).click()
  await expect(output).toHaveText("Before")
  await page.getByRole("button", { name: "Play", exact: true }).click()
  await page.getByRole("button", { name: "Pause", exact: true }).click()
  const pending = page.waitForEvent("download")
  await page.getByRole("link", { name: "Download timeline JSON" }).click()
  const data = readFileSync(await (await pending).path(), "utf8")
  expect(JSON.parse(data)).toMatchObject({
    text: source,
    timingScale: 25,
    frames: [{ text: "Before" }, { text: "After", startMilliseconds: 500 }],
  })
})

test("rebuild an imported timeline locally and respect the selected frame limit", async ({
  page,
}) => {
  await page.goto("/manual/animation-playground/")
  await expect(page.locator("astro-island[ssr]")).toHaveCount(0)
  const source = "[0;20;0]Before\n[0;20;0]After"
  await page.getByLabel("Import timeline JSON").setInputFiles(
    {
      name: "timeline.json",
      mimeType: "application/json",
      buffer: Buffer.from(
        JSON.stringify({ text: source, timingScale: 25, frames: [{ text: "Stale" }] }),
      ),
    },
    { timeout: 3000 },
  )
  await expect(page.getByLabel("Animation text")).toHaveValue(source)
  await expect(page.getByLabel("Timing scale")).toHaveValue("25")
  await expect(page.locator(".tm-animation-preview__output")).toHaveText("Before")
  await page.getByText("Preview safety limits", { exact: true }).click()
  await page.getByLabel("Maximum frames").fill("1")
  await expect(page.getByRole("link", { name: "Download timeline JSON" })).toHaveCount(0)
  await page.getByLabel("Maximum frames").fill("2")
  await expect(page.getByRole("link", { name: "Download timeline JSON" })).toBeVisible()
})
