import { expect, test, type Page } from "@playwright/test"

type Entry = { component: string; label?: string; offPage?: boolean }
type Step = { ref: string; action: string; args?: unknown[] }
type Result = { ok: boolean; error?: { message: string } }
type Tool = { name: string; execute: (input: object) => Promise<unknown> }
declare global {
  interface Window {
    __UI_SDK_STRICT__: boolean
    sdkTools: Record<string, Tool>
  }
}

test.beforeEach(async ({ page }) => {
  await page.addInitScript(() => {
    window.__UI_SDK_STRICT__ = true
    window.sdkTools = {}
    Object.defineProperty(document, "modelContext", {
      value: {
        registerTool: async (tool: Tool) => {
          window.sdkTools[tool.name] = tool
        },
      },
    })
  })
})
async function snapshot(page: Page) {
  await page.waitForFunction(() => !!window.sdkTools.snapshot)
  const entries = await page.evaluate(
    async () => (await window.sdkTools.snapshot.execute({})) as Entry[],
  )
  const controls = entries.filter(
    (item) => !item.offPage && !["closed", "more"].includes(item.component),
  )
  for (const control of controls) expect(control.label, JSON.stringify(control)).toBeTruthy()
  const labels = controls.map((entry) => entry.label)
  expect(new Set(labels).size, labels.join(", ")).toBe(labels.length)
  return labels
}
async function act(page: Page, ...steps: Step[]) {
  return page.evaluate(
    async (steps) => (await window.sdkTools.act.execute({ steps })) as Result,
    steps,
  )
}
async function run(page: Page, ...steps: Step[]) {
  const result = await act(page, ...steps)
  expect(result.ok, result.error?.message).toBe(true)
}
const set = (ref: string, value: string | number) => ({ ref, action: "setValue", args: [value] })
const press = (ref: string, ...args: string[]) => ({ ref, action: "press", args })
test("SDK snapshots name each interface, including Playground and reference controls", async ({
  page,
}) => {
  const pages: Record<string, string[]> = {
    "/": [
      "Story moments",
      "Story position",
      "Player visit",
      "Sidebar layout",
      "Location details",
      "Time remaining",
      "Footer announcement",
    ],
    "/download/": ["Release channel", "Version"],
    "/ai/": ["Player visit", "Copy prompt", "Copy example"],
    "/performance/": ["Players and workload"],
    "/developers/": ["Build tool for Bukkit API dependency"],
    "/developers/bukkit-service/": ["Language for Bukkit service"],
    "/developers/actionbar/": ["Language for XP Actionbar"],
    "/developers/messages/": ["Copy config.yml"],
    "/showcase/": [
      "Server designs",
      "Server name",
      "Download setup",
      "Gameplay",
      "Built-in animations",
      "Play gallery",
    ],
    "/docs/": ["Search TitleManager"],
    "/docs/server/": ["Minecraft version", "Preview a display"],
    "/docs/troubleshooting/": ["No welcome after joining"],
    "/reference/": ["Filter settings and examples"],
    "/reference/scoreboard/": ["Filter scoreboard.yml", "Play preview of scoreboard.yml"],
    "/playground/": [
      "Feature",
      "Title",
      "Player visit",
      "Bold",
      "Italic",
      "Underline",
      "Animation",
      "Color interpolation",
      "Gradient stop 1",
      "Preview position",
      "Play animation",
    ],
  }
  for (const [path, labels] of Object.entries(pages)) {
    await page.goto(path)
    const actual = await snapshot(page)
    expect(
      actual.filter((label) =>
        /^(Clear local|Save locally|Restore$|Delete draft|Reset)/.test(label ?? ""),
      ),
      path,
    ).toEqual([])
    const search = /^\/(docs|developers|reference)\//.test(path)
      ? "Search TitleManager"
      : "Search site"
    expect(actual, path).toEqual(expect.arrayContaining([search, "Switch theme", ...labels]))
  }
})

test("SDK agents can fold one documentation group without hiding the others", async ({ page }) => {
  await page.goto("/docs/server/")
  expect(await snapshot(page)).toContain("Documentation sections")
  const contents = page.locator("#contents")
  const admin = contents.getByRole("link", { name: "Install and verify" })
  await expect(admin).toBeVisible()
  await run(page, { ref: "Documentation sections", action: "close", args: ["/docs/"] })
  await expect(admin).toBeHidden()
  await expect(contents.getByRole("link", { name: "Build setup" })).toBeVisible()
  await run(page, { ref: "Documentation sections", action: "open", args: ["/docs/"] })
  await expect(admin).toBeVisible()
})

test("SDK display selection updates the icon and keeps the text label", async ({ page }) => {
  await page.goto("/docs/server/")
  await snapshot(page)
  const display = page.getByRole("combobox", { name: "Preview a display" })
  await expect(display).toHaveText("Title")
  await expect(display.locator('svg[data-icon="lucide:type"]')).toBeVisible()
  await run(page, set("Preview a display", "Boss bar"))
  await expect(display).toHaveText("Boss bar")
  await expect(display.locator('svg[data-icon="tm:boss-bar"]')).toBeVisible()
  await expect(page.locator("[data-display=hunt] .mc-boss")).toBeVisible()
})

test("SDK agent actions change the five Minecraft previews", async ({ page }) => {
  await page.goto("/")
  await snapshot(page)
  await run(
    page,
    press("Story moments", "Sidebar"),
    set("Player visit", "Alex returns"),
    set("Sidebar layout", "Arena"),
    set("Location details", "Direction"),
    set("Time remaining", 12),
    set("Footer announcement", "Build contest at sunset"),
  )
  await expect(page.locator("#hud .mc-sidebar")).toBeVisible()
  await expect(page.locator("#welcome .mc-subtitle")).toContainText("Alex")
  await expect(page.locator("#sidebar .mc-sidebar")).toContainText("Crystal Arena")
  await expect(page.locator("#hint .mc-action")).toContainText("Northeast")
  await expect(page.locator("#hunt [role=progressbar]")).toHaveAttribute("aria-valuenow", "20")
  await expect(page.locator("#list .mc-list")).toContainText("Build contest at sunset")
})

test("SDK edits reach rendered files without writing a local draft", async ({ page }) => {
  await page.goto("/playground/")
  await snapshot(page)
  await run(page, set("Feature", "Sidebar"))
  await snapshot(page)
  await run(
    page,
    set("Heading", "Moon Lake"),
    set("Step time (ticks)", 7),
    set("Gradient stop 1", "#ff0000"),
    set("Animation", "Pulse"),
    { ref: "Italic", action: "setChecked", args: [true] },
  )
  await expect(page.locator("#scene .mc-sidebar")).toContainText("Moon Lake")
  await expect(page.locator("#yaml")).toContainText("${pulse:[ticks=7,colors=#ff0000/")
  await expect(page.getByLabel("Edit color 1", { exact: true })).toHaveValue("#ff0000")
  await expect(page.locator("#italic")).toBeChecked()
  expect(await page.evaluate(() => localStorage.getItem("tm-draft"))).toBeNull()
})

test("SDK fields and popovers work by keyboard", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto("/playground/")
  await page.locator("#burger").press("Enter")
  await expect(page.locator("#mobile-menu")).toBeVisible()
  await page.keyboard.press("Escape")
  await expect(page.locator("#burger")).toBeFocused()
  for (const name of ["Bold", "Italic", "Underline"]) {
    const checkbox = page.getByRole("checkbox", { name })
    await checkbox.press("Space")
    await expect(checkbox).toBeChecked()
    await checkbox.press("Space")
    await expect(checkbox).not.toBeChecked()
  }
})

test("segmented controls follow radio navigation in both directions", async ({ page }) => {
  await page.goto("/#welcome")
  const group = page.getByRole("radiogroup", { name: "Player visit" })
  const initial = group.getByRole("radio", { name: "Steve joins" })
  await expect(group.locator('[tabindex="0"]')).toHaveCount(1)
  await initial.press("ArrowRight")
  await expect(page.locator("#welcome .mc-subtitle")).toContainText("Alex")
  await page.keyboard.press("ArrowLeft")
  await expect(initial).toBeChecked()
  await page.evaluate(() => (document.documentElement.dir = "rtl"))
  await page.locator("#hint").scrollIntoViewIfNeeded()
  const locationControls = page.getByRole("radiogroup", { name: "Location details" })
  await locationControls.getByRole("radio", { name: "Biome" }).press("ArrowLeft")
  await expect(locationControls.getByRole("radio", { name: "Coords" })).toBeChecked()
  await expect(page.locator("#hint .mc-action")).toContainText("128, 72, -46")
})

test("Showcase exposes name validation through the SDK", async ({ page }) => {
  await page.goto("/showcase/")
  await snapshot(page)
  await expect(page.locator("#file, #source, [data-copy]")).toHaveCount(0)
  await run(page, set("Server name", "<invalid>"))
  await expect(page.locator("#name")).toHaveAttribute("aria-invalid", "true")
  await expect(page.locator("#warning")).toBeVisible()
  await expect(page.locator("#zip")).toBeDisabled()
  await page.locator('[data-design="Minigames"]').click()
  await expect(page.locator("#name")).toHaveValue("<invalid>")
  await expect(page.locator("#zip")).toBeDisabled()
  await expect(page.locator("#showcase .mc-title")).toHaveText("Minigames")
  await run(page, set("Server name", "Birch Creek"))
  await expect(page.locator("#warning")).toBeHidden()
  await expect(page.locator("#zip")).toBeEnabled()
  await expect(page.locator("#showcase .mc-title")).toHaveText("Birch Creek")
})

test("stats charts and breakdowns have named SDK controls", async ({ page }) => {
  await page.route("https://bstats.org/api/v1/plugins/7318/charts/**", (route) =>
    route.fulfill({
      json: route.request().url().includes("maxElements")
        ? [[Date.now(), 25]]
        : [{ name: "Paper", y: 25 }],
    }),
  )
  await page.goto("/stats/")
  await expect(page.locator("#timeline")).toBeVisible()
  expect(await snapshot(page)).toEqual(
    expect.arrayContaining(["Time range", "Group servers by", "Inspect activity", "Refresh stats"]),
  )
})
