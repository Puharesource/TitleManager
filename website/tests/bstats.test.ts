import { expect, test } from "vite-plus/test"
import { readGroups, readSamples } from "../src/lib/bstats"

test("bStats samples keep reported zeros, order timestamps and skip invalid readings", () => {
  const now = Date.UTC(2026, 11, 18)
  const earlier = now - 1800000
  expect(
    readSamples(
      [
        [now, 21],
        [earlier, 0],
        [now, 23],
        [now + 1800000, 100],
        [now, null],
        [now, -1],
        [now, 0.5],
        ["yesterday", 90],
      ],
      now,
    ),
  ).toEqual([
    { time: earlier, count: 0 },
    { time: now, count: 23 },
  ])
  expect(() => readSamples([])).toThrow()
  expect(() => readSamples({ error: "unavailable" })).toThrow()
})

test("breakdowns rank the reporting groups without manufacturing missing counts", () => {
  expect(
    readGroups([
      { name: "Spigot", y: 1 },
      { name: "Paper", y: 4 },
    ]),
  ).toEqual([
    { name: "Paper", count: 4 },
    { name: "Spigot", count: 1 },
  ])
  expect(() =>
    readGroups([
      { name: "Paper", y: 3 },
      { name: "Spigot", y: null },
    ]),
  ).toThrow()
  expect(() => readGroups([])).toThrow()
})

test("Java compatibility counts each server once at its major version", () => {
  expect(
    readGroups({
      seriesData: [
        { name: "Java 17", y: 1, drilldown: "Java 17" },
        { name: "Java 21", y: 3, drilldown: "Java 21" },
      ],
      drilldownData: [
        { id: "Java 17", name: "Java 17", data: [["17.0.2", 1]] },
        {
          id: "Java 21",
          name: "Java 21",
          data: [
            ["21.0.3", 2],
            ["21.0.4", 1],
          ],
        },
      ],
    }),
  ).toEqual([
    { name: "Java 21", count: 3 },
    { name: "Java 17", count: 1 },
  ])
})
