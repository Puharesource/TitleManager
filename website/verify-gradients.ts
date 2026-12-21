// Run the same production ES modules as the contract check in a real browser.
import { chromium } from "@playwright/test"

const browser = await chromium.launch()
try {
  const page = await browser.newPage()
  await page.route("https://contracts.test/**", async (route) => {
    const { pathname } = new URL(route.request().url())
    if (pathname === "/")
      return route.fulfill({ contentType: "text/html", body: "<!doctype html>" })
    if (
      pathname === "/modules/bukkit/defaults/src/main/resources/DefaultAnimations/left-to-right.txt"
    )
      return route.fulfill({ path: ".." + pathname, contentType: "text/plain" })
    if (!pathname.endsWith(".mjs")) return route.abort()
    return route.fulfill({ path: ".." + pathname, contentType: "text/javascript" })
  })
  await page.goto("https://contracts.test/")
  // Kotlin's bare test adapter executes the common formatting fixtures on import.
  for (const path of [
    "/scripts/contracts/color.mjs",
    "/scripts/contracts/minecraft-animations.mjs",
    "/scripts/contracts/formatting.mjs",
    "/build/js/packages/TitleManager-minecraft-formatting-test/kotlin/TitleManager-minecraft-formatting-test.mjs",
  ]) {
    await page.evaluate(async (entry) => {
      await import(entry)
    }, path)
  }
} finally {
  await browser.close()
}
