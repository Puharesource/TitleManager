// Run the same production ES modules as the contract check in a real browser.
import { chromium } from "@playwright/test"

const browser = await chromium.launch()
try {
  const page = await browser.newPage()
  await page.route("https://contracts.test/**", async (route) => {
    const { pathname } = new URL(route.request().url())
    if (pathname === "/")
      return route.fulfill({ contentType: "text/html", body: "<!doctype html>" })
    if (!pathname.endsWith(".mjs")) return route.abort()
    return route.fulfill({ path: ".." + pathname, contentType: "text/javascript" })
  })
  await page.goto("https://contracts.test/")
  await page.evaluate(async (entry) => {
    await import(entry)
  }, "/scripts/contracts/color.mjs")
} finally {
  await browser.close()
}
