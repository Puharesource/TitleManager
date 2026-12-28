import { commandActions, commandPages } from "./commands"
import { optionalFiles } from "./settings"
import { support, supportLink, type Capability } from "./compatibility"
import manual from "../generated/manual.json"
import ref from "../generated/reference.json"
import { destinations, designs } from "./content"
import { features } from "./features"
import { guides, referenceFiles } from "./guides"

const topics = guides.flatMap(({ label, sections }) =>
  sections.map(({ href, name }) => [name, href, label]),
)
const versions = Object.entries(support).map(([id, { name, range }]) => [
  name + " · " + range,
  supportLink(id as Capability),
  "Compatibility",
])
const pages = [
  ...Object.entries(destinations).map(([text, url]) => [text, url, "Page"]),
  ...features.map(({ label, slug }) => [label, "/playground/?feature=" + slug, "Playground"]),
  ["Language tags and locales", "/docs/formats/#locale", "Guide"],
  ["Number patterns and Vault balances", "/docs/formats/#numbers", "Guide"],
  ["Date and time patterns", "/docs/formats/#dates", "Guide"],
  ["Time zones and deadlines", "/docs/formats/#zones", "Guide"],
  ["Ticks and duration formats", "/docs/formats/#durations", "Guide"],
  ...commandActions.map((action) => [action.command, action.href, "Command"]),
  ...commandPages.flatMap((page) =>
    page.aliases.map((alias) => ["/tm " + alias + " · /tm " + page.name, page.href, "Command"]),
  ),
  ...commandActions.map((action) => [action.permission, action.href, "Permission"]),
  ["titlemanager.update.notify", "/docs/commands/#update-notify", "Permission"],
  ...designs.map((name) => [name, "/showcase/?design=" + name, "Showcase"]),
  ...manual.map(({ title, id }) => [title, "/manual/" + id + "/", "Manual"]),
]
const settings = [
  ...optionalFiles.flatMap(([file, { entries }]) =>
    entries.map((entry) => [entry.path + " · " + file, entry.href, "Reference"]),
  ),
  ...ref.flatMap((f, i) =>
    f.rows.map((row, j) => [
      row[0] + " · " + f.title,
      referenceFiles[i].href + "#r-" + i + "-" + j,
      f.title === "Registered values" ? "Placeholder" : "Reference",
    ]),
  ),
]

export const searchIndex = { topics, versions, pages, settings }
