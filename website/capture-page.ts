import type { drawFrame } from "./src/lib/hud"
import { chromium, type Page } from "@playwright/test"
import { textures } from "./src/lib/minecraft-assets"

export async function captureScreenshot(
  draw: (page: Page) => Promise<void>,
  inspect?: (page: Page) => Promise<void>,
) {
  const bundle = await Bun.build({ entrypoints: ["src/lib/hud.ts"], target: "browser" })
  // Playwright fulfills every request in memory. No web server or network fallback.
  const origin = "https://capture.invalid"
  const assets = new Map([
    ["/minecraft-hud.css", "src/generated/minecraft-hud.css"],
    ["/style.css", "src/style.css"],
    ["/@ui-sdk/core/layer.css", "node_modules/@ui-sdk/core/dist/layer.css"],
    ["/tailwindcss/theme.css", "node_modules/tailwindcss/theme.css"],
    ["/tailwindcss/utilities.css", "node_modules/tailwindcss/utilities.css"],
    ["/fonts/Minecraft.otf", "src/generated/fonts/Minecraft.otf"],
    ["/fonts/Minecraft-Bold.otf", "src/generated/fonts/Minecraft-Bold.otf"],
    ["/valley.svg", "public/valley.svg"],
  ])
  for (const texture of textures) assets.set("/minecraft/" + texture, "public/minecraft/" + texture)

  const browser = await chromium.launch()
  try {
    const page = await browser.newPage({
      viewport: { width: 1280, height: 720 },
      offline: true,
      serviceWorkers: "block",
      reducedMotion: "reduce",
    })
    const errors: string[] = []
    page.on("pageerror", (error) => errors.push(error.message))
    page.on("requestfailed", (request) => errors.push(request.url()))
    await page.route("**/*", async (route) => {
      const url = new URL(route.request().url())
      if (url.origin !== origin) return route.abort()
      if (url.pathname === "/") {
        return route.fulfill({
          contentType: "text/html",
          body: `<!doctype html><meta charset="utf-8">
          <link rel="stylesheet" href="/minecraft-hud.css"><link rel="stylesheet" href="/style.css">
          <style>body { margin: 0; background: #040613 url(/valley.svg) center/cover; height: 100vh }</style>
          <div class="minecraft"></div>`,
        })
      }
      if (url.pathname === "/hud.js")
        return route.fulfill({
          contentType: "text/javascript",
          body: await bundle.outputs[0].text(),
        })
      const path = assets.get(url.pathname)
      if (!path) return route.abort()
      return route.fulfill({ path })
    })
    await page.goto(origin)
    await draw(page)
    await page.evaluate(async () => {
      await Promise.all([...document.images].map((image) => image.decode()))
      await document.fonts.ready
      await new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve)))
    })
    await inspect?.(page)
    const png = await page.screenshot()
    if (errors.length) throw Error(errors.join("\n"))
    return png
  } finally {
    await browser.close()
  }
}

export function captureFrame(frame: Parameters<typeof drawFrame>[1]) {
  return captureScreenshot(async (page) => {
    await page.evaluate(async (state) => {
      const { drawFrame: draw }: typeof import("./src/lib/hud") = await import(
        new URL("/hud.js", location.href).href
      )
      draw(document.querySelector<HTMLElement>(".minecraft")!, state)
    }, frame)
  })
}
