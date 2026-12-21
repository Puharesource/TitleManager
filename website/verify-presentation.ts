import { chromium } from "@playwright/test"

const bundle = await Bun.build({ entrypoints: [Bun.argv[2]], target: "browser", format: "iife" })
if (!bundle.success) throw new AggregateError(bundle.logs)

const browser = await chromium.launch()
try {
  const page = await browser.newPage()
  const errors: Error[] = []
  page.on("pageerror", (error) => errors.push(error))
  await page.addScriptTag({ content: await bundle.outputs[0].text() })
  const rows = await page.locator("body").textContent()
  if (errors.length) throw new AggregateError(errors)
  process.stdout.write(rows ?? "")
} finally {
  await browser.close()
}
