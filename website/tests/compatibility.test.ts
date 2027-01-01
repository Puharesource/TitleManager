import { expect, test } from "vite-plus/test"
import { minecraftGroups, support, fieldSupport, sampleSupport } from "../src/lib/compatibility"
import tables from "../src/generated/reference.json"

test("patch exceptions match the generated server selector table", () => {
  const matrix = tables.find((table) => table.title === "Minecraft compatibility")!
  for (const display of [support.actionbar, support.playerList]) {
    const column = matrix.head.indexOf(display.name)
    expect(column).toBeGreaterThan(0)
    const gaps = matrix.rows
      .filter((row) => row[column] === "no")
      .flatMap((row) => row[0].split(", "))
    expect(display.range).toBe("1.8+ (exceptions)")
    expect(display.detail).toContain(gaps.join(", "))
  }
})

test("display restrictions carry through world overrides and embedded messages", () => {
  expect(fieldSupport("welcome.yml", "worlds.*.onEnter.variants.*.bossBar")).toEqual(["bossBar"])
  expect(fieldSupport("announcements.yml", "schedules.*.defaults.actionbar")).toEqual(["actionbar"])
  expect(fieldSupport("sidebar.yml", "worlds.*.rows[].value")).toEqual(["scores"])
  expect(fieldSupport("boss-bars.yml", "bars.*.worlds.*.progress.value")).toEqual([])
  expect(fieldSupport("boss-bars.yml", "bars.*.worlds.*.effects.fog")).toEqual(["effects"])
  expect(fieldSupport("boss-bars.yml", "bars.*.effects.darkenSky")).toEqual([])
  expect(sampleSupport('text: "<sprite:item/emerald> <#55c9ef>Market"')).toEqual(["rgb", "icons"])
  expect(sampleSupport('title: "<shadow:#21144dec>Welcome</shadow>"')).toEqual(["rgb", "shadows"])
  expect(sampleSupport('text: "Market"')).toEqual([])
})

test("every advertised server has one range with the correct display and color support", () => {
  const matrix = tables.find((table) => table.title === "Minecraft compatibility")!
  const compare = new Intl.Collator("en", { numeric: true }).compare
  for (const [versions, list, bar, color] of matrix.rows) {
    for (const version of versions.split(", ")) {
      const matches = minecraftGroups.filter(({ label }) => {
        const [start, end = start] = label.split(" – ")
        return compare(start, version) <= 0 && compare(version, end) <= 0
      })
      expect(matches, version).toHaveLength(1)
      const group = matches[0]
      const patch = group.patches.find((row) => row.version === version)
      if (group.patches.length) expect(patch).toBeDefined()
      expect(patch?.playerList ?? !group.missing.includes("playerList")).toBe(list === "yes")
      expect(patch?.actionbar ?? !group.missing.includes("actionbar")).toBe(bar === "yes")
      expect(group.missing.includes("rgb")).toBe(color === "legacy")
      expect(group.missing.includes("icons")).toBe(compare(version, "1.21.9") < 0)
      expect(group.missing.includes("scores")).toBe(compare(version, "1.20.3") < 0)
    }
  }
})

test("the version picker warns when a Title can only use default timing", () => {
  expect(support.minecraft.range).toBe("1.8 – 26.3")
  expect(support.java.range).toBe("11+")
  expect(support.titleTiming.detail).toContain("1.8.9")
  expect(fieldSupport("welcome.yml", "variants.*.timings.stay")).toEqual(["titleTiming"])
  const early = minecraftGroups.find((group) => group.value === "1.8")!
  expect(early.mixed).toContain("titleTiming")
  expect(early.patches.find((patch) => patch.version === "1.8.8")?.titleTiming).toBe(true)
  expect(early.patches.find((patch) => patch.version === "1.8.9")?.titleTiming).toBe(false)
})
