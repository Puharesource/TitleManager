import { test, expect } from "@playwright/test"
import { referenceFiles } from "../src/lib/guides"
import reference from "../src/generated/reference.json" with { type: "json" }

test("Shiki renders static code and preserves the shipped YAML", async ({ page }) => {
  for (const [i, file] of reference.entries()) {
    if (!file.example) continue
    await page.goto(referenceFiles[i].href)
    const example = page.locator("#code-" + i)
    expect(await example.textContent()).toBe(file.example)
    await expect(example.locator("span").first()).toBeAttached()
  }
  for (const [section, lang] of [
    ["bukkit-service", "yaml"],
    ["actionbar", "java"],
    ["actionbar", "kotlin"],
    ["messages", "yaml"],
  ]) {
    await page.goto("/developers/" + section + "/")
    const sample = page.locator(`article pre.shiki[data-language="${lang}"]`)
    const colors = await sample
      .locator("span")
      .evaluateAll((nodes) => nodes.map((node) => getComputedStyle(node).color))
    expect(new Set(colors).size).toBeGreaterThanOrEqual(3)
  }
})

test("overflowing snippets and reference tables scroll with the keyboard", async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 800 })
  for (const [path, selector] of [
    ["/ai/", "#answer"],
    ["/reference/compatibility/", "[data-table-scroll]"],
  ]) {
    await page.goto(path)
    const region = page.locator(selector).first()
    await expect(region).toHaveAttribute("tabindex", "0")
    await region.focus()
    await page.keyboard.press("ArrowRight")
    await expect.poll(() => region.evaluate((el) => el.scrollLeft)).toBeGreaterThan(0)
  }
})
test("the open Playground panel follows edits and theme changes, copying only text", async ({
  page,
  context,
}) => {
  await context.grantPermissions(["clipboard-read", "clipboard-write"])
  await page.goto("/playground/")
  const yaml = page.locator("#yaml")
  const original = await yaml.textContent()
  await page.locator("#filename").click()
  const key = yaml.locator("span").first()
  await expect(key).toBeVisible()
  expect(await yaml.textContent()).toEqual(original)
  const color = await key.evaluate((node) => getComputedStyle(node).color)
  await page.locator("#theme").click()
  await expect(key).not.toHaveCSS("color", color)
  await page.locator("#detail").fill("<head:Alex> Hi, %{name}!")
  await expect(yaml.locator("span").filter({ hasText: "<head" }).first()).toBeVisible()
  await expect(yaml.locator("head")).toHaveCount(0)
  const text = await yaml.textContent()
  expect(text).toContain("<head:Alex> Hi, %{name}!")
  await page.locator('[data-copy="yaml"]').click()
  await expect.poll(() => page.evaluate(() => navigator.clipboard.readText())).toBe(text)
})

test("long Playground YAML lines scroll inside the panel on mobile", async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 760 })
  await page.goto("/playground/?example=animate")
  const panel = page.locator("#yaml")
  await expect(panel).toContainText("${decode:")
  const source = await panel.textContent()
  await page
    .locator("ui-collapsible", { has: panel })
    .locator("ui-collapsible-trigger button")
    .click()
  await expect(panel.locator("span").first()).toBeVisible()
  expect(await panel.textContent()).toBe(source)
  expect(
    await panel.evaluate((pre) => {
      pre.scrollLeft = 50
      return pre.scrollLeft
    }),
  ).toBe(50)
  expect(await page.evaluate(() => document.body.scrollWidth)).toBe(360)
})
