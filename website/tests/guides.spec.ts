import { test, expect, type Page } from "@playwright/test"
import { readFileSync } from "node:fs"

test("the guides use the published Bukkit API in all three build tools", async ({ page }) => {
  const properties = readFileSync("../gradle.properties", "utf8")
  const version = properties.match(/^titleManagerJvmVersion=(\S+)/m)![1]
  await page.goto("/developers/")
  const setup = page.locator("#bukkit-api")
  await expect(setup).not.toContainText(/syncPublicMavenRepository|file:\/\/|\/path\/to\//)
  const snippets = setup.locator("pre")
  await expect(snippets).toHaveCount(3)
  for (const snippet of await snippets.all()) {
    await expect(snippet).toContainText("https://repo.tarkan.dev")
    await expect(snippet).toContainText("bukkit-api")
    await expect(snippet).toContainText(version)
  }
  await page.goto("/reference/")
  await expect(page.locator(".lead")).not.toContainText(/SNAPSHOT|development build|latest/)
})

test("developer navigation follows the build, plugin setup, working displays and lifecycle", async ({
  page,
}) => {
  await page.goto("/developers/")
  const next = page.locator('article a[rel="next"]')
  await expect(page.locator("#contents [aria-current]")).toHaveText("Build setup")
  await expect(page.locator("#gradle-picker button")).toBeInViewport()
  await expect(page.locator("#connect")).toHaveCount(0)
  await next.click()
  await expect(page).toHaveURL("/developers/bukkit-service/")
  await expect(page.locator("#plugin-depend")).toContainText("main: dev.example.levels.LevelUp")
  await next.click()
  await expect(page).toHaveURL("/developers/actionbar/")
  await expect(page.locator("#send-level")).toContainText("api.getActionbars().send")
  await next.click()
  await expect(page.locator("#messages .mc-action")).toContainText("LEVEL UP!")
  await next.click()
  await expect(page.locator("#titles .mc-title")).toHaveText("Level 32")
  await next.click()
  await expect(page.locator("#sidebar .mc-sidebar .score")).toHaveText(["2", "1", "0"])
  await next.click()
  await expect(page.locator("#player-list .mc-list")).toContainText("Welcome, Steve!")
  await page.setViewportSize({ width: 375, height: 812 })
  await page.locator("#jump button").click()
  await page.locator('#jump ui-select-item[value="/developers/sessions/"]').click()
  await expect(page).toHaveURL("/developers/sessions/")
  await expect(page.locator("#sessions .mc-list")).toContainText("Level up!")
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(375)
  await page.locator('article a[rel="prev"]').click()
  await expect(page).toHaveURL("/developers/timed-messages/")
  await expect(page.locator("#jump ui-select-value")).toHaveText("Timed messages")
  await page.locator('article a[rel="prev"]').click()
  await expect(page).toHaveURL("/developers/boss-bar/")
  await page.locator('article a[rel="prev"]').click()
  await expect(page).toHaveURL("/developers/player-list/")
  await expect(page.locator("#jump ui-select-value")).toHaveText("Player list")
})

test("old topic, setting and command bookmarks land on the corresponding new pages", async ({
  page,
}) => {
  for (const [from, to] of [
    ["/docs/#guide-0", "/docs/install/"],
    ["/docs/#welcome-example", "/docs/install/#welcome-example"],
    ["/docs/#sidebar", "/docs/sidebar/"],
    ["/docs/#guide-1", "/docs/migration/"],
    ["/docs/#command-2", "/docs/commands/#command-2"],
    ["/docs/#service", "/developers/bukkit-service/"],
    ["/developers/#level-up", "/developers/actionbar/"],
    ["/reference/#file-15", "/reference/compatibility/"],
    ["/reference/#r-8-4", "/reference/sidebar/#r-8-4"],
    ["/reference/scoreboard/", "/reference/sidebar/"],
    ["/reference/announcer/", "/reference/announcements/"],
    ["/reference/hooks/", "/docs/migration/"],
    ["/reference/integrations/", "/docs/migration/"],
    ["/reference/#file-11", "/docs/migration/"],
    ["/reference/#r-12-0", "/reference/countdowns/#r-12-0"],
  ]) {
    await page.goto(from, { waitUntil: "commit" })
    await expect(page).toHaveURL(to)
    await expect(page.locator("article h1")).toHaveCount(1)
    if (to.includes("#")) await expect(page.locator("article :target")).toBeInViewport()
  }
})

test("mobile reference pages lead with the topic and open matching settings directly", async ({
  page,
}) => {
  await page.setViewportSize({ width: 375, height: 812 })
  await page.goto("/reference/sidebar/")
  await expect(page.getByRole("heading", { name: "sidebar.yml", level: 1 })).toBeInViewport()
  await page.goto("/reference/")
  await page.locator("#filter").fill("firstJoin")
  await page.locator("#files").getByRole("link", { name: "firstJoin", exact: true }).first().click()
  await expect(page).toHaveURL(/\/reference\/welcome\/#r-3-\d+$/)
  await expect(page.locator("tr:target")).toBeInViewport()
  await expect(page.locator("tr:target td").first()).toHaveText("firstJoin")
})

test("the docs landing page uses the standard page gutters and vertical spacing", async ({
  page,
}) => {
  for (const width of [390, 821, 1440]) {
    await page.setViewportSize({ width, height: 900 })
    await page.goto("/download/")
    const heading = page.locator("main h1")
    const origin = await heading.boundingBox()
    const footer = page.locator("footer")
    const margin = await footer.evaluate((el) => getComputedStyle(el).marginTop)
    await page.goto("/docs/")
    await expect(footer).toHaveCSS("margin-top", margin)
    const title = await heading.boundingBox()
    expect(title!.x).toBe(origin!.x)
    expect(title!.y).toBe(origin!.y)
    const choices = page.getByRole("navigation", { name: "Choose your documentation" })
    const bounds = await choices.boundingBox()
    expect(bounds!.x).toBe(origin!.x)
    expect(bounds!.width).toBe(origin!.width)
  }
})

test("the guide sidebar and page navigation meet the footer", async ({ page }) => {
  for (const [width, path] of [
    [1280, "/docs/install/"],
    [1440, "/developers/api/"],
    [1280, "/reference/sidebar/"],
    [390, "/docs/install/"],
  ] as const) {
    await page.setViewportSize({ width, height: 900 })
    await page.goto(path)
    await page.evaluate(() => document.fonts.ready)
    const gaps = await page.evaluate(() => {
      const top = document.querySelector("footer")!.getBoundingClientRect().top
      return [...document.querySelectorAll(".pager, aside:has(#contents)")]
        .filter((element) => element.matches(".pager") || matchMedia("(min-width: 1100px)").matches)
        .map((element) => top - element.getBoundingClientRect().bottom)
    })
    expect(gaps, path).toEqual(width === 390 ? [0] : [0, 0])
  }
})

test("the sidebar restores its position before the components load and keeps visible links still", async ({
  page,
}) => {
  await page.setViewportSize({ width: 1280, height: 800 })
  await page.goto("/docs/install/")
  const rail = page.locator("#contents ui-accordion")
  const selected = rail.locator('a[aria-current="page"]')
  await expect(selected).toHaveCSS("box-shadow", "none")
  await expect(selected).toHaveCSS("border-inline-start-width", "0px")
  const admins = rail.getByRole("button", { name: "Server admins" })
  await admins.click()
  await page.locator("#minecraft-version button").click()
  await page.locator('#minecraft-version ui-select-item[value="1.8"]').click()
  const link = rail.locator('a[href="/developers/getting-started/"]')
  await rail.evaluate((el) => (el.scrollTop = 16))
  const before = await link.boundingBox()
  await page.evaluate(() => window.scrollTo(0, 130))
  expect(await link.boundingBox()).toEqual(before)

  // Hold back deferred modules to inspect the first layout a reader sees.
  let release!: () => void
  const waiting = new Promise<void>((resolve) => (release = resolve))
  await page.route("**/*.js", async (route) => {
    await waiting
    await route.continue()
  })
  try {
    await link.click({ noWaitAfter: true })
    await page.waitForURL("/developers/getting-started/", { waitUntil: "commit" })
    await page.locator("article").waitFor({ state: "attached" })
    await page.evaluate(() => document.fonts.ready)
    await expect(admins).toHaveAttribute("aria-expanded", "false")
    await expect(page.locator("#minecraft-patch")).toBeVisible()
    expect(await link.boundingBox()).toEqual(before)
  } finally {
    release()
  }
  await page.waitForLoadState("load")
  expect(await link.boundingBox()).toEqual(before)
  await page.goBack()
  await expect(admins).toHaveAttribute("aria-expanded", "false")
  expect(await link.boundingBox()).toEqual(before)
})

test("the sidebar keeps collapsed groups between topics and opens the destination group", async ({
  page,
}) => {
  await page.goto("/docs/server/")
  const developers = page.locator("#contents").getByRole("button", { name: "Developers" })
  await developers.click()
  await expect(developers).toHaveAttribute("aria-expanded", "false")
  await page.locator("#contents").getByRole("link", { name: "Sidebar", exact: true }).click()
  await expect(page).toHaveURL("/docs/sidebar/")
  await expect(developers).toHaveAttribute("aria-expanded", "false")
  await page.goto("/developers/titles/")
  await expect(developers).toHaveAttribute("aria-expanded", "true")
  await expect(page.locator("#contents [aria-current]")).toBeInViewport()
})

test("the documentation index follows links across guides and keeps the selected topic in view", async ({
  page,
}) => {
  await page.setViewportSize({ width: 1220, height: 660 })
  await page.goto("/docs/sidebar/")
  const index = page.locator("#contents")
  const topic = index.locator('a[aria-current="page"]')
  await expect(topic).toHaveText("Sidebar")
  const admins = index.getByRole("button", { name: "Server admins" })
  await admins.press("Enter")
  await expect(admins).toHaveAttribute("aria-expanded", "false")
  await expect(admins).toBeFocused()
  await admins.press("Space")
  await expect(topic).toBeVisible()
  await index.getByRole("link", { name: "API reference" }).click()
  await expect(page).toHaveURL("/developers/api/")
  await expect(topic).toHaveText("API reference")
  await expect(topic).toBeInViewport({ ratio: 0.99 })
  await index.getByRole("link", { name: "sidebar.yml" }).click()
  await expect(page).toHaveURL("/reference/sidebar/")
  const groups = [
    "Labels and values",
    "Row numbers",
    "World layouts",
    "Legacy line order",
    "Existing millisecond intervals",
  ]
  await expect(page.locator("#file-8 h2:visible")).toHaveText(groups)
  await expect(page.locator("#file-8 table:visible")).toHaveCount(groups.length)
  await expect(topic).toHaveText("sidebar.yml")
  await expect(topic).toBeInViewport({ ratio: 0.99 })
  const search = index.getByRole("button", { name: "Search docs" })
  await search.press("Enter")
  await expect(page.locator("#finder input")).toBeFocused()
  await page.locator("#finder input").fill("Developers Player list")
  await expect(page.locator('ui-command-item[value="/developers/player-list/"]')).toBeVisible()
  await page.keyboard.press("Escape")
  await expect(page.locator("#finder input")).toHaveValue("")
  await page.keyboard.press("Escape")
  await expect(search).toBeFocused()
})

async function choose(page: Page, id: string, value: string) {
  const picker = page.locator("#" + id + "-picker")
  await picker.locator("button").click()
  await picker.locator('ui-select-item[value="' + value + '"]').click()
}

test("all developer samples follow the selected language independently of the build tool", async ({
  page,
  context,
}) => {
  await context.grantPermissions(["clipboard-read", "clipboard-write"])
  await page.goto("/developers/")
  const programs = page.locator('[data-preference="language"] pre:visible')
  const samples: [string, RegExp, RegExp][] = [
    ["getting-started", /api\.getActionbars\(\)\.send[\s\S]*;/, /api\.actionbars\.send/],
    ["api-only", /api\.getActionbars\(\)\.send[\s\S]*;/, /api\.actionbars\.send/],
    ["boss-bar", /Math.min/, /coerceAtMost/],
    ["timed-messages", /session.setText/, /session.text =/],
    [
      "bukkit-service",
      /var api = TitleManagerServices\.requireFor/,
      /val api = TitleManagerServices\.requireFor/,
    ],
    ["actionbar", /class LevelUp extends/, /class LevelUp :/],
    ["messages", /getConfig\(\)/, /config.getString/],
    ["titles", /Timing.Companion/, /Timing\(200u/],
    ["sidebar", /List.of/, /listOf/],
    ["player-list", /player.getName\(\)/, /player.name/],
    ["sessions", /session::close/, /session.close\(\)/],
    [
      "optional",
      /var api = TitleManagerServices\.findFor/,
      /TitleManagerServices\.findFor\(this\)\s+\} else null/,
    ],
  ]
  await choose(page, "gradle", "xml")
  await expect(page.locator("#gradle-xml")).toContainText("<scope>provided</scope>")
  for (const [path, java] of samples) {
    await page.goto("/developers/" + path + "/")
    await expect(programs).toContainText(java)
  }
  await choose(page, "optional-service", "kotlin")
  for (const [path, , kotlin] of samples) {
    await page.goto("/developers/" + path + "/")
    await expect(programs).toContainText(kotlin)
  }
  await page.goto("/developers/player-list/")
  await page.getByRole("button", { name: "Copy Player list", exact: true }).click()
  await expect
    .poll(() => page.evaluate(() => navigator.clipboard.readText()))
    .toBe(await page.locator("#set-list-kotlin").textContent())
  await page.goto("/docs/#bukkit-api", { waitUntil: "commit" })
  await expect(page).toHaveURL("/developers/")
  await expect(page.locator("#gradle-picker ui-select-value")).toHaveText("Maven")
  await page.getByRole("button", { name: "Copy Bukkit API dependency" }).click()
  await expect
    .poll(() => page.evaluate(() => navigator.clipboard.readText()))
    .toContain("<artifactId>bukkit-api</artifactId>")
  await choose(page, "gradle", "groovy")
  await expect(page.locator("#gradle-groovy")).toContainText(
    "compileOnly 'dev.tarkan.titlemanager:",
  )
  await page.goto("/developers/bukkit-service/")
  await expect(page.locator("#service-picker ui-select-value")).toHaveText("Kotlin")
  await choose(page, "service", "java")
  await expect(programs).toContainText("var api")
  await page.goto("/developers/")
  await expect(page.locator("#gradle-groovy")).toBeVisible()
  await expect(page.locator("#gradle")).toBeHidden()
  await choose(page, "gradle", "kotlin")
  await expect(page.locator("#gradle")).toBeVisible()
})
test("server features place working previews and YAML together on desktop and phones", async ({
  page,
}) => {
  for (const id of [
    "guide-0",
    "sidebar",
    "actionbar",
    "boss-bar",
    "player-list",
    "announcements",
    "countdown",
    "showcase",
  ]) {
    await page.goto(id === "guide-0" ? "/docs/install/" : "/docs/" + id + "/")
    const row = page.locator("#" + id)
    const preview = row.locator(".minecraft")
    await expect(preview.locator(".mc-hotbar")).toBeVisible()
    await expect(row.locator('pre[data-language="yaml"]')).toBeVisible()
    const heading = await row.locator("h1").boundingBox()
    expect((await preview.boundingBox())!.x).toBeGreaterThan(heading!.x + heading!.width)
  }
  await page.setViewportSize({ width: 375, height: 812 })
  await page.locator("#jump button").click()
  await page.locator('#jump ui-select-item[value="/docs/sidebar/"]').click()
  await expect(page).toHaveURL("/docs/sidebar/")
  await expect(page.locator("#sidebar .mc-sidebar")).toContainText("Survival")
  const expected = await page.locator("#example-sidebar").textContent()
  await page.locator('#sidebar a[href^="/playground/"]').click()
  await expect(page.locator("#message")).toHaveValue("Survival")
  expect(await page.locator("#yaml").textContent()).toEqual(expected)
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(375)
})

test("links within the guides resolve to the intended example, setting or API overload", () => {
  const origin = "https://titlemanager.tarkan.dev"
  const sitemap = readFileSync("dist/sitemap.xml", "utf8")
  const urls = Array.from(sitemap.matchAll(/<loc>(.*?)<\/loc>/g), (m) => new URL(m[1]))
  const read = (url: URL) =>
    readFileSync("dist" + url.pathname + (url.pathname.endsWith("/") ? "index.html" : ""), "utf8")
  const missing: string[] = []
  for (const url of urls.filter((url) => /^\/(docs|developers|reference)\//.test(url.pathname))) {
    for (const [, href] of read(url).matchAll(/<a\s[^>]*?href="([^"]+)"/g)) {
      const target = new URL(href, url)
      if (target.origin !== origin || !target.hash) continue
      if (!read(target).includes('id="' + decodeURIComponent(target.hash.slice(1)) + '"'))
        missing.push(url.pathname + " → " + href)
    }
  }
  expect(missing).toEqual([])
})

test("the command reference lists the permission nodes declared by the plugin", async ({
  page,
}) => {
  const plugin = readFileSync("../apps/bukkit-plugin/src/main/resources/plugin.yml", "utf8")
  await page.goto("/docs/commands/")
  const nodes = await page.locator('article [id^="command-"] > code:last-child').allTextContents()
  const declared = Array.from(
    plugin.matchAll(/^  (titlemanager\.command\.[\w.]+):/gm),
    (match) => match[1],
  )
  expect([...new Set(nodes)].sort()).toEqual(declared.sort())
  await expect(page.locator("#update-notify")).toContainText("titlemanager.update.notify")
  const links = page.locator('nav[aria-label="Command guides"] a')
  const pages = await links.evaluateAll((items) => items.map((item) => item.getAttribute("href")!))
  expect([...pages].sort()).toEqual(
    [
      "actionbar",
      "animations",
      "announce",
      "bossbar",
      "countdown",
      "diagnostics",
      "reload",
      "title",
      "toggle",
      "version",
    ].map((name) => "/docs/commands/" + name + "/"),
  )
  const migration = page.getByRole("table", { name: "2.x to 3.x command permissions" })
  const broadcast = migration
    .getByRole("row")
    .filter({ hasText: "titlemanager.command.abroadcast" })
  await expect(broadcast).toContainText("titlemanager.command.actionbar.broadcast")
  await expect(broadcast).toContainText("clearall")
  await expect(migration).toContainText("titlemanager.command.scoreboard")
  await expect(migration).toContainText("titlemanager.command.sidebar.toggle")
  await expect(page.locator("#command-title-send")).toContainText(
    "titlemanager.command.title.message",
  )
  await expect(page.locator("#command-toggle-background-actionbar")).toContainText("In game only")
  await page.goto("/manual/permissions/")
  const linksToActions = page.locator("article table tbody a")
  await expect(linksToActions).toHaveCount(nodes.length)
  await expect(linksToActions.filter({ hasText: "/tm title send" })).toHaveCount(1)
  for (const path of pages) {
    await page.goto(path)
    await expect(page.locator("article h1")).toHaveText("/tm " + path.split("/")[3])
    await expect(page.locator("article pre").first()).toBeVisible()
    await expect(page.locator("article")).toContainText("titlemanager.command.")
  }
})

test("the Announcement guide explains how to preview before enabling automatic delivery", async ({
  page,
}) => {
  await page.goto("/docs/announcements/")
  const instructions = await page.locator("article section > div").first().innerText()
  expect(instructions).toMatch(
    /enabled: false.*tm reload.*tm announce preview event.*enabled: true.*tm announce schedules/s,
  )
  await expect(page.locator("#example-announce")).toContainText("interval: 5m")
})

test("documentation starts with an audience choice and direct routes to common tasks", async ({
  page,
}) => {
  await page.goto("/docs/")
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Documentation")
  const landing = page.getByRole("main")
  const audiences = landing.getByRole("navigation", { name: "Choose your documentation" })
  await expect(audiences.getByRole("link")).toHaveCount(2)
  await expect(landing.getByRole("link", { name: "Release notes" })).toHaveAttribute(
    "href",
    /TitleManager\/releases$/,
  )
  await landing.getByRole("button", { name: "Search docs" }).click()
  await page.locator("#finder input").fill("install")
  await expect(page.locator('ui-command-item[value="/docs/install/"]')).toBeVisible()
  await page.keyboard.press("Escape")
  await page.keyboard.press("Escape")
  await audiences.getByRole("link", { name: "Developers" }).click()
  await expect(page).toHaveURL("/developers/getting-started/")
  await expect(page.locator("#first-call")).toContainText("api.getActionbars().send")
  await expect(page.locator(".mc-action")).toContainText("LEVEL 32")
  await expect(page.locator('article a[rel="next"]')).toHaveAttribute("href", "/developers/")
  await page.goBack()
  await landing.getByRole("link", { name: "Install TitleManager" }).click()
  await expect(page).toHaveURL("/docs/install/")
  await page.setViewportSize({ width: 375, height: 812 })
  await page.goto("/docs/")
  await expect(audiences.getByRole("link", { name: "Developers" })).toBeInViewport()
  await audiences.getByRole("link", { name: "Server admins" }).click()
  await expect(page).toHaveURL("/docs/getting-started/")
  await expect(page.locator("#contents [aria-current]")).toHaveText("Getting Started")
  await expect(page.locator(".mc-subtitle:visible")).toBeInViewport()
  await expect(page.getByRole("radio", { name: "First join" })).toBeChecked()
  await expect(page.locator(".mc-subtitle:visible")).toHaveText("Type /help for commands.")
  await page.getByRole("radio", { name: "Rejoin" }).click()
  await expect(page.locator(".mc-subtitle:visible")).toHaveText("Players online: 10")
  await expect(page.locator("#starter-welcome")).toContainText("firstJoin:")
  await page.locator('article a[rel="next"]').click()
  await expect(page).toHaveURL("/docs/server/")
  await expect(page.locator("#display button")).toBeInViewport()
  await page.locator('article a[rel="next"]').click()
  await expect(page).toHaveURL("/docs/install/")
  await page.locator("#guide-pages").getByRole("link", { name: "Server admins" }).click()
  await expect(page).toHaveURL("/docs/getting-started/")
})

test("server admins can compare all five displays and find the corresponding setting", async ({
  page,
}) => {
  await page.goto("/docs/server/")
  for (const [id, file, selector, target] of [
    ["welcome", "welcome", ".mc-title", "install"],
    ["sidebar", "sidebar", ".mc-sidebar", "sidebar"],
    ["hint", "actionbar", ".mc-action", "actionbar"],
    ["hunt", "boss-bars", ".mc-boss", "boss-bar"],
    ["list", "player-list", ".mc-list", "player-list"],
  ]) {
    await page.locator("#display button").click()
    const option = page.locator('#display ui-select-item[value="' + id + '"]')
    const icon = await option.locator("ui-select-item-icon svg").getAttribute("data-icon")
    await option.click()
    await expect(page.locator("#display ui-select-value-icon svg")).toHaveAttribute(
      "data-icon",
      icon!,
    )
    const preview = page.locator("[data-display]:visible")
    await expect(preview).toHaveCount(1)
    await expect(preview.locator(selector)).toBeVisible()
    await expect(preview.getByRole("link", { name: file + ".yml" })).toHaveAttribute(
      "href",
      "/reference/" + file + "/",
    )
    await expect(preview.locator('a[href^="/docs/"]')).toHaveAttribute(
      "href",
      "/docs/" + target + "/",
    )
  }
})

test("PlaceholderAPI and API-only guides link to copyable settings and rendered results", async ({
  page,
}) => {
  await page.goto("/docs/placeholders/")
  await page.locator("article .lead").getByRole("link", { name: "PlaceholderAPI" }).click()
  await expect(page).toHaveURL("/docs/placeholderapi/")
  const yaml = page.locator("#statistic-actionbar")
  await expect(yaml).toContainText("%{name}")
  await expect(yaml).toContainText("%{papi:statistic_mob_kills}")
  await expect(page.locator(".mc-action")).toContainText("Steve Mob kills: 42")
  await page.goto("/developers/getting-started/")
  await page.locator("article").getByRole("link", { name: "API-only mode" }).click()
  await expect(page).toHaveURL("/developers/api-only/")
  await expect(page.locator("#using-config")).toHaveText("usingConfig: false")
  await expect(page.locator(".mc-action")).toContainText("LEVEL 32")
})

test("everyday guides compare the actual settings and in-game results", async ({ page }) => {
  await page.goto("/docs/configuration/")
  await expect(page.locator(".mc-action:visible")).toHaveText("Default message")
  await page.getByRole("radio", { name: "Nether", exact: true }).click()
  await expect(page.locator(".mc-action:visible")).toHaveText("Nether override")
  await page.goto("/docs/formatting/")
  await page.setViewportSize({ width: 375, height: 812 })
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(375)
  await expect(page.locator("#mini-example")).toContainText("<gold>")
  await page.getByRole("radio", { name: "Legacy" }).click()
  await expect(page.locator("#legacy-example")).toBeVisible()
  await expect(page.locator("#mini-example")).toBeHidden()
  await page.goto("/docs/placeholders/")
  await expect(page.locator(".mc-action:visible")).toContainText("Steve 28 ms 10 online")
  await expect(page.locator("#player-values")).toContainText("%{ping} ms")
  await page.getByRole("radio", { name: "Level" }).click()
  await expect(page.locator(".mc-action:visible")).toContainText("Steve Level 32 10 online")
  await expect(page.locator("#player-level")).toContainText("Level %{level}")
  await expect(page.locator("#player-values")).toBeHidden()
  await page.goto("/docs/animations/")
  await expect(page.locator(".mc-action")).toContainText("Exploring")
  await expect(page.locator("#example-hint")).toContainText("wave:[ticks=3")
  await page.goto("/developers/boss-bar/")
  await expect(page.locator(".mc-boss")).toContainText("Level 32 / 40")
  await page.goto("/developers/timed-messages/")
  await expect(page.locator(".mc-action:visible")).toHaveText("Level up!")
  await page.getByRole("radio", { name: "After 40 ticks" }).click()
  await expect(page.locator(".mc-action:visible")).toContainText("Level 32")
})

test("settings links, browser Find and copying work across visible examples", async ({
  page,
  context,
}) => {
  await context.grantPermissions(["clipboard-read", "clipboard-write"])
  await page.goto("/reference/boss-bars/")
  const row = page
    .locator("tr")
    .filter({ has: page.getByText("bars.*.progress.follow", { exact: true }) })
  await row.getByRole("link", { name: /Follow a Countdown/ }).click()
  await expect(page.locator("#example-boss-bars-countdown h3")).toBeInViewport()
  await expect(page.locator("#example-boss-bars-countdown pre")).toContainText("follow: true")
  expect(
    await page.evaluate(() =>
      (window as unknown as { find: (s: string) => boolean }).find("transition: 300ms"),
    ),
  ).toBe(true)
  const capacity = page.locator("#example-boss-bars-capacity")
  await page
    .getByRole("navigation", { name: "Settings on this page" })
    .getByRole("link", { name: "Live player count" })
    .click()
  await expect(page).toHaveURL(/#example-boss-bars-capacity$/)
  await capacity.getByRole("button", { name: /Copy/ }).click()
  await expect
    .poll(() => page.evaluate(() => navigator.clipboard.readText()))
    .toBe(await capacity.locator("pre").textContent())
  await page.setViewportSize({ width: 320, height: 780 })
  await page.reload()
  await expect(capacity.locator("pre")).toContainText("transition: 300ms")
  await capacity.getByRole("link", { name: "bars.*.progress.transition" }).click()
  await expect(page.locator("tr:target td").first()).toHaveText("bars.*.progress.transition")
  await page.goto("/reference/")
  await page.locator("#filter").fill("shadow.opacity")
  await page.locator("#files").getByRole("link", { name: "styles.*.shadow.opacity" }).click()
  await expect(page.locator("#example-styles-shadows pre")).toContainText("opacity: 0.8")
  await expect(page.locator("body")).toHaveJSProperty("scrollWidth", 320)
})
test("hover and keyboard focus highlight full YAML lines in guides and reference", async ({
  page,
}) => {
  const highlighted = () =>
    page.locator("article :target [data-setting-code] pre").evaluate((pre) => {
      const css = getComputedStyle(pre)
      if (css.backgroundImage === "none") return []
      const lineHeight = parseFloat(css.lineHeight)
      const offsets = css.backgroundPositionY.split(", ")
      const lines = pre.textContent.split("\n")
      return css.backgroundSize.split(", ").flatMap((size, i) => {
        const [width, height] = size.split(" ")
        const first = Math.round((parseFloat(offsets[i]) - parseFloat(css.paddingTop)) / lineHeight)
        const count = Math.round(parseFloat(height) / lineHeight)
        return width === "100%" ? lines.slice(first, first + count) : ["partial line"]
      })
    })
  for (const path of ["/docs/placeholders/", "/reference/placeholder/"]) {
    await page.goto(path + "#example-placeholder-locale")
    const field = page.locator('[data-setting-path="numberFormat.format"]')
    await field.hover()
    await expect.poll(highlighted).toEqual(['  format: "#,##0.00"'])
    await page.locator('[data-setting-path="numberFormat"]').hover()
    await expect
      .poll(highlighted)
      .toEqual(["numberFormat:", "  enabled: true", '  format: "#,##0.00"'])
    await page.mouse.move(1, 1)
    await expect.poll(highlighted).toEqual([])
    await page.locator('[data-setting-path="locale"] a').first().focus()
    await expect.poll(highlighted).toEqual(["locale: en-US"])
    await field.locator('a[href="/docs/formats/#numbers"]').click()
    await expect(page.locator("#numbers h2")).toBeInViewport()
  }
  await page.goto("/docs/sidebar/#example-sidebar-values")
  await page.locator('[data-setting-path="rows[].value"]').hover()
  await expect.poll(highlighted).toEqual(['    value: "%{level}"', '    value: "%{online}"'])
})

test("version pills link the same display to the same requirements across the guides", async ({
  page,
}) => {
  for (const route of [
    "/docs/boss-bar/",
    "/developers/boss-bar/",
    "/docs/commands/bossbar/",
    "/reference/boss-bars/",
  ]) {
    await page.goto(route)
    const bar = page.locator('article a[data-support="bossBar"]').first()
    await expect(bar).toHaveText("Boss bars 1.9+")
    await expect(bar).toHaveAttribute("href", "/reference/compatibility/#support-bossBar")
  }
  await page.locator('[data-setting-path="bars.*.effects.fog"] a[data-support]').click()
  await expect(page.locator("article :target")).toContainText("1.13.1+")
  await expect(page.locator("article :target")).toContainText(
    "turning on either effect turns on both",
  )
  await expect(page.locator("article :target")).toBeInViewport()
  await expect(page.locator("#support-actionbar")).toContainText("1.10.2")
  await expect(page.locator("#support-playerList")).toContainText("1.16.1")
})

test("examples distinguish baseline support from optional formatting on small screens", async ({
  page,
}) => {
  await page.setViewportSize({ width: 320, height: 780 })
  await page.goto("/docs/sidebar/")
  await expect(page.locator('article [data-support="sidebar"]')).toHaveText("Sidebar 1.8+")
  const preview = page.locator("#example")
  await expect(preview.locator('[data-support="scores"]')).toHaveText("Score formatting 1.20.3+")
  await preview.locator('[data-support="icons"]').click()
  const details = page.locator("#support-icons")
  await expect(details).toBeInViewport()
  await expect(details).toContainText("1.21.9+")
  await expect(details).toContainText("server and client")
  await expect(details).toContainText("fallback")
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(320)
  await page.goto("/reference/")
  await page.locator("#filter").fill("1.21.4")
  await page.locator("#files").getByRole("link", { name: "styles.*.shadow", exact: true }).click()
  await expect(page.locator('article :target [data-support="shadows"]').first()).toBeVisible()
})

test("the Minecraft picker remembers a range and marks each feature independently", async ({
  page,
}) => {
  const version = page.locator("#minecraft-version")
  const patch = page.locator("#minecraft-patch")
  const pick = async (control: typeof version, value: string) => {
    await control.locator("button").click()
    await control.locator('ui-select-item[value="' + value + '"]').click()
  }
  await page.goto("/docs/sidebar/")
  await expect(version.locator("ui-select-value")).toHaveText("All versions")
  await expect(patch).toBeHidden()
  await pick(version, "1.20.3")
  await expect(version.locator("ui-select-value")).toHaveText("1.20.3 – 1.21.3")
  await expect(page.locator('#example [data-support="scores"]')).toHaveAttribute(
    "data-match",
    "met",
  )
  await expect(page.locator('#example [data-support="icons"]')).toContainText("Fallback")
  await page.locator('#example [data-support="icons"]').click()
  await expect(page.locator("#support-icons [data-support]")).toContainText("Fallback")
  await expect(page.locator("[data-support=java]")).not.toHaveAttribute("data-match")
  await page.setViewportSize({ width: 320, height: 780 })
  await page.goto("/developers/player-list/")
  await expect(version.locator("ui-select-value")).toHaveText("1.20.3 – 1.21.3")
  await expect(page.locator(".mc-list")).toBeVisible()
  await pick(version, "1.8")
  const list = page.locator('article [data-support="playerList"]')
  await expect(list).toContainText("Check patch")
  await pick(patch, "1.8.8")
  await expect(list).toHaveAttribute("data-match", "met")
  await pick(patch, "1.8.9")
  await page.reload()
  await expect(list).toContainText("Unavailable")
  await expect(patch.locator("ui-select-value")).toHaveText("1.8.9")
  await version.locator("button").press("Enter")
  await page.keyboard.press("Home")
  await page.keyboard.press("Enter")
  await expect(patch).toBeHidden()
  await expect(list).not.toHaveAttribute("data-match")
  await page.reload()
  await expect(version.locator("ui-select-value")).toHaveText("All versions")
})

test("the compatibility table and HUD Designer distinguish selection from live delivery", async ({
  page,
}) => {
  await page.goto("/reference/compatibility/")
  const article = page.locator("article")
  await expect(article).toContainText("1.7.10 is unsupported")
  await expect(article).toContainText("Without a matching revision")
  await expect(article.locator('a[href$="/issues/885"]')).toBeVisible()
  await expect(article).toContainText("Verified Spigot builds on Java 11")
  await expect(article).toContainText("Verified Paper builds on Java 25")
  const partial = article.getByRole("row").filter({ hasText: "1.8.9" })
  await expect(partial).toContainText("default")
  await expect(partial).toContainText("Partial")
  const guide = await page.request.get("/ai/compatibility.md")
  expect(await guide.text()).toContain("| 1.16 | no | yes | RGB | custom | yes | Partial |")
})
