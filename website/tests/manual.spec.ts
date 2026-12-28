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
  await page.goto("/manual/web-viewer/#review-an-ai-proposal")
  await expect(page.locator("#review-an-ai-proposal")).toBeInViewport()
  await expect(page.getByRole("link", { name: /Open the Ravenhold sample/ })).toHaveAttribute(
    "href",
    "/hud-preview/",
  )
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
