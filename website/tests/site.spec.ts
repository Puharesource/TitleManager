import { features } from "../src/lib/features"
import { scenarios } from "../src/lib/scenarios"
import type { UiSliderElement } from "@ui-sdk/web/slider"
import { test, expect, type Page } from "@playwright/test"
import { unzipSync, strFromU8 } from "fflate"
import { readFileSync } from "node:fs"
async function choose(page: Page, id: string, value: string) {
  const menu = page.locator("#" + id)
  await menu.locator("ui-select-trigger button").click()
  await menu.locator('ui-select-item[value="' + value + '"]').click()
  await expect(menu.locator("button")).toHaveAttribute("aria-expanded", "false")
}
test("story, search and theme", async ({ page }) => {
  await page.goto("/")
  await expect(page.getByLabel("Play story")).toBeVisible()
  await page
    .locator(".track")
    .getByRole("button", { name: /Boss bar/ })
    .click()
  await expect(page.locator("#hud .mc-boss [role=progressbar]")).toBeVisible()
  await page.getByRole("link", { name: "Open Playground", exact: true }).click()
  await expect(page).toHaveURL(/\/playground\/$/)
  await expect(page.locator("#scene .mc-title")).toBeVisible()
  await page.getByRole("button", { name: "Switch theme", pressed: false }).click()
  await expect(page.locator("html")).toHaveAttribute("data-theme", "light")
  await page.keyboard.press("/")
  await page.locator("#finder input").fill("tab list")
  await page.keyboard.press("Enter")
  await expect(page).toHaveURL(/feature=player-list/)
  await expect(page.locator("html")).toHaveAttribute("data-theme", "light")
})
test("the Rose key depresses without moving its hit area and remains keyboard accessible", async ({
  page,
}) => {
  await page.goto("/")
  const key = page.getByRole("link", { name: "Open Playground", exact: true })
  const face = () =>
    key.evaluate((el) => {
      const style = getComputedStyle(el, "::after")
      return [style.top, style.bottom, style.transitionDuration]
    })
  await key.hover()
  const bounds = await key.boundingBox()
  expect(await face()).toEqual(["0px", "4px", "0s"])
  await page.mouse.down()
  expect(await face()).toEqual(["3px", "1px", "0s"])
  expect(await key.boundingBox()).toEqual(bounds)
  await page.mouse.move(1, 1)
  await page.mouse.up()
  await page.getByLabel("Switch theme").click()
  await page.setViewportSize({ width: 320, height: 812 })
  const header = page.locator("header")
  const github = header.getByRole("link", { name: "TitleManager on GitHub" })
  await expect(github).toHaveAttribute("href", "https://github.com/Puharesource/TitleManager")
  await expect(github.locator('svg[data-icon="simple-icons:github"]')).toBeInViewport({ ratio: 1 })
  await page.keyboard.press("Tab")
  await expect(github).toBeFocused()
  const download = header.getByRole("link", { name: "Download" })
  await expect(download).toBeInViewport({ ratio: 1 })
  await page.keyboard.press("Tab")
  await expect(download).toBeFocused()
  await expect(download).toHaveCSS("outline-style", "solid")
  await page.keyboard.press("Enter")
  await expect(page).toHaveURL(/\/download\/$/)
})
test("preview, edit, invalid color and export", async ({ page }) => {
  await page.goto("/playground/")
  await expect(page.locator("#scene .mc-title")).toHaveText("TM Example Server")
  await page.locator("#message").fill("Test SMP")
  await page.getByLabel("Edit color 1", { exact: true }).fill("invalid")
  await expect(page.locator("#exports")).toBeHidden()
  await page.getByLabel("Edit color 1", { exact: true }).fill("oklch(0.8 0.1 155)")
  await expect(page.locator("#scene .mc-title")).toHaveText("Test SMP")
  const file = page.waitForEvent("download")
  await page.locator("#download").click()
  const downloaded = await file
  expect(downloaded.suggestedFilename()).toBe("welcome.yml")
  const yaml = readFileSync(await downloaded.path(), "utf8")
  expect(yaml).toEqual(await page.locator("#yaml").textContent())
  expect(yaml).toContain("${wave:[ticks=3,colors=")
  expect(yaml).toContain("]Test SMP}")
  expect(yaml).not.toMatch(/first-light|gem-cycle|animations\//)
  await expect(page.locator("#animation, #lines, #extras, #track-template")).toHaveCount(0)
})
test("retired lesson bookmarks open the corresponding Playground controls", async ({ page }) => {
  for (const [lesson, target, file] of [
    ["welcome", "feature=welcome", "welcome.yml"],
    ["return", "example=return", "welcome.yml"],
    ["animate", "example=animate", "welcome.yml"],
    ["sidebar", "feature=sidebar", "sidebar.yml"],
    ["announce", "feature=announcements", "announcements.yml"],
    ["countdown", "feature=countdown", "countdowns.yml"],
  ]) {
    await page.goto("/learn/" + lesson + "/")
    await expect(page).toHaveURL("/playground/?" + target)
    await expect(page.locator("#scene .mc-hotbar")).toBeVisible()
    await expect(page.locator("#filename")).toHaveText(file)
    if (lesson === "return")
      await expect(page.locator("#scene .mc-subtitle")).toHaveText("Welcome back, Alex!")
    if (lesson === "animate") await expect(page.locator("#yaml")).toContainText("${decode:")
  }
})
test("the Showcase download and HUD Designer share the shipped YAML", async ({ page }) => {
  await page.goto("/showcase/")
  await expect(page.locator("#name")).toHaveValue("Skyhaven")
  const pending = page.waitForEvent("download")
  await page.locator("#zip").click()
  const files = unzipSync(readFileSync(await (await pending).path()))
  const guide = await (await page.request.get("/ai/showcase.md")).text()
  expect(await (await page.request.get("/ai/docs.md")).text()).toContain("/ai/showcase.md")
  for (const name of ["config", "welcome", "sidebar", "player-list", "gradients", "placeholders"]) {
    const file = name + ".yml"
    const shipped = readFileSync(
      "../apps/bukkit-plugin/src/main/resources/DefaultConfigs/" + file,
      "utf8",
    )
    expect(strFromU8(files[file])).toBe(shipped)
    expect(guide).toContain(shipped.trimEnd())
  }
  expect(files["welcome-title.yml"]).toBeUndefined()
})

test("the sample replays the greeting and Tab tip and edits the server locally", async ({
  page,
}) => {
  await page.clock.install()
  await page.goto("/showcase/")
  await expect(page.getByText(/Sample data ·/)).toBeVisible()
  const hud = page.locator("#showcase")
  await expect(hud).toHaveAttribute("data-frame", "34")
  await expect(hud.locator(".mc-title")).toHaveText("Skyhaven")
  await expect(hud.locator(".mc-subtitle")).toHaveText("Welcome, Alice!")
  await expect(hud.locator(".mc-sidebar .score")).toHaveText(["Alice", "2", "12:34"])
  await expect(hud.locator(".mc-list .mc-head")).toHaveCount(2)
  await page.getByRole("button", { name: "Play preview" }).click()
  await page.clock.runFor(2050)
  await expect(hud.locator(".mc-action")).toHaveText("Press Tab for the player list")
  await expect(hud.locator(".mc-title")).toHaveCount(0)
  await page.getByRole("button", { name: "Pause preview" }).click()
  await page.context().setOffline(true)
  const name = 'North "Star": SMP'
  await page.locator("#name").fill(name)
  await expect(hud.locator(".mc-title")).toHaveText(name)
  await expect(hud.locator(".mc-list>div:first-child")).toHaveText(name)
  const pending = page.waitForEvent("download")
  await page.locator("#zip").click()
  const files = unzipSync(readFileSync(await (await pending).path()))
  const { parse } = await import("yaml")
  expect(parse(strFromU8(files["welcome.yml"])).variants.greeting.title).toContain(name)
  expect(parse(strFromU8(files["player-list.yml"])).header).toContain(name)
  expect(parse(strFromU8(files["placeholders.yml"])).aliases["server-label"]).toBe(name)
})

test("Showcase links use familiar server types and previous bookmarks still work", async ({
  page,
}) => {
  const names = ["Economy", "Skyblock", "KitPvP", "Survival", "Minigames", "Classic"]
  await page.goto("/")
  await expect(page.locator(".worlds a")).toHaveText(names)
  await page.locator(".worlds").getByRole("link", { name: "KitPvP" }).click()
  await expect(page).toHaveURL(/showcase\/\?design=KitPvP$/)
  await expect(page.locator("[data-design]")).toHaveText(["Skyhaven", ...names])
  await expect(page.locator("#name")).toHaveValue("KitPvP")
  await page.goto("/showcase/?design=Orbit")
  await expect(page.locator("#name")).toHaveValue("Minigames")
  await expect(page.locator("#showcase .mc-title")).toHaveText("Minigames")
  await page.getByRole("button", { name: "Survival", exact: true }).click()
  await expect(page).toHaveURL(/showcase\/\?design=Survival$/)
})
test("Showcase keeps a custom name in the HUD and download while switching designs", async ({
  page,
}) => {
  await page.goto("/showcase/?design=Economy")
  const name = page.locator("#name")
  await page.locator('[data-design="Survival"]').click()
  await expect(name).toHaveValue("Survival")
  await name.fill("North Star")
  for (const design of ["Classic", "KitPvP", "Skyblock", "Economy", "Survival", "Minigames"]) {
    await page.locator(`[data-design="${design}"]`).click()
    await expect(name).toHaveValue("North Star")
    await expect(page.locator("#showcase .mc-title")).toContainText("North Star")
    await expect(page.locator("#showcase .mc-list>div:first-child")).toContainText("North Star")
    await expect(page.locator("#showcase .mc-list .mc-head")).toHaveCount(10)
  }
  const file = page.waitForEvent("download")
  await page.locator("#zip").click()
  const zip = unzipSync(readFileSync(await (await file).path()))
  expect(strFromU8(zip["animations/portals.txt"])).toContain("North Star")
  expect(strFromU8(zip["animations/spotlight.txt"])).toContain("Sky Wars")
  await page.reload()
  await expect(name).toHaveValue("Minigames")
  await page.locator('[data-design="Classic"]').click()
  await expect(name).toHaveValue("Classic")
})
test("Showcase gallery plays independently and cues a design with the visitor's name", async ({
  page,
}) => {
  await page.clock.install()
  await page.goto("/showcase/")
  await page.locator("#name").fill("Birch Creek")
  const gallery = page.getByRole("toolbar", { name: "Built-in animations" })
  await expect(gallery.locator(".mc-title")).toHaveCount(45)
  await expect(gallery.locator(".mc-hotbar")).toHaveCount(45)
  const countdown = gallery.getByRole("button", { name: "Countdown" }).locator(".mc-title")
  await expect(countdown).toHaveText("5s")
  await page.getByRole("button", { name: "Play gallery" }).click()
  await page.clock.runFor(1200)
  await expect(countdown).toHaveText("4s")
  await page.getByRole("button", { name: "Pause gallery" }).click()
  await page.clock.runFor(1200)
  await expect(countdown).toHaveText("4s")
  await gallery.getByRole("button", { name: "Text write" }).click()
  await expect(page).toHaveURL(/showcase\/\?design=Classic$/)
  await expect(page.getByRole("button", { name: "Play preview" })).toBeFocused()
  await expect(page.locator("#showcase .mc-title")).toContainText("Birch Creek")
  await expect(page.locator("#showcase .mc-list>div:last-child")).toContainText("> Cra <")
})

test("the gallery separates reusable effects from gameplay and opens the composer", async ({
  page,
}) => {
  await page.goto("/showcase/")
  await page.locator('[data-category="Minecraft"]').click()
  await expect(page.locator("[data-preset]:visible")).toHaveCount(6)
  await expect(page.locator('[data-preset="mining"] .mc-title img')).toBeVisible()
  await page.locator('[data-category="Motion"]').click()
  await page.locator('[data-preset="motion"]').click()
  await expect(page).toHaveURL(/effect=motion/)
  await expect(page.locator("#yaml")).toContainText("scramble~split~shine")
  await page.locator("#appendLight").click()
  await expect(page.locator("#yaml")).toContainText("dissolve+shine")
  await page.locator('[data-setting="steps"]').fill("split+flare~sparkle")
  await expect(page.locator("#yaml")).toContainText("steps=split+flare~sparkle")
})
test("gameplay runs all scenes with real HUD tracks and a timed catch", async ({ page }) => {
  await page.clock.install()
  await page.goto("/showcase/#gameplay")
  const game = page.locator("#game")
  for (const [name, action] of scenarios) {
    if (name !== "Trading") await choose(page, "scenario", name)
    await expect(page.locator("#trigger")).toHaveText(action)
    await page.locator("#trigger").click()
    await expect(game).toBeInViewport()
    await page.clock.runFor(1200)
    await expect(game).not.toContainText(/Unknown-|Invalid-Data|<sprite:|\$\{/)
    if (name === "Trading") {
      await expect(game.locator(".mc-title .mc-head")).toHaveCount(2)
      await expect(game.locator(".mc-title .mc-item")).toHaveAttribute("src", /emerald/)
      await page.evaluate(() => window.scrollTo(0, 0))
      await expect(game).not.toBeInViewport()
      await page.clock.runFor(3000)
      await expect(game.locator(".mc-title .mc-item")).toHaveAttribute("src", /emerald/)
      await game.scrollIntoViewIfNeeded()
      await expect(game).toBeInViewport()
      await page.clock.runFor(1200)
      await expect(game.locator(".mc-title .mc-item")).toHaveAttribute("src", /diamond/)
    }
    if (name === "Fishing") {
      await page.locator("#trigger").click()
      await expect(game).toContainText("Salmon")
    } else {
      await page.clock.runFor(5000)
    }
    await expect(page.locator("#trigger")).toHaveText("Replay scene")
    await expect(game.locator(".mc-title")).not.toBeEmpty()
  }
})
test("Showcase focuses on the live design and keeps installation steps in the docs", async ({
  page,
}) => {
  await page.goto("/showcase/")
  await expect(
    page.locator("main pre, main ui-collapsible, main ui-select:not(#scenario)"),
  ).toHaveCount(0)
  await expect(page.locator("main")).not.toContainText(
    /Inspect the files|Install on a private copy|diagnostics|welcome\.yml/,
  )
  await expect(page.locator("#showcase .mc-list")).toBeVisible()
  await page.goto("/docs/install/")
  await expect(page.locator("#guide-0")).toContainText("tm version")
  await expect(page.locator("#example-welcome")).toContainText("TM Example Server")
  await page.getByRole("link", { name: "Use a Showcase design" }).click()
  await expect(page.locator("#showcase")).toContainText("welcome.yml")
  await expect(page.locator("#gradle")).toHaveCount(0)
})
const indexUrl = "https://repo.tarkan.dev/releases.json"
const repo = "https://github.com/Puharesource/TitleManager/releases"
const indexed = (tag: string, version: string, track: string, sequence?: number) => ({
  tag,
  version,
  track,
  sequence,
  publishedAt: "2026-01-19T13:32:00Z",
  downloadUrl: `${repo}/download/${tag}/TitleManager-${version}.jar`,
  notesUrl: `${repo}/tag/${tag}`,
})
test("download uses the shared index and preserves the published tag in AI guidance", async ({
  page,
}) => {
  const stable = indexed("v3.10.0", "3.10.0", "stable")
  const newest = indexed("snapshot-aaaaaaa", "3.11.0-SNAPSHOT", "snapshot", 101)
  const json = [
    indexed("v3.11.0-beta.2", "3.11.0-beta.2", "beta"),
    indexed("v3.11.0-alpha.1", "3.11.0-alpha.1", "alpha"),
    newest,
    indexed("snapshot-fffffff", "3.11.0-SNAPSHOT", "snapshot", 99),
    ...Array.from({ length: 98 }, (_, n) =>
      indexed("snapshot-" + n.toString(16).padStart(7, "0"), "3.11.0-SNAPSHOT", "snapshot", 98 - n),
    ),
    stable,
    indexed("2.3.6", "2.3.6", "stable"),
  ]
  await page.route(indexUrl, (route) => route.fulfill({ json }))
  await page.goto("/download/")
  await expect(page.locator("#jar")).toHaveAttribute("href", stable.downloadUrl)
  await expect(page.locator("#notes")).toHaveAttribute("href", stable.notesUrl)
  for (const entry of json.slice(0, 3)) {
    await choose(page, "channel", entry.track)
    await expect(page.locator("#jar")).toHaveAttribute("href", entry.downloadUrl)
    await expect(page.locator("#notes")).toHaveAttribute("href", entry.notesUrl)
  }
  await page.locator("#help").click()
  await expect(page.locator("#prompt")).toContainText(newest.tag)
})

test("a late release index still fills the selected channel", async ({ page }) => {
  const json = [
    indexed("v3.10.0-beta.2", "3.10.0-beta.2", "beta"),
    indexed("v3.9.9", "3.9.9", "stable"),
  ]
  let resolve!: () => void
  const gate = new Promise<void>((ready) => (resolve = ready))
  await page.route(indexUrl, async (route) => {
    await gate
    await route.fulfill({ json })
  })
  await page.goto("/download/")
  await choose(page, "channel", "beta")
  resolve()
  await expect(page.locator("#jar")).toHaveAttribute("href", json[0].downloadUrl)
})

test("release channels and AI context", async ({ page }) => {
  await page.route(indexUrl, (route) => route.abort())
  await page.goto("/download/")
  await expect(page.locator("#jar")).toHaveAttribute("href", /github.com.*\.jar/)
  const older = await page.locator("#release ui-select-item").nth(1).getAttribute("value")
  await choose(page, "release", older!)
  await expect(page.locator("#jar")).toContainText(older!)
  await choose(page, "channel", "snapshot")
  const tag = await page.locator("#release ui-select-value").innerText()
  if (process.env.TITLEMANAGER_SITE_BUILD === "1") {
    const jar = await page.locator("#examples + p a").getAttribute("href")
    expect(jar).toMatch(/^\/builds\/[a-f0-9]{64}\/TitleManager-.*\.jar$/)
    if (jar!.endsWith("-SNAPSHOT.jar"))
      await expect(page.locator("#jar")).toHaveAttribute("href", jar!)
    const installation = await page.request.get("/docs/install/")
    expect(await installation.text()).toContain(jar)
    const response = await page.request.get(jar!)
    expect(response.ok()).toBe(true)
    expect(
      (await response.body()).equals(
        readFileSync("../build/release-assets/" + jar!.split("/").at(-1)),
      ),
    ).toBe(true)
  }
  await page.locator("#help").click()
  await expect(page.locator("#prompt")).toContainText(tag)
  await expect(page.locator("#prompt")).not.toContainText("TM Example Server")
  await expect(page.locator("[data-greeting=first] .mc-title")).toHaveText("TM Example Server")
  await expect(page.locator("#answer")).toContainText("TM Example Server")
})
test("the homepage highlights server coverage and links to feature requirements", async ({
  page,
}) => {
  await page.goto("/")
  const range = await page.locator(".hook strong").innerText()
  const heading = await page
    .getByRole("heading", { name: /Targeting \d+ Minecraft versions/ })
    .innerText()
  await expect(page.locator("body")).not.toContainText("Native icons")
  await page.getByRole("link", { name: "Compare Minecraft versions" }).click()
  await expect(page).toHaveURL("/reference/compatibility/")
  const table = page.locator("#file-15")
  await expect(table).toContainText("Native icons")
  const groups = await table.locator("tbody td:first-child").allTextContents()
  const versions = [...new Set(groups.flatMap((group) => group.split(", ")))].sort((a, b) =>
    a.localeCompare(b, "en", { numeric: true }),
  )
  expect(range).toBe(`Minecraft ${versions[0]} through ${versions.at(-1)}`)
  expect(heading).toContain(`${versions.length} Minecraft versions`)
})
test("the homepage leads directly from the feature previews to the Playground", async ({
  page,
}) => {
  await page.goto("/")
  await expect(page.locator('a[href^="/learn/"]')).toHaveCount(0)
  await expect(page.getByText("Build your first welcome")).toHaveCount(0)
  const link = page.getByRole("link", { name: "Try the Playground" })
  await expect(link).toHaveAttribute("href", "/playground/")
  await link.click()
  await expect(page.locator("#scene .mc-title")).toHaveText("TM Example Server")
})
test("mobile routes fit the viewport and register their SDK controls", async ({ page }) => {
  const issues: string[] = []
  page.on("pageerror", (e) => issues.push(e.message))
  await page.setViewportSize({ width: 375, height: 812 })
  for (const route of [
    "",
    "ai",
    "showcase",
    "playground",
    "docs",
    "reference",
    "developers",
    "performance",
    "download",
  ]) {
    await page.goto("/" + route + (route ? "/" : ""))
    await page.evaluate(() => document.fonts.ready)
    if (route === "playground") await expect(page.locator("#scene .mc-title")).toBeAttached()
    if (route !== "docs" && route !== "reference" && route !== "developers") {
      const copy = (await page.locator("main, footer").allInnerTexts()).join(" ")
      if (
        /3\.(?:x|0\.0-SNAPSHOT)|0f7580ac|compatible adapter|1\.21\.(?:4|9)\+|Native icons need/i.test(
          copy,
        )
      ) {
        issues.push(route + " shows build or compatibility guidance outside the docs")
      }
    }
    const missing = await page.evaluate(() =>
      [...document.querySelectorAll("button,input,textarea,select,dialog,summary,meter")]
        .filter((el) => !customElements.get(el.parentElement!.localName))
        .map((el) => el.id || el.localName),
    )
    if (missing.length) issues.push(route + " controls without SDK parts: " + missing.join(", "))
    if (await page.evaluate(() => document.documentElement.scrollWidth > innerWidth + 1))
      issues.push(route + " overflow")
  }
  expect(issues).toEqual([])
})

test("all five story deep links, timeline and pause", async ({ page }) => {
  for (const [i, name] of [
    "Welcome",
    "Sidebar",
    "Actionbar",
    "Boss bar",
    "Player list",
  ].entries()) {
    await page.goto("/#" + i)
    await expect(page.locator(".track button[aria-pressed=true]")).toContainText(name)
    await expect(page.locator("#hud > div:not(.mc-hotbar)")).toHaveCount(1)
    await expect(
      page.locator("#hud " + [".mc-title", ".mc-sidebar", ".mc-action", ".mc-boss", ".mc-list"][i]),
    ).toBeVisible()
  }
  await page.getByLabel("Play story").click()
  await page.getByLabel("Pause story").click()
  await page.getByLabel("Story position").press("Home")
  await expect(page.locator("#hud .mc-title")).toBeVisible()
})
test("keyboard search, settings, copy and performance", async ({ page, context }) => {
  await context.grantPermissions(["clipboard-read", "clipboard-write"])
  await page.goto("/reference/")
  await page.locator("#filter").fill("sidebar")
  await page.locator("#files").getByRole("link", { name: "sidebar.yml" }).click()
  await expect(page).toHaveURL("/reference/sidebar/")
  await expect(page.locator("#file-8")).toBeVisible()
  await expect(page.locator("#file-8 .mc-sidebar .score")).toHaveText([
    "28 ms",
    "18/20",
    "32",
    "10",
  ])
  await expect(page.locator("#file-8 .mc-sidebar .mc-item")).toHaveCount(3)
  await expect(page.locator("#file-8 .mc-sidebar .mc-head")).toHaveAccessibleName("steve head")
  await page.locator("#file-8 ui-collapsible ui-collapsible-trigger button").click()
  await page.locator("#file-8 ui-collapsible button[data-copy]").click()
  await expect(page.locator("[data-ui-sdk-announcer]")).toHaveText("Copied to clipboard")
  await expect
    .poll(() => page.evaluate(() => navigator.clipboard.readText()))
    .toContain("showScores")
  await page.goto("/performance/")
  const opts = await page.locator("#sample ui-select-item").count()
  expect(opts).toBeGreaterThan(5)
  for (let i = 0; i < opts; i++) {
    await choose(
      page,
      "sample",
      (await page.locator("#sample ui-select-item").nth(i).getAttribute("value"))!,
    )
    await expect(page.locator("#mean")).toHaveText(/^\d+\.\d+ ms per tick$/)
  }
})
test("desktop and mobile feature pickers update the live HUD and files", async ({ page }) => {
  for (const width of [1440, 390]) {
    await page.setViewportSize({ width, height: 844 })
    await page.goto("/playground/")
    await expect(page.locator("#example")).toHaveCount(0)
    for (const { id, slug, label } of features) {
      if (width >= 1024) await page.getByRole("radio", { name: label, exact: true }).click()
      else {
        await choose(page, "feature", slug)
        const icon = page.locator('#features [value="' + slug + '"] svg')
        await expect(page.locator("#feature ui-select-value-icon svg")).toHaveAttribute(
          "data-icon",
          (await icon.getAttribute("data-icon"))!,
        )
      }
      await expect(page.locator("#features")).toHaveAttribute("aria-label", "Feature")
      expect(await page.evaluate(() => document.body.scrollWidth)).toBeLessThanOrEqual(width)
      const selectors: Record<string, string> = {
        hint: ".mc-action",
        hunt: ".mc-boss>div",
        list: ".mc-list>div:first-child",
        sidebar: ".mc-sidebar>div:first-child",
      }
      const main = page.locator("#scene " + (selectors[id] ?? ".mc-title"))
      await expect(main).not.toBeEmpty()
      await expect(page.locator("#scene .mc-hotbar")).toBeVisible()
      await expect(main).toHaveCSS("font-family", /Minecraft/)
      await page.locator("#message").fill("New realm")
      await expect(main).toContainText("New realm")
      await expect(page.locator("#exports")).toBeVisible()
    }
  }
})
test("feature controls edit the HUD and export while preserving work across tabs", async ({
  page,
}) => {
  await page.goto("/playground/")
  const feature = async (label: string) =>
    page.getByRole("radio", { name: label, exact: true }).click()
  const yaml = page.locator("#yaml")
  await choose(page, "visit", "return")
  await page.locator("#detail").fill("Hi again, %{name}")
  await expect(page.locator("#scene .mc-subtitle")).toContainText("Hi again, Alex")
  await choose(page, "decoration", "none")
  await expect(page.locator("#scene .mc-subtitle img")).toHaveCount(0)
  await choose(page, "visit", "first")
  await expect(page.locator("#scene .mc-subtitle")).toContainText("Welcome, Steve!")
  await expect(yaml).toContainText("Hi again, %{name}")
  await feature("Sidebar")
  await page.locator("#addRow").click()
  await page.getByLabel("Row 5 label").fill("Ping")
  await page.getByLabel("Row 5 value").fill("%{ping} ms")
  await expect(page.locator("#scene .mc-sidebar")).toContainText("28 ms")
  await expect(yaml).toContainText("%{ping} ms")
  await page.getByLabel("Remove row 2").click()
  await expect(page.locator("#scene .mc-sidebar")).not.toContainText("Level")
  await feature("Boss bar")
  await choose(page, "barColor", "red")
  await choose(page, "barStyle", "segmented-6")
  await page.locator("#fill input").press("Home")
  await page.locator("#fill input").press("PageUp")
  const bar = page.getByRole("progressbar")
  await expect(bar).toHaveAttribute("aria-valuenow", "10")
  await expect(bar).toHaveAttribute("data-color", "RED")
  await expect(bar.locator("span")).toHaveCount(5)
  await expect(yaml).toContainText("progress: 10")
  await choose(page, "barType", "timed")
  await expect(yaml).toContainText("duration: 60s")
  await feature("Actionbar")
  await choose(page, "reading", "Direction")
  await expect(page.locator("#scene .mc-action")).toContainText("Northeast")
  await expect(yaml).toContainText("%{direction}")
  await feature("Player list")
  await page.locator("#line").fill("Hello %{name}")
  await page.locator("#detail").fill("See you soon!")
  await expect(page.locator("#scene .mc-list")).toContainText("Hello Steve")
  await expect(yaml).toContainText("See you soon!")
  await feature("Announcements")
  await page.locator("#interval input").press("ArrowUp")
  await expect(yaml).toContainText("interval: 6m")
  await feature("Countdown")
  await choose(page, "scope", "player")
  await page.locator("#finish").fill("Good luck!")
  await page.locator("#seconds input").press("ArrowDown")
  await expect(yaml).toContainText("scope: player")
  await expect(yaml).toContainText("duration: 59s")
  await expect(page.locator("#scene .mc-subtitle")).toHaveText("Good luck!")
  await feature("Sidebar")
  await expect(page.getByLabel("Row 4 label")).toHaveValue("Ping")
  await expect(page).toHaveURL(/feature=sidebar/)
})
test("the Boss bar timer plays independently of its text and pauses with the preview", async ({
  page,
}) => {
  await page.clock.install()
  await page.goto("/playground/?feature=boss-bar")
  await choose(page, "motion", "Still")
  await choose(page, "barType", "timed")
  const duration = page.locator("#seconds input")
  await duration.fill("10")
  await duration.press("Enter")
  await expect(page.locator("#yaml")).toContainText("duration: 10s")
  const bar = page.getByRole("progressbar")
  await expect(bar).toHaveAttribute("aria-valuenow", "100")
  await page.locator("#toggle").click()
  await page.clock.runFor(2500)
  await page.locator("#toggle").click()
  const fill = await bar.getAttribute("aria-valuenow")
  expect(Number(fill)).toBeCloseTo(75, -1)
  await page.clock.runFor(1000)
  await expect(bar).toHaveAttribute("aria-valuenow", fill!)
})
test("homepage highlights TitleManager while Features uses TM Example Server", async ({ page }) => {
  const parts = [".mc-title", ".mc-sidebar", ".mc-action", ".mc-boss", ".mc-list"]
  for (const width of [1440, 390]) {
    await page.setViewportSize({ width, height: 844 })
    await page.goto("/#features")
    const scenes = page.locator("#features")
    await expect(scenes.locator(".mc-hotbar")).toHaveCount(5)
    await expect(scenes.locator(".mc-list .signal .lit")).toHaveCount(46)
    await expect(scenes.locator(".mc-list .roster > div > div")).toHaveText([
      "Alex",
      "Ari",
      "Efe",
      "Kai",
      "Makena",
      "Noor",
      "Puharesource",
      "Steve",
      "Sunny",
      "Zuri",
    ])
    await expect(scenes.locator(".mc-sidebar>div").first()).toHaveText("TM Example Server")
    await expect(scenes.locator(".mc-sidebar .score")).toHaveText(["28 ms", "18/20", "32", "10"])
    await expect(scenes.locator(".mc-sidebar")).toContainText("Cherry Grove")
    await expect(scenes.getByRole("progressbar")).toHaveAttribute("data-color", "PINK")
    await expect(scenes.locator(".mc-subtitle")).toHaveText("Welcome, Steve!")
    await expect(scenes.locator(".mc-boss [role=progressbar]>span")).toHaveCount(9)
    for (const selector of parts) {
      const layer = scenes.locator(selector)
      await expect(layer).toHaveCSS("font-family", /Minecraft/)
    }
    await page.goto("/")
    await page.evaluate(() => document.fonts.ready)
    expect(
      await page.evaluate(() =>
        [...document.fonts].some((f) => f.family === "Minecraft" && f.status === "loaded"),
      ),
    ).toBe(true)
    const intro = await page.locator(".hook").innerText()
    expect(intro).toContain("TitleManager")
    for (const [i, part] of parts.entries()) {
      await page.locator(".track button").nth(i).click()
      await expect(page.locator("#hud " + part)).toContainText("TitleManager")
      await expect(page.locator("#hud")).not.toContainText("TM Example Server")
      expect(await page.locator(".hook").innerText()).toBe(intro)
      await expect(page.locator(".hook .btn")).toHaveAttribute("href", "/playground/")
      await expect(page.locator(".hero a")).toHaveCount(0)
      await expect(page.locator("#hud " + part)).toHaveCSS("font-family", /Minecraft/)
      await expect(page.locator("#hud .mc-hotbar")).toBeVisible()
    }
  }
})
test("the AI prompt links to live instructions and the welcome applies to every player", async ({
  page,
  context,
}) => {
  await context.grantPermissions(["clipboard-read", "clipboard-write"])
  await page.goto("/ai/?version=unknown")
  await page.getByRole("button", { name: "Copy prompt" }).click()
  await expect
    .poll(() => page.evaluate(() => navigator.clipboard.readText()))
    .toBe(
      "Use https://titlemanager.tarkan.dev/ai/prompt.md to help me configure TitleManager for my server.",
    )
  await expect(page.locator("#answer")).toContainText("Welcome, &a%{name}!")
  await expect(page.locator("#answer")).toContainText("Welcome back, &b%{name}!")
  await expect(page.locator("#answer")).not.toContainText(/Steve|Alex/)
  const welcome = await page.request.get("/ai/welcome.md")
  expect(await welcome.text()).toContain((await page.locator("#answer").innerText()).trim())
  await expect(page.locator(".mc-subtitle:visible")).toHaveText("Welcome, Alex!")
  await page.getByRole("radio", { name: "Returning player" }).click()
  await expect(page.locator(".mc-subtitle:visible")).toHaveText("Welcome back, Alex!")
})
test("code samples and animation presets show in-game output", async ({ page }) => {
  await page.goto("/developers/actionbar/")
  await expect(page.locator("#level-up .mc-action")).toContainText("LEVEL 32")
  await page.goto("/playground/")
  await expect(page.locator("#animation-gallery, [data-preset], #galleryToggle")).toHaveCount(0)
  await page.locator("#bold").check()
  await expect(page.locator("#scene .mc-title span").first()).toHaveCSS("font-weight", "700")
  await page.evaluate(() => document.fonts.ready)
  expect(
    await page.evaluate(() =>
      [...document.fonts].some(
        (f) => f.family === "Minecraft" && f.weight === "700" && f.status === "loaded",
      ),
    ),
  ).toBe(true)
})
test("countdown warning and final Title follow the exported settings", async ({ page }) => {
  await page.goto("/playground/?feature=countdown")
  await expect(page.locator("#message")).toHaveValue("Go!")
  await page.locator("#message").fill("Hunt started!")
  await page.locator("#milestone").click()
  await page.locator("#detail").fill("Ready, Steve?")
  await expect(page.locator("#scene .mc-action")).toHaveText("Ready, Steve? 5 / 5")
  await page.locator("#frame input").press("End")
  await expect(page.locator("#scene .mc-action")).toHaveText("Ready, Steve? 1 / 5")
  await expect(page.locator("#yaml")).toContainText("Ready, Steve?")
  await page.locator("#milestone").click()
  await expect(page.locator("#scene .mc-title")).toHaveText("Hunt started!")
})

test("homepage examples open in Playground without carrying edits across reloads", async ({
  page,
}) => {
  for (const [i, part] of [
    ".mc-welcome",
    ".mc-sidebar",
    ".mc-action",
    ".mc-boss",
    ".mc-list",
  ].entries()) {
    await page.goto("/#" + i)
    const preview = page.locator("#hud " + part)
    await expect(preview).toContainText("TitleManager")

    const id = ["welcome", "sidebar", "hint", "hunt", "list"][i]
    await page.goto("/playground/?example=" + id + "&demo=titlemanager")
    if (id === "hunt") {
      await expect(page.locator("#message")).toHaveValue("TitleManager event timer")
      await expect(page.locator("#scene [role=progressbar]>span")).toHaveCount(9)
      await expect(page.locator("#yaml")).toContainText("style: segmented-10")
    }
    await expect(page.locator("#scene " + part)).toContainText("TitleManager")
    await expect(page.locator("#yaml")).not.toContainText("first-light")
    await page.locator("#message").fill("Temp")
    await page.reload()
    await expect(page.locator("#scene " + part)).toContainText("TitleManager")
    await expect(page.locator("#yaml")).not.toContainText("first-light")
  }
})
function transitions(page: Page, selector: string) {
  return page.locator(selector).evaluate((element) =>
    element
      .getAnimations({ subtree: true })
      .filter((a) => a instanceof CSSTransition)
      .map((a) => a.transitionProperty),
  )
}
test("automatic progress interpolates until a manual seek or pause", async ({ page }) => {
  await page.emulateMedia({ reducedMotion: "no-preference" })
  await page.goto("/#3")
  await expect
    .poll(() => transitions(page, ".track"))
    .toEqual(expect.arrayContaining(["transform", "left", "right"]))
  await expect.poll(() => transitions(page, "#hud")).toContain("--boss-fill")
  await page.getByLabel("Story position").press("Home")
  await expect(page.getByLabel("Play story")).toBeVisible()
  expect(await transitions(page, ".track")).toEqual([])

  await page.goto("/playground/?example=hunt")
  await expect
    .poll(() => transitions(page, "#frame"))
    .toEqual(expect.arrayContaining(["width", "left", "right"]))
  await page.getByLabel("Pause animation").click()
  expect(await transitions(page, "#frame")).toEqual([])
  expect(await transitions(page, "#scene")).toEqual([])
})
test("Boss bar follows scrubbing in GUI pixels with ten even segments", async ({ page }) => {
  await page.goto("/#3")
  const bar = page.getByRole("progressbar", { name: "TitleManager event timer" })
  await expect(bar).toHaveAttribute("aria-valuenow", "100")
  await page.getByLabel("Story position").press("PageUp")
  await expect(bar).toHaveAttribute("aria-valuenow", "50")
  expect(await transitions(page, ".track")).toEqual([])
  await expect(bar.locator("span")).toHaveCount(9)
  const geometry = await bar.evaluate((el) => {
    const unit = parseFloat(getComputedStyle(el).fontSize) / 8
    const box = el.getBoundingClientRect()
    return [
      box.width,
      box.height,
      el.firstElementChild!.getBoundingClientRect().width,
      ...Array.from(el.querySelectorAll("span"), (span) => span.getBoundingClientRect().x - box.x),
    ].map((n) => Math.round(n / unit))
  })
  expect(geometry).toEqual([182, 5, 91, 18, 36, 54, 72, 90, 108, 126, 144, 162])
})

test("the Playground previews rotating items and location data with inline spinners", async ({
  page,
}) => {
  await page.goto("/playground/")
  await expect(page.locator("#scene .mc-title")).toBeVisible()
  await choose(page, "decoration", "gems")
  await expect(page.locator("#yaml")).toContainText("${spinner:[ticks=8]<sprite:item/diamond>")
  await expect(page.locator("#scene .mc-subtitle img").first()).toHaveAttribute(
    "src",
    "/minecraft/item/diamond.png",
  )
  const scrub = async (fraction: number) => {
    await page.locator("#frame").evaluate((el: UiSliderElement, t) => {
      el.api.setValue(Math.round(Number(el.max) * t))
    }, fraction)
  }
  await scrub(0.35)
  await expect(page.locator("#scene .mc-subtitle img").first()).toHaveAttribute(
    "src",
    "/minecraft/item/emerald.png",
  )
  await page.goto("/playground/?feature=actionbar")
  await expect(page.locator("#scene .mc-action")).toBeVisible()
  await choose(page, "reading", "rotate")
  await expect(page.locator("#yaml")).toContainText("${spinner:[ticks=32]%{biome};%{coordinates}")
  await expect(page.locator("#scene")).toContainText("Cherry Grove")
  await choose(page, "motion", "Still")
  await scrub(0.35)
  await expect(page.locator("#scene")).toContainText("128, 72, -46")
  await expect(page.locator("#extras")).toHaveCount(0)
})
test("Showcase keeps the Player list clear of titles and active Boss bars", async ({ page }) => {
  await page.goto("/showcase/?design=KitPvP")
  await expect(page.locator("#playerList,#visit,#play,.preview + .row")).toHaveCount(0)
  await expect(page.getByRole("progressbar")).toHaveAttribute("data-color", "RED")
  await expect(page.locator(".mc-sidebar .score")).toHaveText(["28 ms", "9"])
  await page.getByRole("button", { name: "Play preview" }).click()
  await expect
    .poll(() => page.locator("#showcase .mc-title").textContent(), { intervals: [50] })
    .not.toBe("KitPvP")
  await page.getByRole("button", { name: "Pause preview" }).press("Space")
  await page.locator('[data-design="Skyblock"]').click()
  await expect(page.getByRole("progressbar")).toHaveAttribute("data-color", "GREEN")
  await expect(page.getByRole("progressbar")).toHaveAttribute("aria-valuenow", "74")
  for (const width of [1280, 375, 320, 540, 640]) {
    await page.setViewportSize({ width, height: 840 })
    if (width === 540) await page.locator("#name").fill("W".repeat(32))
    for (const choice of await page.locator("[data-design]").all()) {
      await choice.click()
      const hud = page.locator("#showcase")
      await expect(hud).not.toContainText(/%\{|\$\{|<sprite:|<shadow:/)
      await expect(hud.locator(".mc-hotbar")).toBeVisible()
      const shipped = (await choice.getAttribute("data-design")) === "Skyhaven"
      await expect(hud.locator(".mc-list .mc-head")).toHaveCount(shipped ? 2 : 10)
      // The HUD's ResizeObserver fits the new Sidebar before its first paint.
      await expect(hud.locator(".mc-sidebar")).not.toHaveCSS("scale", "none")
      const bounds = await hud.evaluate((root) => {
        const rect = (selector: string) => root.querySelector(selector)!.getBoundingClientRect()
        const list = rect(".mc-list")
        const board = rect(".mc-sidebar")
        return {
          sidebar: Math.max(board.top - list.bottom, board.left - list.right),
          above:
            list.top -
            (root.querySelector(".mc-boss")
              ? rect("[role=progressbar]").bottom
              : root.getBoundingClientRect().top),
          below: rect(".mc-title").top - list.bottom,
          action: !root.querySelector(".mc-action") || rect(".mc-action").width <= root.clientWidth,
        }
      })
      expect(bounds.above).toBeGreaterThan(0)
      expect(bounds.sidebar).toBeGreaterThan(0)
      expect(bounds.below).toBeGreaterThan(0)
      await expect(hud.locator(".mc-action")).toHaveCount(shipped ? 0 : 1)
      expect(bounds.action).toBe(true)
    }
  }
})

test("the market counts down to each new offer while a highlight sweeps across the footer", async ({
  page,
}) => {
  await page.clock.install()
  await page.goto("/showcase/?design=Economy")
  const timer = page.locator(".mc-sidebar .score").last()
  const footer = page.locator(".mc-list > div").last()
  await expect(timer).toHaveText("5s")
  await expect(page.locator("#showcase .mc-action")).toContainText("Golden apple")
  await page.getByRole("button", { name: "Play preview" }).click()
  await page.clock.runFor(1500)
  await expect(timer).toHaveText("4s")
  await expect(footer).toContainText("Market day at the keep")
  await expect(footer.locator("span").nth(1)).toHaveCSS("color", "rgb(255, 255, 255)")
  await page.clock.runFor(3000)
  await expect(timer).toHaveText("1s")
  await page.clock.runFor(500)
  await expect(timer).toHaveText("5s")
  await expect(page.locator("#showcase .mc-action")).toContainText("Ender pearl")
})

test("The Minigames lobby changes the portal prompt and roster news together without resizing the Player list", async ({
  page,
}) => {
  // Only advance the live roster between measurements, never during a layout read.
  await page.clock.install({ time: 0 })
  await page.clock.pauseAt(1000)
  await page.goto("/showcase/?design=Minigames")
  const list = page.locator(".mc-list")
  const preview = page.getByRole("button", { name: "Play preview" })
  await preview.scrollIntoViewIfNeeded()
  const size = await list.boundingBox()
  await preview.click()
  for (const [game, news] of [
    ["Sky Wars", "Last island standing"],
    ["Parkour", "Race across the rooftops"],
    ["Bow Duel", "Dodge the arrows"],
  ]) {
    await expect(page.locator("#showcase .mc-action")).toContainText(game)
    await expect(list).toContainText(news)
    expect((await list.boundingBox())!.width).toBe(size!.width)
    await page.clock.runFor(5000)
  }
  await expect(page.locator("#showcase .mc-action")).toContainText("Sky Wars")
})

test("Minecraft textures stay local, including when a player name is edited", async ({ page }) => {
  const external: string[] = []
  page.on("request", (r) => {
    if (new URL(r.url()).hostname !== "127.0.0.1") external.push(r.url())
  })
  await page.goto("/#features")
  const heads = page.locator("#list .mc-list .roster .mc-head")
  await expect(heads).toHaveCount(10)
  const portraits = await heads.evaluateAll(async (elements) =>
    Promise.all(
      elements.map(async (el) => {
        const url = getComputedStyle(el)
          .getPropertyValue("--skin")
          .match(/url\("([^"]+)"\)/)![1]
        const img = new Image()
        img.src = url
        await img.decode()
        return [
          el.parentElement!.textContent,
          url.split("/").pop(),
          img.naturalWidth,
          img.naturalHeight,
        ]
      }),
    ),
  )
  for (const [name, filename, width, height] of portraits) {
    expect(filename).toBe(String(name).toLowerCase() + ".png")
    expect(width).toBe(64)
    expect([32, 64]).toContain(height)
  }
  await expect(page.locator(".mc-hotbar").first().locator("img")).toHaveCount(6)
  await expect(page.locator(".mc-sidebar .mc-head")).toHaveCSS(
    "background-image",
    /minecraft\/entity\/player\/wide\/steve.png/,
  )
  await expect(page.locator(".minecraft canvas")).toHaveCount(0)
  expect(
    await page.locator(".minecraft img").evaluateAll(async (elements) => {
      await Promise.all(elements.map((el) => (el as HTMLImageElement).decode()))
      return elements.every((el) => {
        const image = el as HTMLImageElement
        const size = image.matches(".mc-heart") ? 8 : 16
        return image.naturalWidth === size && image.naturalHeight === size
      })
    }),
  ).toBe(true)
  await page.goto("/playground/")
  await page.locator("#detail").fill("<head:Alex> Back again!")
  await expect(page.locator("#scene .mc-head")).toHaveCSS("background-image", /slim\/alex.png/)
  await page.locator("#detail").fill("<head:PrivateName> Welcome")
  await expect(page.locator("#scene .mc-head")).toHaveCSS("background-image", /wide\/steve.png/)
  expect(external).toEqual([])
})

test("Minecraft items follow the GUI grid on desktop and mobile", async ({ page }) => {
  await page.goto("/#features")
  const heart = page.locator(".mc-sidebar .mc-heart")
  await expect(heart).toHaveAttribute("src", "/minecraft/particle/heart.png")
  await expect(heart).toHaveAccessibleName("heart")
  await expect(page.locator(".mc-sidebar")).not.toContainText("♥")
  for (const width of [1440, 768, 390, 320]) {
    await page.setViewportSize({ width, height: 844 })
    const slots = await page
      .locator("#features .mc-hotbar")
      .first()
      .evaluate((bar) => {
        const bounds = bar.getBoundingClientRect()
        const unit = parseFloat(getComputedStyle(bar).fontSize) / 8
        return [...bar.querySelectorAll("img")].map((image) => {
          const box = image.getBoundingClientRect()
          return [box.x - bounds.x, box.y - bounds.y, box.width, box.height].map((value) =>
            Math.round(value / unit),
          )
        })
      })
    expect(slots).toEqual([0, 1, 2, 4, 6, 8].map((slot) => [3 + 20 * slot, 3, 16, 16]))
    const sprites = await page
      .locator("#features .mc-sidebar img, #features .mc-subtitle img")
      .evaluateAll((icons) =>
        icons.map((icon) => {
          const box = icon.getBoundingClientRect()
          const unit = parseFloat(getComputedStyle(icon).fontSize) / 8
          return [Math.round(box.width / unit), Math.round(box.height / unit)]
        }),
      )
    expect(sprites).toEqual(Array(6).fill([8, 8]))
  }
})

test("Player list stays in place through the homepage and Playground animations", async ({
  page,
}) => {
  for (const url of ["/#4", "/playground/?feature=player-list"]) {
    await page.goto(url)
    const header = page.locator(":is(#hud,#scene) .mc-list > div:first-child")
    await expect(header).toContainText("Welcome, Steve!")
    if (url === "/#4")
      await expect(header.locator('img[src="/minecraft/item/diamond.png"]')).toHaveCount(2)
    else await expect(page.locator("#scene .mc-list")).toContainText("10 players online")
    await expect(header.locator(".mc-heart")).toHaveCount(0)
    await expect(header).not.toContainText("HP")
    await page.evaluate(() => document.fonts.ready)
    for (const width of [1440, 390, 320]) {
      await page.setViewportSize({ width, height: 844 })
      const result = await page
        .locator(".track ui-slider, #frame")
        .evaluate((slider: UiSliderElement) => {
          const messages = new Set<string>()
          const panels = new Set<string>()
          const start = slider.id === "frame" ? 0 : 400
          for (let frame = start; frame <= Number(slider.max); frame++) {
            slider.api.setValue(frame)
            const list = document.querySelector(":is(#hud,#scene) .mc-list")!
            messages.add(list.lastElementChild!.textContent!)
            const { x, y, width, height } = list.getBoundingClientRect()
            panels.add(JSON.stringify([x, y, width, height]))
          }
          return { messages: messages.size, panels: [...panels] }
        })
      expect(result.messages).toBe(url === "/#4" ? 3 : 1)
      expect(result.panels).toHaveLength(1)
    }
  }
})

test("keyboard users can navigate the story, designs and presets with one tab stop", async ({
  page,
}) => {
  for (const [url, name] of [
    ["/", "Story moments"],
    ["/showcase/", "Server designs"],
    ["/showcase/", "Built-in animations"],
  ]) {
    await page.goto(url)
    const toolbar = page.getByRole("toolbar", { name })
    const controls = toolbar.getByRole("button")
    await expect(toolbar.locator('button[tabindex="0"]')).toHaveCount(1)
    await controls.first().focus()
    await page.keyboard.press("ArrowRight")
    await expect(controls.nth(1)).toBeFocused()
    await page.keyboard.press("End")
    await expect(controls.last()).toBeFocused()
    await page.keyboard.press("Home")
    await expect(controls.first()).toBeFocused()
    await page.keyboard.press("ArrowRight")
    await page.keyboard.press("Enter")
    if (name === "Built-in animations") await expect(page.locator("#playback")).toBeFocused()
    else await expect(controls.nth(1)).toHaveAttribute("aria-pressed", "true")
  }
})

test("site icons are inline and abbreviated search finds Download", async ({ page }) => {
  await page.goto("/")
  await expect(page.locator('#search svg[data-icon="lucide:search"]')).toBeVisible()
  await expect(page.locator('footer svg[data-icon="simple-icons:github"]')).toHaveAttribute(
    "aria-hidden",
    "true",
  )
  await page.keyboard.press("/")
  await page.locator("#finder input").fill("dwnld")
  await expect(page.locator(".results ui-command-item").first()).toHaveAttribute(
    "value",
    "/download/",
  )
  await page.keyboard.press("Enter")
  await expect(page).toHaveURL(/\/download\/$/)
})

test("header controls stay in place as fonts and menus load and pages change", async ({ page }) => {
  const positions = () =>
    page.locator(".bar, .bar .brand, #menu a, .bar .icon, .bar .btn").evaluateAll((elements) =>
      elements.map((element) => {
        const { x, y, width, height } = element.getBoundingClientRect()
        return [x, y, width, height].map(Math.round)
      }),
    )
  for (const width of [1440, 390]) {
    await page.setViewportSize({ width, height: 900 })
    const assets = /\.(js|woff2)$/
    await page.route(assets, (route) => route.abort())
    await page.goto("/")
    const initial = await positions()
    await page.unroute(assets)
    for (const path of ["/", "/showcase/", "/developers/", "/stats/", "/ai/"]) {
      await page.goto(path)
      await page.evaluate(async () => {
        await Promise.all([document.fonts.ready, customElements.whenDefined("ui-popover")])
      })
      expect(await positions(), path + " at " + width).toEqual(initial)
    }
  }
})

test("the header shows the plugin build directly beneath the wordmark", async ({ page }) => {
  const properties = readFileSync("../gradle.properties", "utf8")
  const version = properties.match(/^titleManagerJvmVersion=(\S+)/m)![1]
  for (const width of [320, 1280]) {
    await page.setViewportSize({ width, height: 800 })
    await page.goto(width === 320 ? "/docs/" : "/")
    await page.evaluate(() => document.fonts.ready)
    const wordmark = page.locator("header [data-wordmark]")
    const label = wordmark.locator("small")
    await expect(label).toHaveText(version)
    await expect(label).toBeInViewport({ ratio: 1 })
    const brand = await wordmark.boundingBox()
    const logo = await page.locator("header .brand img").boundingBox()
    const build = await label.boundingBox()
    expect(build!.x).toBe(brand!.x)
    expect(build!.x).toBeGreaterThan(logo!.x + logo!.width)
    expect(build!.y).toBeGreaterThan(brand!.y + brand!.height / 2)
  }
})

test("the header identifies the current page and parent section in both menus", async ({
  page,
}) => {
  for (const [path, label] of [
    ["/showcase/?design=Skyblock", "Showcase"],
    ["/playground/", "Playground"],
    ["/docs/", "Documentation"],
    ["/ai/", "Configure with AI"],
  ]) {
    await page.goto(path)
    const active = page.locator('#menu [aria-current="page"]')
    await expect(active).toHaveText(label)
    await expect(active).toHaveCSS("text-decoration-line", "underline")
    await expect(active).not.toHaveCSS(
      "color",
      await page.locator("#menu").evaluate((el) => getComputedStyle(el).color),
    )
    await expect(page.locator("#current-section")).toBeHidden()
  }
  await page.goto("/download/")
  await expect(page.locator('.bar .btn[aria-current="page"] span')).toHaveCSS(
    "text-decoration-line",
    "underline",
  )
  await page.goto("/performance/")
  await expect(page.locator("#current-section")).toBeVisible()
  await expect(page.locator("#current-section")).toHaveText("Performance")
  await page.goto("/developers/")
  await expect(page.locator('#menu [aria-current="location"]')).toHaveText("Documentation")
  await page.setViewportSize({ width: 320, height: 812 })
  await page.goto("/reference/")
  await page.locator("#theme").click()
  await expect(page.locator("#current-section")).toBeVisible()
  await expect(page.locator("#current-section")).toHaveText("Documentation")
  await page.locator("#burger").click()
  const section = page.locator('#mobile-menu [aria-current="location"]')
  await expect(section).toHaveText("Documentation")
  await expect(section).toHaveCSS("text-decoration-line", "underline")
  await page.getByRole("link", { name: "Configure with AI", exact: true }).first().click()
  await expect(page.locator("#current-section")).toHaveText("Configure with AI")
  await expect(page.locator("#burger")).toBeInViewport({ ratio: 1 })
})

test("Features remains reachable from the footer and former URL, outside the header", async ({
  page,
}) => {
  await page.goto("/features/")
  await expect(page).toHaveURL(/\/#features$/)
  await expect(page.locator("#features-heading")).toBeInViewport()
  const menu = page.locator("#menu a")
  const labels = ["Showcase", "Playground", "Documentation", "Configure with AI"]
  await expect(menu).toHaveText(labels)
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto("/")
  await page.locator("#burger").click()
  await expect(page.locator("#mobile-menu a")).toHaveText(labels)
  await expect(page.locator("#mobile-menu")).toBeVisible()
  await page.locator("#burger").click()
  await page.locator("footer").getByText("Features").click()
  await expect(page.locator("#features-heading")).toBeInViewport()
  await expect(page.locator("#features article")).toHaveCount(5)
})

test("feature controls change the in-game previews in place", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto("/#welcome")
  await expect(page.locator("#features article a")).toHaveCount(0)
  await page.getByText("Alex returns").click()
  await expect(page.locator("#welcome .mc-subtitle")).toHaveText("Welcome back, Alex!")

  await page.locator("#hint").getByText("Direction", { exact: true }).click()
  await expect(page.locator("#hint .mc-action")).toContainText("Northeast")

  await page.locator("#time").evaluate((el: UiSliderElement) => el.api.setValue(15))
  await expect(page.locator("#hunt [role=progressbar]")).toHaveAttribute("aria-valuenow", "25")

  await choose(page, "announcement", "Double XP weekend")
  await expect(page.locator("#list .mc-list")).toContainText("Double XP weekend")
  const header = page.locator("#list .mc-list > div:first-child")
  await expect(header).toContainText("TM Example Server")
  await expect(header.locator('img[src="/minecraft/item/emerald.png"]')).toHaveCount(2)
})

test("the Actionbar centers each complete reading at its natural width without a backdrop", async ({
  page,
}) => {
  await page.goto("/#hint")
  await page.evaluate(() => document.fonts.ready)
  const scene = page.locator("#hint")
  const action = scene.locator(".mc-action")
  for (const width of [1440, 320]) {
    await page.setViewportSize({ width, height: 844 })
    const widths = new Map<string, number>()
    for (const [label, value] of [
      ["Biome", "Cherry Grove"],
      ["Coords", "128, 72, -46"],
      ["Direction", "Facing Northeast"],
      ["Dimension", "Overworld"],
    ]) {
      await scene.getByText(label, { exact: true }).click()
      await expect(action).toHaveText("Location | " + value)
      await expect(action.locator("img")).toHaveAttribute("src", "/minecraft/item/compass_16.png")
      const layout = await action.evaluate((el) => {
        const hud = el.parentElement!.getBoundingClientRect()
        const line = el.getBoundingClientRect()
        const style = getComputedStyle(el)
        const unit = parseFloat(style.fontSize) / 8
        return {
          width: line.width,
          centerOffset: line.x + line.width / 2 - (hud.x + hud.width / 2),
          heightAboveBottom: (hud.bottom - line.y - line.height / 2) / unit,
          background: style.backgroundColor,
          backdrop: getComputedStyle(el, "::before").content,
          scale: style.scale,
        }
      })
      expect(Math.abs(layout.centerOffset)).toBeLessThan(1)
      expect(layout.heightAboveBottom).toBeCloseTo(68, 1)
      expect(layout.background).toBe("rgba(0, 0, 0, 0)")
      expect(layout.backdrop).toBe("none")
      expect(layout.scale).toBe("none")
      widths.set(label, layout.width)
    }
    expect(widths.get("Dimension")).toBeLessThan(widths.get("Direction")!)
  }
})

test("Sidebar layouts switch the complete board by click and keyboard", async ({ page }) => {
  await page.goto("/#sidebar")
  const scene = page.locator("#sidebar")
  const board = scene.locator(".mc-sidebar")
  for (const width of [1440, 320]) {
    await page.setViewportSize({ width, height: 844 })
    await scene.getByText("Arena", { exact: true }).click()
    await expect(board).toContainText("Crystal Arena")
    await expect(board.locator(".mc-head")).toHaveCount(3)
    await expect(board).toContainText("Puharesource")
    await expect(board.locator(".mc-head").last()).toHaveCSS(
      "background-image",
      /custom\/puharesource\.png/,
    )
    await expect(board.locator(".score")).toHaveText(["21", "18", "14"])
    await page.keyboard.press("ArrowRight")
    await expect(board).toContainText("Daily Quests")
    await expect(board.locator(".mc-head")).toHaveCount(0)
    await expect(board.locator(".score")).toHaveText(["8/10", "2/5"])
    await expect(board).toContainText("+250 XP")
    await scene.getByText("Survival", { exact: true }).click()
    await expect(board).toContainText("TM Example Server")
    await expect(board.locator(".mc-heart")).toHaveCount(1)
    await expect(board).not.toContainText("Reward")
  }
})

test("Playground links open with the supplied example settings", async ({ page }) => {
  await page.goto("/playground/?example=sidebar&online=7")
  await expect(page.locator("#scene .score").last()).toHaveText("7")
  await page.goto("/playground/?example=sidebar")
  await expect(page.locator("#scene .score").last()).toHaveText("10")
  await page.goto("/playground/?example=hunt&frame=0&seconds=15")
  await expect(page.locator("#scene [role=progressbar]")).toHaveAttribute("aria-valuenow", "25")
  await page.goto("/playground/?example=list&news=1")
  await expect(page.locator("#detail")).toHaveValue("Double XP weekend")
  await expect(page.locator("#yaml")).toContainText("Double XP weekend")
})

test("the scene roster stays put as announcements change", async ({ page }) => {
  await page.goto("/#list")
  const list = page.locator("#list .mc-list")
  await expect(list).toBeVisible()
  await page.evaluate(() => document.fonts.ready)
  for (const width of [1440, 390, 320]) {
    await page.setViewportSize({ width, height: 844 })
    await list.scrollIntoViewIfNeeded()
    const size = await list.boundingBox()
    const hotbar = await page.locator("#list .mc-hotbar").boundingBox()
    expect(size!.y + size!.height).toBeLessThan(hotbar!.y)
    for (const choice of [
      "Double XP weekend",
      "Build contest at sunset",
      "Treasure hunt at spawn",
    ]) {
      await choose(page, "announcement", choice)
      expect(await list.boundingBox()).toEqual(size)
    }
  }
})
test("autoplay can be stopped independently for an interactive scene", async ({ page }) => {
  await page.emulateMedia({ reducedMotion: "no-preference" })
  await page.goto("/#hunt")
  const time = page.locator("#hunt input")
  await expect(time).not.toHaveValue("45")
  await expect.poll(() => transitions(page, "#time")).toContain("width")
  await page.getByLabel("Pause Boss bar preview").click()
  expect(await transitions(page, "#time")).toEqual([])
  const frozen = await time.inputValue()
  await expect(page.getByLabel("Play Boss bar preview")).toBeVisible()
  await expect(page.getByLabel("Pause Sidebar preview")).toHaveCount(1)
  await page.getByLabel("Play Boss bar preview").click()
  await expect(time).not.toHaveValue(frozen)
})

test("SDK keyboard shortcuts, command navigation and modal focus", async ({ page }) => {
  await page.goto("/playground/")
  await page.locator("#message").fill("spawn")
  await page.keyboard.press("/")
  await expect(page.locator("#message")).toHaveValue("spawn/")
  await expect(page.locator("#finder input")).toBeHidden()
  await page.locator("#search").focus()
  await page.keyboard.press("Control+k")
  await expect(page.locator("#finder input")).toBeFocused()
  await page.locator("#finder input").fill("sidebar")
  const active = page.locator("ui-command-item[data-highlighted]")
  const first = await active.getAttribute("value")
  await page.keyboard.press("ArrowDown")
  await expect(active).not.toHaveAttribute("value", first!)
  await page.getByLabel("Close search").click()
  await expect(page.locator("#search")).toBeFocused()
})

test("paused reveals start readable and hidden text cannot block a numeric animation", async ({
  page,
}) => {
  await page.goto("/playground/")
  for (const id of ["words", "split", "typewriter"]) {
    await choose(page, "motion", id)
    await expect(page.locator("#scene .mc-title")).toContainText("TM Example Server")
  }
  await page.locator("#message").fill("")
  await expect(page.locator("#exports")).toBeHidden()
  await choose(page, "motion", "counter")
  await page.locator("#payload").fill("4;10")
  await expect(page.locator("#message")).toBeHidden()
  await expect(page.locator("#exports")).toBeVisible()
  await expect(page.locator("#yaml")).toContainText("4;10")
  await choose(page, "motion", "equalizer")
  await expect(page.locator("#exports")).toBeVisible()
  await choose(page, "motion", "Still")
  await expect(page.locator("#message")).toHaveValue("")
  await expect(page.locator("#exports")).toBeHidden()
})
test("typing uses the same scale for a single letter as the complete title", async ({ page }) => {
  await page.goto("/playground/")
  await choose(page, "motion", "typewriter")
  await page.evaluate(() => document.fonts.ready)
  const title = page.locator("#scene .mc-title")
  const scale = () => title.evaluate((node) => getComputedStyle(node).scale)
  await expect.poll(scale).not.toBe("none")
  const full = await scale()
  await page.locator("#frame").evaluate((el: UiSliderElement) => {
    el.api.setValue(Math.floor(Number(el.max) / 2))
  })
  await expect(title).toContainText("TM Example Server")
  await page.locator("#frame input").press("Home")
  await page.locator("#frame input").press("ArrowRight")
  await expect(title).toHaveText("T_")
  await expect.poll(scale).toBe(full)
})

test("the built-in Shine step keeps manual edits across effects", async ({ page }) => {
  await page.goto("/playground/")
  await choose(page, "motion", "shine")
  await expect(page.locator("#yaml")).toContainText("${motion:[steps=shine,ticks=1,")
  const first = page.getByLabel("Edit color 1", { exact: true })
  await first.fill("#729add")
  await first.press("Tab")
  await page.locator("#ticks input").press("ArrowUp")
  await choose(page, "motion", "wave")
  await expect(first).toHaveValue("#729add")
  await expect(page.locator("#ticks input")).toHaveValue("2")
  await expect(page.locator("#yaml")).toContainText("${wave:[colors=#729add/")
})

test("SDK color picker and number inputs update the exported animation", async ({ page }) => {
  await page.goto("/playground/")
  const first = page.getByLabel("Edit color 1", { exact: true })
  const old = await first.inputValue()
  await page.getByLabel("Pick color 1", { exact: true }).click()
  await page
    .locator("ui-color-picker-area")
    .first()
    .click({ position: { x: 105, y: 64 } })
  await expect(first).not.toHaveValue(old)
  await page.keyboard.press("Escape")
  await expect(page.getByLabel("Pick color 1", { exact: true })).toBeFocused()
  await page.locator("#ticks input").press("ArrowUp")
  await expect(page.locator("#yaml")).toContainText("ticks=4")
  await page.reload()
  await expect(first).toHaveValue(old)
  await expect(page.locator("#ticks input")).toHaveValue("3")
})
test("touch controls adjust a scene and open a selection on mobile", async ({ browser }) => {
  const page = await browser.newPage({
    hasTouch: true,
    viewport: { width: 375, height: 812 },
    reducedMotion: "reduce",
  })
  try {
    await page.goto("/#hunt")
    const bar = page.locator("#time ui-slider-control")
    await bar.tap({ position: { x: 45, y: 14 } })
    expect(Number(await page.locator("#time input").inputValue())).toBeLessThan(20)
    await page.locator("#announcement button").tap()
    await page.locator('#announcement ui-select-item[value="Build contest at sunset"]').tap()
    await expect(page.locator("#list .mc-list")).toContainText("Build contest at sunset")
  } finally {
    await page.close()
  }
})

test.describe("frame inspection", () => {
  test.use({ hasTouch: true, viewport: { width: 375, height: 812 } })
  test("touch and keyboard follow the same paused timeline", async ({ page }) => {
    for (const [path, container, start] of [
      ["/showcase/", ".preview", 34],
      ["/docs/animations/", ".sample", 0],
    ] as const) {
      await page.goto(path)
      const panel = page.locator(container).first()
      const hud = panel.locator("[data-frame]")
      await expect(hud).toHaveAttribute("data-frame", String(start))
      const controls = await panel.locator("[data-frames]").boundingBox()
      const screen = await hud.boundingBox()
      expect(screen!.y + screen!.height).toBeLessThanOrEqual(controls!.y + 1)
      await panel.locator('[data-step="1"]').tap()
      await expect(hud).toHaveAttribute("data-frame", String(start + 1))
      await panel.locator('[data-step="-1"]').tap()
      await expect(hud).toHaveAttribute("data-frame", String(start))
      const play = panel.locator("[data-playback],#playback")
      await play.press("ArrowRight")
      await expect(hud).toHaveAttribute("data-frame", String(start + 1))
      await expect(play).toHaveAttribute("aria-label", /^Play preview/)
    }
  })
})

test("Sidebar score support changes the preview while preserving the edited YAML", async ({
  page,
  context,
}) => {
  await context.grantPermissions(["clipboard-read", "clipboard-write"])
  await page.goto("/playground/?feature=sidebar")
  await page.getByLabel("Row 2 label").fill("Coins")
  await page.getByLabel("Row 2 value").fill("35")
  const board = page.locator("#scene .mc-sidebar")
  await expect(board.locator(".score")).toHaveText(["Steve", "35", "world", "10"])
  const yaml = await page.locator("#yaml").textContent()
  expect(yaml).toContain("Coins")
  expect(yaml).toContain("35")
  await choose(page, "scores", "basic")
  await expect(board.locator(":scope > div + div > span:first-child")).toHaveText([
    "Player Steve",
    "Coins 35",
    "World world",
    "Online 10",
  ])
  await expect(board.locator(".score")).toHaveText(["3", "2", "1", "0"])
  await page.getByRole("button", { name: "Copy YAML" }).click()
  await expect.poll(() => page.evaluate(() => navigator.clipboard.readText())).toBe(yaml)
})

test("published TypeScript Shop matches the JVM Sidebar frames and can seek backwards", async ({
  page,
}) => {
  await page.goto("/developers/sidebar/")
  const example = page.locator("#shop")
  expect((await example.locator("#shop-code").textContent())?.trim()).toBe(
    readFileSync("src/lib/shop.ts", "utf8").trim(),
  )
  if (process.env.TITLEMANAGER_SITE_BUILD === "1") {
    const download = example.getByRole("link", { name: "browser ZIP" })
    await expect(download).toHaveAttribute("href", /\/builds\/.*\/titlemanager-browser-.*\.zip/)
    const archive = await page.request.get((await download.getAttribute("href"))!)
    const files = unzipSync(await archive.body())
    for (const file of [
      "TitleManager-minecraft-sidebar.d.mts",
      "TitleManager-minecraft-sidebar.mjs",
    ]) {
      const path = "@titlemanager/sidebar/" + file
      expect(readFileSync("src/generated/sidebar/" + file).equals(files[path])).toBe(true)
    }
  }
  const board = example.locator(".mc-sidebar")
  const [alice, bob] = readFileSync("../scripts/contracts/sidebar.txt", "utf8").split("\n")
  async function check(line: string) {
    const [, title, , ...rows] = line.split("|")
    await expect(board.locator(":scope > div:first-child")).toHaveText(title)
    await expect(board.locator(":scope > div + div")).toHaveText(
      rows.map((row) => {
        const [, text, value] = row.split(":")
        return text + (value === "-" ? "" : value)
      }),
    )
    await expect(example.locator("output")).toContainText("175 ms")
  }
  await check(alice)
  await choose(page, "viewer", "Bob")
  await check(bob)
  const play = page.getByLabel("Play preview of Shop")
  await play.press("ArrowLeft")
  await expect(board.locator(":scope > div:first-child")).toHaveText("Sh")
  await play.press("ArrowRight")
  await check(bob)
  await play.click()
  await page.getByLabel("Pause preview of Shop").click()
  await expect(play).toBeVisible()
})
