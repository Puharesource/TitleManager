// Oxlint sees the scripts in .astro files. Run the same shadcn rules on
// Astro's editor representation of the markup and map findings back to source.
import { convertToTsx } from "@astrojs/astro2tsx"
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs"
import { dirname, join, relative } from "node:path"
import { spawnSync } from "node:child_process"

const dir = mkdtempSync(".template-check-")
const templates = new Map<string, { source: string; tsx: ReturnType<typeof convertToTsx> }>()
try {
  for (const file of new Bun.Glob("src/**/*.astro").scanSync()) {
    const source = readFileSync(file, "utf8")
    const tsx = convertToTsx(source, { filename: file })
    if (tsx.hasParseErrors)
      throw Error("Unable to parse " + file + ": " + JSON.stringify(tsx.diagnostics))
    const path = join(dir, relative("src", file) + ".tsx")
    mkdirSync(dirname(path), { recursive: true })
    writeFileSync(path, tsx.code)
    templates.set(path, { source, tsx })
  }
  const result = spawnSync(
    "vp",
    ["lint", "-c", "lint-templates.config.ts", dir, "--deny-warnings", "--format=json"],
    {
      encoding: "utf8",
    },
  )
  if (result.error) throw result.error
  if (result.status !== 0) {
    if (result.stderr) console.error(result.stderr)
    if (!result.stdout.trimStart().startsWith("{"))
      throw Error(result.stdout || "Template lint failed")
    const { diagnostics } = JSON.parse(result.stdout)
    for (const issue of diagnostics) {
      const { source, tsx } = templates.get(issue.filename)!
      // Oxlint reports byte offsets. Astro mappings use UTF-16 indices.
      const offset = Buffer.from(tsx.code)
        .subarray(0, issue.labels[0].span.offset)
        .toString().length
      const mapping = tsx.mappings.findLast(([start]) => start <= offset)
      const original = mapping ? mapping[2] + Math.min(mapping[3], offset - mapping[0]) : 0
      const lines = source.slice(0, original).split("\n")
      const file = join("src", relative(dir, issue.filename).slice(0, -4))
      console.error(
        `${file}:${lines.length}:${lines.at(-1)!.length + 1} ${issue.code}: ${issue.message}`,
      )
    }
    process.exitCode = 1
  }
} finally {
  rmSync(dir, { recursive: true, force: true })
}
