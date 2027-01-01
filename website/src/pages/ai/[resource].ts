import type { APIRoute } from "astro"
import { version } from "../../generated/bukkit-api.json"
import { compatibility } from "../../generated/compatibility.json"
import ai from "../../generated/ai.json"
import shipped from "../../generated/shipped.json"
import { shippedName } from "../../lib/shipped"
import tables from "../../generated/reference.json"
import { personalWelcome } from "../../lib/settings/welcomes"
import { settingsByFile } from "../../lib/settings"
import { referenceDetails } from "../../lib/guides"
import { commandPages } from "../../lib/commands"
import {
  fieldSupport,
  fileSupport,
  sampleSupport,
  support,
  type Capability,
} from "../../lib/compatibility"

const format = (ids: Capability[]) =>
  ids.map((id) => support[id].name + " " + support[id].range).join(", ")
const topics: Record<string, { name: string; body: string }> = {}
function add(slug: string, name: string, parts: string[]) {
  topics[slug] = { name, body: parts.join("\n\n") }
}

// Each topic uses the same settings, working examples and limitations as the HTML guide.
for (const [file, { groups }] of Object.entries(settingsByFile)) {
  const tableIndex = tables.findIndex((t) => t.title === file)
  const table = tables[tableIndex]
  const summary = table ? referenceDetails[tableIndex].note.split(/(?<=\.) /, 1)[0] : groups[0].name
  const slug = file === "placeholders.yml" ? "placeholder-settings" : file.replace(/\.yml$/, "")
  add(slug, file + " · " + summary, [
    "Path: `plugins/TitleManager/" + file + "`. " + format(fileSupport(file)) + ".",
    "A star stands for a named key. [] marks a list entry. Each example is a separate configuration fragment. Merge only the relevant keys.",
    ...(file === "welcome.yml"
      ? [
          "## Welcome every player by name",
          "Use `%{name}` for the joining player. The root greeting shows their head on return. The firstJoin override shows an emerald on their first visit. Replace the sample server name in both titles.",
          ...sampleSupport(personalWelcome).map((id) => format([id]) + ". " + support[id].detail),
          "```yaml\n" + personalWelcome + "\n```",
        ]
      : []),
    ...groups.flatMap((group) => [
      "## " + group.name,
      group.summary,
      ...(group.related
        ? ["[" + group.related.label + "](/ai/" + group.related.file.replace(/\.yml$/, ".md") + ")"]
        : []),
      group.entries
        .map(({ path, detail, index }) => {
          const row = table?.rows[index]
          const notes = row ? [row[1], row[2], row[3] === "yes" ? "required" : ""] : []
          const hints = [...notes, format(fieldSupport(file, path))].filter(
            (value) => value && value !== "—",
          )
          return (
            "- `" +
            path +
            "`" +
            (hints.length ? " (" + hints.join(", ") + ")" : "") +
            " — " +
            detail
          )
        })
        .join("\n"),
      "```yaml\n" + group.source.trimEnd() + "\n```",
    ]),
    ...(table?.example ? ["## Shipped file", "```yaml\n" + table.example.trimEnd() + "\n```"] : []),
  ])
}
add("showcase", shippedName + " · shipped Showcase design", [
  "Use these files together for a fresh installation. Back up existing settings and merge only requested changes. Keep welcome.yml together with config.yml and the named gradients.",
  "The Showcase uses sample data. Leave %{name}, %{safe-online} and %{server-time} in place so the server supplies the player, visible count and clock. Verify visibility and compatibility on the actual server.",
  ...Object.entries(shipped).map(
    ([file, text]) =>
      "## `" +
      file +
      "`\n\n```" +
      (file.endsWith(".yml") ? "yaml" : "text") +
      "\n" +
      text.trimEnd() +
      "\n```",
  ),
])
function syntax(title: string) {
  return tables
    .find((table) => table.title === title)!
    .rows.map(
      ([syntax, description]) =>
        "- `" +
        syntax.replaceAll("\\|", "|") +
        "` — " +
        [description.replaceAll("\\|", "|"), format(fieldSupport(title, syntax))]
          .filter(Boolean)
          .join(" · "),
    )
    .join("\n")
}
add("animations", "Built-in animation syntax, readable motion and timing", [
  syntax("Registered animations"),
  ai.animations,
])
add("placeholders", "Registered placeholders and provider requirements", [
  syntax("Registered values"),
])
add("compatibility", "Minecraft server and client requirements, patch exceptions and fallbacks", [
  compatibility,
  ...Object.values(support).map(
    ({ name, range, detail }) => "## " + name + " " + range + "\n\n" + detail,
  ),
])
add(
  "commands",
  "Commands and permissions",
  commandPages.flatMap((page) => [
    "## /tm " + page.name,
    page.summary,
    ...page.notes,
    ...page.actions.map((action) =>
      [
        "`" + [action.command, action.args].filter(Boolean).join(" ") + "` — " + action.help,
        "Permission: `" + action.permission + "`" + (action.playerOnly ? " (in game only)" : ""),
        ...action.examples.map((example) => "- `" + example + "`"),
      ].join("\n"),
    ),
  ]),
)
add("validation", "Validate configuration files and interpret the report", [ai.validation])
add("migration", "Migrate a single config.yml to split files", [ai.migration])
add("troubleshooting", "Diagnostics, transformations and missing values", [ai.troubleshooting])

export function getStaticPaths() {
  return ["prompt", "docs", ...Object.keys(topics)].map((slug) => ({
    params: { resource: slug + ".md" },
  }))
}
export const GET: APIRoute = ({ site, params }) => {
  const slug = params.resource!.slice(0, -3)
  const url = (path: string) => new URL(path, site).href
  const build = "Documentation build: TitleManager " + version + "."
  const index = [
    build,
    "Read only the topics needed for this request. Check compatibility for the actual server, client and adapter. The examples describe the documented build.",
    "",
    ...Object.entries(topics).map(
      ([id, { name }]) => "- [" + name + "](" + url("/ai/" + id + ".md") + ")",
    ),
    "- [Complete configuration reference](" + url("/configuration.md") + ")",
  ].join("\n")
  const body =
    slug === "docs"
      ? "# TitleManager configuration index\n\n" + index
      : slug === "prompt"
        ? ai.instructions + "\n\n## Current configuration index\n\n" + index
        : ["# " + topics[slug].name, build, topics[slug].body].join("\n\n")
  return new Response(
    body
      .replaceAll("](/ai/", "](" + url("/ai/"))
      .replaceAll("](../examples/", "](" + url("/examples/"))
      .replaceAll("](configuration.md)", "](" + url("/configuration.md") + ")")
      .trimEnd() + "\n",
    {
      headers: { "Content-Type": "text/markdown; charset=utf-8" },
    },
  )
}
