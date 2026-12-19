import { test, expect } from "@playwright/test"

const charts = "https://bstats.org/api/v1/plugins/7318/charts/**"
const halfHour = 1800000
const now = Math.floor(Date.now() / halfHour) * halfHour

test("the homepage requests a single reading at the stats link, never on other pages", async ({
  page,
}) => {
  const requests: string[] = []
  await page.route(charts, (route) => {
    requests.push(route.request().url())
    return route.fulfill({ json: [[now, 1234]] })
  })
  await page.goto("/")
  const link = page.locator("#server-count")
  await expect(page.getByLabel("Play story")).toBeVisible()
  expect(requests).toEqual([])
  await link.scrollIntoViewIfNeeded()
  await expect(link).toHaveText("See stats from 1,234 servers running TitleManager")
  await expect(link).toHaveAttribute("href", "/stats/")
  await page.goto("/docs/")
  await expect(page.locator("body")).not.toContainText("1,234 servers")
  expect(requests).toEqual([
    "https://bstats.org/api/v1/plugins/7318/charts/servers/data?maxElements=1",
  ])
})

test("stale counts disappear and the stats page can recover from a bStats outage", async ({
  page,
}) => {
  let offline = true
  await page.route(charts, (route) => {
    if (route.request().url().endsWith("maxElements=1"))
      return route.fulfill({ json: [[now - 6 * halfHour, 919]] })
    if (offline) return route.fulfill({ status: 503 })
    return route.fulfill({
      json: route.request().url().includes("maxElements") ? [[now, 0]] : [{ name: "Paper", y: 2 }],
    })
  })
  await page.goto("/")
  const fallback = page.locator("#server-count")
  await Promise.all([page.waitForResponse(charts), fallback.scrollIntoViewIfNeeded()])
  await expect(fallback).toHaveText("Explore TitleManager usage")
  await fallback.click()
  await expect(page.locator("#activity-status")).toContainText("Couldn’t load")
  await expect(page.locator("#group-status")).toContainText("Couldn’t load")
  await expect(page.locator("#timeline")).toBeHidden()
  offline = false
  await page.getByRole("button", { name: "Refresh stats" }).click()
  await expect(page.locator("#servers strong")).toHaveText("0")
  await expect(page.locator("#ranking")).toContainText("Paper")
})

test("both activity series follow one time range and each breakdown uses its own total", async ({
  page,
}) => {
  await page.setViewportSize({ width: 375, height: 812 })
  await page.route(charts, (route) => {
    const url = route.request().url()
    if (url.includes("maxElements")) {
      const count = url.includes("/players/") ? 2000 : 100
      return route.fulfill({
        json: [
          [now - 336 * halfHour, count - 12],
          [now - halfHour, count - 1],
          [now, count],
        ],
      })
    }
    if (url.includes("/serverSoftware/"))
      return route.fulfill({
        json: [
          { name: "Paper", y: 60 },
          { name: "Spigot", y: 20 },
        ],
      })
    return route.fulfill({
      json: Array.from({ length: 8 }, (_, i) => ({ name: "1." + i, y: i + 1 })),
    })
  })
  await page.goto("/stats/")
  const counts = page.locator(".numbers strong")
  await expect(counts).toHaveText(["100", "2,000"])
  const slider = page.getByLabel("Inspect activity")
  await slider.press("ArrowLeft")
  await expect(counts).toHaveText(["99", "1,999"])
  await slider.press("ArrowLeft")
  await expect(counts).toHaveText(["—", "—"])
  await page.getByText("7 days", { exact: true }).click()
  await slider.press("Home")
  await expect(counts).toHaveText(["88", "1,988"])
  await expect(slider).toHaveAttribute("aria-valuetext", /88 servers, 1,988 players/)
  await page.getByText("30 days", { exact: true }).click()
  await expect(slider).toHaveValue("1440")
  await expect(page.locator("#ranking ui-meter")).toHaveCount(6)
  await page.getByRole("button", { name: "Show all 8" }).click()
  await expect(page.locator("#ranking ui-meter")).toHaveCount(8)
  await page.locator("#breakdown button").click()
  await page.locator('ui-select-item[value="serverSoftware"]').click()
  await expect(page.locator("#group-status")).toContainText("80 servers")
  await expect(page.locator("#ranking .share")).toHaveText(["75%", "25%"])
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(375)
})
