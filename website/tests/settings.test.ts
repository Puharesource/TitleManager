import { test, expect } from "vite-plus/test"
import { parse, stringify } from "yaml"
import tables from "../src/generated/reference.json"
import { guides } from "../src/lib/guides"
import { settingsByFile } from "../src/lib/settings"

test("each generated configuration path has an explanation and a matching YAML example", () => {
  for (const { title, rows } of tables.filter((table) => table.title.endsWith(".yml"))) {
    const book = settingsByFile[title]
    expect(book, title).toBeDefined()
    expect(book.entries.map((field) => field.path)).toEqual(rows.map(([path]) => path))
    for (const entry of book.entries) {
      expect(entry.detail).toBeTruthy()
      expect(entry.reference).toMatch(/^\/reference\/.+\/#r-\d+-\d+$/)
      expect(book.groups.some((group) => entry.href === book.guide + "#" + group.id)).toBe(true)
    }
  }
})
test("settings examples round-trip through YAML and have unique anchors on published guides", () => {
  const urls = guides.flatMap((guide) => guide.sections.map((section) => section.href))
  const anchors = new Set<string>()
  for (const { guide, groups } of Object.values(settingsByFile)) {
    expect(urls).toContain(guide)
    for (const { id, fields, config } of groups) {
      expect(anchors.has(guide + "#" + id)).toBe(false)
      anchors.add(guide + "#" + id)
      expect(fields.length, id).toBeGreaterThan(0)
      const source = stringify(config, { lineWidth: 0, aliasDuplicateObjects: false })
      expect(parse(source)).toEqual(config)
    }
  }
})
