import tables from "../../generated/reference.json"
import { referenceFiles } from "../guides"
import { configuration } from "./configuration"
import { displays } from "./displays"
import { events } from "./events"
import { welcomes } from "./welcomes"
import { cleanName, type Settings } from "./shared"
import { yamlExample } from "./yaml"

function describe(file: string, settings: Settings) {
  const table = tables.findIndex((t) => t.title === file)
  const guide = "/docs/" + settings.guide + "/"
  const paths = tables[table]?.rows.map(([path]) => path) ?? Object.keys(settings.descriptions)
  const examples = settings.examples.map((item) => ({
    ...item,
    summary: JSON.stringify(item.config).includes('"bossBar":')
      ? item.summary + " Set `enabled: true` in `boss-bars.yml` to show the Boss bar."
      : item.summary,
    ...yamlExample(item.config, paths),
    file,
    id: "example-" + cleanName(file) + "-" + item.id,
  }))
  const entries = paths.map((path, index) => {
    // The same display fields are available inside each welcome or world override.
    const base = path.replace(/(?:worlds\.\*|firstJoin|onJoin|onEnter)\./g, "")
    const key = base in settings.descriptions ? base : base.replace(/^variants\.\*\./, "")
    const detail = settings.descriptions[key]
    const sample = examples.find((item) => item.ranges[path])
    if (!detail || !sample)
      throw new Error(file + " " + path + " needs " + (!detail ? "a description" : "an example"))
    return {
      path,
      index,
      key,
      detail,
      example: sample.name,
      href: guide + "#" + sample.id,
      reference:
        table === -1 ? undefined : referenceFiles[table].href + "#r-" + table + "-" + index,
    }
  })
  const groups = examples.map((item) => {
    const fields = entries.filter((entry) => entry.href === guide + "#" + item.id)
    // Introduce each field once. In scoped examples, show what the scope changes.
    const distinct = fields.filter(
      (entry) =>
        !entries.some((other) => other.key === entry.key && other.path.length < entry.path.length),
    )
    const local = fields.filter(
      (entry) => !fields.some((parent) => entry.path.startsWith(parent.path + ".")),
    )
    return { ...item, entries: fields, fields: distinct.length ? distinct : local }
  })
  return { guide, groups, entries }
}
export const settingsByFile = Object.fromEntries(
  Object.entries({ ...displays, ...welcomes, ...events, ...configuration }).map(
    ([file, settings]) => [file, describe(file, settings)] as const,
  ),
)
export function examplesFor(path: string) {
  return Object.values(settingsByFile)
    .filter((item) => item.guide === path)
    .flatMap((item) => item.groups)
}

// Optional files have no shipped defaults. Their guide examples serve as the reference.
export const optionalFiles = Object.entries(settingsByFile).filter(
  ([, book]) => !book.entries[0].reference,
)
