import { test, expect } from "@playwright/test"
import { readFileSync, readdirSync } from "node:fs"
import { unzipSync } from "fflate"

const origin = "https://titlemanager.tarkan.dev"
const read = (file: string) => readFileSync("dist/" + file, "utf8")

test("the sitemap covers every page and each canonical URL resolves to distinct content", () => {
  const files = new Set(readdirSync("dist", { recursive: true, encoding: "utf8" }))
  for (const obsolete of [
    "hud-preview/index.html",
    "web-viewer.html",
    "manual/web-viewer/index.html",
  ])
    expect(files.has(obsolete), obsolete).toBe(false)
  const locations = Array.from(read("sitemap.xml").matchAll(/<loc>(.*?)<\/loc>/g), (m) => m[1])
  const redirects = new Map([
    ["docs/commands/playerlist/index.html", "/docs/commands/toggle/#playerlist"],
    ["docs/commands/sidebar/index.html", "/docs/commands/toggle/#sidebar"],
    ["reference/scoreboard/index.html", "/reference/sidebar/"],
    ["reference/announcer/index.html", "/reference/announcements/"],
    ["reference/hooks/index.html", "/docs/migration/"],
    ["reference/integrations/index.html", "/docs/migration/"],
  ])
  for (const [file, target] of redirects) {
    expect(read(file)).toContain('http-equiv="refresh" content="0;url=' + target + '"')
    expect(read(file)).toContain('rel="canonical" href="' + origin + target + '"')
    expect(read(file)).toContain('content="noindex"')
  }
  const pages = Array.from(files).filter(
    (file) =>
      file.endsWith(".html") &&
      !file.endsWith("/navigation.html") &&
      !redirects.has(file) &&
      file !== "404.html" &&
      file !== "features/index.html" &&
      !file.startsWith("learn/"),
  )
  for (const file of files) {
    if (!file.startsWith("learn/") || !file.endsWith(".html")) continue
    expect(read(file)).toContain('http-equiv="refresh" content="0;url=/playground/')
  }
  expect(read("llms.txt")).not.toContain("/learn/")
  const canonical = new Set<string>()
  const titles = new Set<string>()
  const descriptions = new Set<string>()
  const failures = new Set<string>()
  for (const file of pages) {
    const html = read(file)
    const path = file.replace(/(^|\/)index\.html$/, "$1").replace(/\.html$/, "")
    const url = new URL("/" + path, origin).href
    canonical.add(url)
    if (!html.includes('<link rel="canonical" href="' + url + '"'))
      failures.add(file + " canonical")
    if (!html.includes('rel="ai-catalog"')) failures.add(file + " AI discovery")
    const title = html.match(/<title>(.+?)<\/title>/)?.[1]
    const description = html.match(/<meta name="description" content="([^"]+)"/)?.[1]
    if (title) titles.add(title)
    if (description) descriptions.add(description)
    for (const [, href] of html.matchAll(/<(?:a|link)\s[^>]*?\bhref=["']?([^\s>"']+)/g)) {
      if (href.startsWith("#")) continue
      const target = new URL(href, url)
      if (target.origin !== origin) continue
      const asset =
        decodeURIComponent(target.pathname.slice(1)) +
        (target.pathname.endsWith("/") ? "index.html" : "")
      if (!files.has(asset) && !files.has(asset + ".html")) failures.add(file + " → " + asset)
    }
  }
  expect([...failures]).toEqual([])
  expect(titles.size).toBe(pages.length)
  expect(descriptions.size).toBe(pages.length)
  expect(locations.sort()).toEqual([...canonical].sort())
  expect(read("robots.txt")).toContain("Sitemap: " + origin + "/sitemap.xml")
})

test("AI discovery leads to the published configuration and downloadable skill", () => {
  const links = read("llms.txt")
  expect(links).toContain(origin + "/configuration.md")
  expect(links).toContain(origin + "/ai/prompt.md")
  expect(links).toContain(origin + "/ai/docs.md")
  expect(links).toContain(origin + "/developers/")
  const catalog = JSON.parse(read(".well-known/ai-catalog.json"))
  const skill = catalog.entries.find(
    (entry: { type: string }) => entry.type === "application/agent-skills+zip",
  )
  expect(new URL(skill.url).origin).toBe(origin)
  const archive = unzipSync(readFileSync("dist" + new URL(skill.url).pathname))
  expect(Object.keys(archive)).toContain("titlemanager-minecraft-config/SKILL.md")
})

test("the assistant can follow the live instructions to every Markdown topic and example", () => {
  const prompt = read("ai/prompt.md")
  const index = read("ai/docs.md")
  expect(prompt).toContain(origin + "/ai/docs.md")
  expect(prompt).toContain("greet every player")
  expect(index).toContain(origin + "/ai/welcome.md")
  expect(read("ai/welcome.md")).toContain("firstJoin.subtitle")
  expect(read("ai/validation.md")).toContain("java -jar TitleManager.jar ./candidate --json")
  expect(read("ai/commands.md")).toContain("/tm reload")
  expect(read("ai/animations.md")).toContain("quest-shine.txt")
  const topics = readdirSync("dist/ai").filter((file) => file.endsWith(".md"))
  for (const file of topics) {
    if (file !== "prompt.md" && file !== "docs.md") expect(index).toContain(origin + "/ai/" + file)
  }
  for (const path of ["configuration.md", ...topics.map((file) => "ai/" + file)]) {
    const body = read(path)
    expect(body).toMatch(/^# /)
    for (const [, href] of body.matchAll(/\]\(([^)]+)\)/g)) {
      const target = new URL(href, origin + "/" + path)
      if (target.origin === origin)
        expect(read(target.pathname.slice(1)).length, path + " → " + href).toBeGreaterThan(0)
    }
  }
})

test("developer links open published Bukkit methods", () => {
  for (const page of readdirSync("dist/developers", { withFileTypes: true })) {
    if (!page.isDirectory()) continue
    const guide = read("developers/" + page.name + "/index.html")
    for (const [, path, method] of guide.matchAll(/href="\/(api\/javadoc\/[^"#]+)#([^"]+)"/g)) {
      expect(read(path), page.name + " → " + method).toContain('id="' + method + '"')
    }
  }
})

test("Javadoc search opens the first matching API class with Enter", async ({ page }) => {
  const errors: string[] = []
  page.on("pageerror", (error) => errors.push(error.message))
  await page.goto("/api/javadoc/")
  const field = page.locator("#search")
  await field.fill("TitleManagerServices")
  await expect(page.locator(".resultItem").first()).toContainText("TitleManagerServices")
  await field.press("Enter")
  await expect(page).toHaveTitle(/TitleManagerServices · TitleManager Bukkit Javadoc/)
  expect(errors).toEqual([])
})

test("Dokka mobile contents open and close with the generated navigation", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 850 })
  await page.goto("/api/core/")
  await page.locator("#toc-toggle").click()
  const link = page.locator("#sideMenu a").first()
  await expect(link).toBeVisible()
  await page.getByLabel("Close table of contents").click()
  await expect(link).toBeHidden()
})

test("Playground deep links lay out the right controls before the editor loads", async ({
  page,
}) => {
  await page.route("**/_astro/*.js", (route) => route.abort())
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto("/playground/?feature=boss-bar")
  await expect(page.locator("#visits")).toBeHidden()
  await expect(page.locator("#second")).toBeHidden()
  await expect(page.locator("#fillControl")).toBeVisible()
  await page.goto("/playground/?feature=sidebar&source=docs")
  await expect(page.locator("#rows [data-row]")).toHaveCount(5)
  await page.goto("/playground/")
  await expect(page.locator("#visits")).toBeVisible()
  await expect(page.locator("#stay")).toBeVisible()
})

test.describe("Initial HTML", () => {
  test.use({ javaScriptEnabled: false })
  test("Download reserves the stable release details before the picker loads", async ({ page }) => {
    await page.goto("/download/")
    const tag = await page.locator("#release ui-select-value").getAttribute("data-initial")
    expect(tag).toBeTruthy()
    await expect(page.locator("#jar")).toHaveText("Download " + tag + " .jar")
    await expect(page.locator("#info")).not.toBeEmpty()
  })

  test("Dokka lays out constructors and their parameters before the scripts run", async ({
    page,
  }) => {
    await page.goto("/api/bukkit/api/dev.tarkan.titlemanager.bukkit.api/-countdown-complete-event/")
    const fonts = page.locator('head link[rel="preload"][as="font"][crossorigin]')
    await expect(fonts).toHaveCount(3)
    for (const font of await fonts.all()) {
      const url = await font.evaluate((link: HTMLLinkElement) => link.href)
      expect((await page.request.get(url)).ok()).toBe(true)
    }
    const constructor = page.locator('.table-row[data-togglable="CONSTRUCTOR"]').first()
    await expect(constructor).toHaveAttribute("data-active", "")
    await expect(constructor.locator(".parameter").first()).toHaveCSS("display", "block")
  })

  test("the first story frame fits the viewport before JavaScript loads", async ({ page }) => {
    await page.goto("/")
    await page.evaluate(() => document.fonts.ready)
    const title = page.locator("#hud .mc-title")
    await expect(title).toHaveText("TitleManager")
    await expect(page.locator("#hud .mc-subtitle")).toContainText("Welcome, Steve!")
    for (const width of [360, 412, 768, 1440]) {
      await page.setViewportSize({ width, height: 840 })
      const box = await title.boundingBox()
      expect(box!.width).toBeGreaterThan(0)
      expect(box!.width).toBeLessThanOrEqual(width * 0.95)
    }
  })
})
