import assert from "node:assert/strict"
import { readFileSync, readdirSync } from "node:fs"
import { join, posix } from "node:path"
import { test } from "node:test"
import { fileURLToPath } from "node:url"
import { strFromU8, unzipSync } from "fflate"

const site = fileURLToPath(new URL("../", import.meta.url))
const skill = join(site, "../skills/titlemanager-minecraft-config")
const read = (file) => readFileSync(file, "utf8").replaceAll("\r\n", "\n")
const assets = process.env.HUD_RELEASE_ASSETS || join(site, "public/hud-designer")
const artifact = (file) => read(join(assets, `titlemanager-hud-${file}`))

await test("both release prompts send a web-enabled assistant to the current instructions", () => {
  const page = JSON.parse(read(join(site, "src/generated/hud-chat.json")))
  const guide = read(join(skill, "references/configuration.md"))
  if (process.env.TITLEMANAGER_JVM_VERSION)
    assert.equal(page.version, process.env.TITLEMANAGER_JVM_VERSION)
  assert.ok(guide.startsWith(`# TitleManager ${page.version} configuration\n`))
  assert.equal(page.prompt, artifact("prompt.txt"))
  assert.equal(page.browse, artifact("browse.txt"))
  assert.equal(page.referenceUrl, "/hud-designer/titlemanager-hud-reference.md")
  const tag = process.env.TITLEMANAGER_RELEASE_TAG
  const release = tag?.startsWith("snapshot-") ? `${page.version} (${tag})` : page.version
  assert.equal(
    artifact("reference.md").split("\n")[0],
    `# TitleManager HUD Designer · TitleManager ${release}`,
  )
  for (const prompt of [page.prompt, page.browse]) {
    assert.ok(prompt.length < 200)
    assert.ok(prompt.includes(`TitleManager ${release} `))
    assert.ok(prompt.includes("https://titlemanager.tarkan.dev/ai/prompt.md"))
    assert.doesNotMatch(prompt, /offline|attach|paste|\n\n/i)
  }
  const zip = unzipSync(readFileSync(join(assets, "titlemanager-minecraft-config.zip")))
  const installed = strFromU8(zip["titlemanager-minecraft-config/SKILL.md"])
  assert.ok(installed.includes("https://titlemanager.tarkan.dev/ai/docs.md"))
  assert.doesNotMatch(installed, /bundled guidance offline/)
})

await test("the release reference retains every file for a fresh installation", () => {
  const reference = artifact("reference.md")
  const design = join(skill, "examples/designs/ravnborg")
  for (const file of readdirSync(design, { recursive: true, withFileTypes: true })) {
    if (file.isDirectory()) continue
    const path = join(file.parentPath, file.name)
    const relative = path.slice(design.length + 1).replaceAll("\\", "/")
    assert.ok(
      reference.includes(
        `\`examples/designs/ravnborg/${relative}\`\n\`\`\`${file.name.endsWith(".yml") ? "yaml" : "text"}\n${read(path).trimEnd()}\n\`\`\``,
      ),
      relative,
    )
  }
})

await test("the release reference covers a missing economy, old clients and a reversible focused edit", () => {
  const reference = artifact("reference.md")
  assert.match(reference, /1\.14\.1, [^|]+\| yes \| yes \| legacy \| custom/u)
  for (const fact of [
    "/tm version",
    "Server version",
    "Client version",
    "2.x",
    "migrate",
    "redact",
    "permission",
    "backup",
    "affected",
    "unrelated",
    "restore",
    "/tm reload",
    "/tm diagnostics",
    "Vault",
    "%{balance}",
    "%{online}",
    "15",
    "1.8.9 | no | no | legacy",
    "1.16 | no | yes | RGB",
    "firstJoin",
    "ticks",
    "mockup",
  ])
    assert.ok(reference.includes(fact), fact)
})

await test("the release reference explains the migration trigger and unsupported legacy features", () => {
  const guide = artifact("reference.md")
  for (const fact of [
    "config.yml",
    "zero-byte",
    "non-empty",
    "legacy-client-support",
    "scripts/",
  ]) {
    assert.ok(guide.includes(fact), `reference.md lacks ${fact}`)
  }
})

await test("the downloaded knowledge file includes instructions, technical details and linked examples", () => {
  const reference = artifact("reference.md")
  assert.match(reference, /https:\/\/titlemanager\.tarkan\.dev\/ai\/prompt\.md/)
  assert.doesNotMatch(reference, /\]\((?!https?:|#)/)
})

await test("the release reference explains how to verify the candidate or report an unchecked draft", () => {
  const guide = artifact("reference.md")
  assert.match(guide, /java -jar TitleManager\.jar \.\/candidate --json/)
  assert.match(guide, /plugin\.yml/)
  assert.match(
    guide,
    /Main-Class.*dev\.tarkan\.titlemanager\.bukkit\.configuration\.ValidatorCliKt/,
  )
  assert.match(guide, /Never execute uploads/)
  assert.match(guide, /CLI is missing or mismatched/)
  assert.match(guide, /rerun after every change/)
  assert.match(guide, /Never reload without explicit consent/)
  assert.match(guide, /runtimeChecks/)
  assert.match(guide, /Offline checks passed/)
  assert.match(guide, /Draft only/)
})

await test("archived procedures distinguish local validation, simulated evidence and live checks", () => {
  const zip = unzipSync(readFileSync(join(assets, "titlemanager-minecraft-config.zip")))
  const procedures = strFromU8(zip["titlemanager-minecraft-config/references/workflows.md"])
  for (const guide of [procedures, artifact("reference.md")]) {
    assert.doesNotMatch(guide, /titlemanager-viewer-|Viewer\.command|hud-preview\//)
    for (const step of [
      "https://titlemanager.tarkan.dev/playground/",
      "https://titlemanager.tarkan.dev/showcase/",
      "java -jar TitleManager.jar ./candidate --json",
      "bun website/capture.ts",
      "packets.json",
      "frame.png",
      "diagnostics.json",
    ])
      assert.ok(guide.includes(step), step)
    assert.ok(/text mockup.*offline check.*simulated.*live/i.test(guide))
  }
})

await test("the documented Player lists ship with the same aliases and formatting", () => {
  const page = read(join(site, "manual/placeholders.mdx"))
  const reference = artifact("reference.md")
  for (const directory of ["player-status", "account"]) {
    for (const file of ["placeholder.yml", "player-list.yml"]) {
      const example = read(join(skill, "examples", directory, file)).trimEnd()
      assert.ok(page.includes(example), directory + "/" + file)
      assert.ok(reference.includes(example), directory + "/" + file)
    }
  }
  assert.ok(artifact("reference.md").includes("%{builtin:health:1}"))
  assert.ok(artifact("reference.md").includes("%{health-percentage|round:1|percent}"))
})

await test("HUD Designer ships the Dispatch example and guidance for missing providers", () => {
  const zip = unzipSync(readFileSync(join(assets, "titlemanager-minecraft-config.zip")))
  const reference = artifact("reference.md")
  for (const file of ["sidebar.yml", "animations/route.txt"]) {
    const path = "examples/dispatch/" + file
    const source = read(join(skill, path))
    assert.ok(zip["titlemanager-minecraft-config/" + path], path)
    assert.equal(strFromU8(zip["titlemanager-minecraft-config/" + path]), source)
    assert.ok(reference.includes(source.trimEnd()), path)
  }
  for (const guide of [
    strFromU8(zip["titlemanager-minecraft-config/references/configuration.md"]),
    reference,
  ]) {
    for (const detail of [
      "extension.unavailable",
      "dispatch:map",
      "50 milliseconds",
      "schemaVersion: 1",
      "`sidebar.yml` or `scoreboard.yml`",
    ]) {
      assert.ok(guide.includes(detail), detail)
    }
  }
})

await test("the documented Sidebar matches the offline two-column example", () => {
  const example = read(join(skill, "examples/columns/sidebar.yml")).trimEnd()
  assert.ok(read(join(site, "manual/scoreboard.mdx")).includes(example))
  const guide = artifact("reference.md")
  assert.ok(guide.includes(example))
  for (const field of ["value", "scoreStyle", "fallback"])
    assert.ok(guide.includes("`" + field + "`"), field)
})

await test("HUD Designer previews Sidebar conversion per world before opting in", () => {
  const zip = unzipSync(readFileSync(join(assets, "titlemanager-minecraft-config.zip")))
  const procedures = strFromU8(zip["titlemanager-minecraft-config/references/workflows.md"])
  for (const guide of [procedures, artifact("reference.md")]) {
    for (const step of [
      "--sidebar-rows=preview",
      "sidebarConversion",
      "world_nether",
      "--sidebar-rows=apply",
    ]) {
      assert.ok(guide.includes(step), step)
    }
  }
})

await test("the release ZIP contains exactly one skill and the matching release fixtures", () => {
  const page = JSON.parse(read(join(site, "src/generated/hud-chat.json")))
  const name = "titlemanager-minecraft-config"
  assert.equal(page.skillUrl, `/hud-designer/${name}.zip`)
  const files = unzipSync(readFileSync(join(assets, posix.basename(page.skillUrl))))
  const entry = `${name}/SKILL.md`
  const manifest = strFromU8(files[entry])
  assert.match(manifest, /^---\nname: titlemanager-minecraft-config\ndescription: .+\n---\n/)
  assert.equal(manifest.match(/^# .+$/m)?.[0], artifact("reference.md").split("\n")[0])
  const linked = new Set([
    entry,
    `${name}/references/configuration.md`,
    `${name}/references/workflows.md`,
    `${name}/examples/returning-title/welcome-title.yml`,
    `${name}/examples/ravenhold-vault/sidebar.yml`,
  ])
  for (const file of linked) {
    assert.ok(files[file]?.length, `Missing or empty ZIP entry: ${file}`)
    if (!file.endsWith(".md")) continue
    for (const [, target] of strFromU8(files[file]).matchAll(/\]\((?!https?:|#)([^)]+)\)/g)) {
      const path = posix.join(posix.dirname(file), target)
      assert.ok(path.startsWith(name + "/"), path)
      linked.add(path)
    }
  }
  // Check the generated guide's file list against the defaults shipped in the plugin.
  const defaults = readdirSync(
    join(site, "../apps/bukkit-plugin/src/main/resources/DefaultConfigs"),
  ).filter((file) => file.endsWith(".yml"))
  for (const design of ["cirrus", "clash", "classic", "grove", "orbit", "ravnborg"]) {
    for (const file of defaults) {
      if (
        ["welcome.yml", "config.yml", "placeholders.yml", "styles.yml", "icons.yml"].includes(file)
      ) {
        assert.ok(
          !files[`${name}/examples/designs/${design}/${file}`],
          `${design} must keep its split files`,
        )
        continue
      }
      const path = `examples/designs/${design}/${file}`
      linked.add(`${name}/${path}`)
    }
  }
  assert.deepEqual(Object.keys(files).sort(), [...linked].sort())

  const reference = artifact("reference.md")
  for (const file of linked) {
    const path = posix.relative(name, file)
    const original = read(join(skill, path))
    const archived = strFromU8(files[file]).replaceAll("\r\n", "\n")
    // Only the archive heading gains a release label.
    const expected =
      file === entry ? original.replace(/^# .+$/m, reference.split("\n")[0]) : original
    assert.ok(archived === expected, `Stale ZIP entry: ${path}`)

    // In the single-file guide, links to attachments become searchable paths.
    const body = original.replace(/^---\n[\s\S]*?\n---\n/, "").trim()
    const included = path.endsWith(".md")
      ? body.replace(
          /\[([^\]]+)\]\((?!https?:|#)([^)]+)\)/g,
          (_, label, target) => label + " (`" + posix.join(posix.dirname(path), target) + "`)",
        )
      : [
          "`" + path + "`",
          "```" + (path.endsWith(".yml") ? "yaml" : "text"),
          original.trimEnd(),
          "```",
        ].join("\n")
    assert.ok(
      reference.includes(included),
      `Missing or stale in titlemanager-hud-reference.md: ${path}`,
    )
  }
})

await test(
  "documentation links in the released guide resolve in the built site",
  {
    skip: !process.env.HUD_RELEASE_ASSETS,
  },
  () => {
    const links = artifact("reference.md").matchAll(
      /\]\((https:\/\/titlemanager\.tarkan\.dev\/[^)]+)\)/g,
    )
    for (const [, target] of links) {
      const { pathname, hash } = new URL(target)
      if (pathname.startsWith("/ai/") && pathname.endsWith(".md")) {
        // The Astro website tests resolve these links against the published Markdown.
        assert.ok(
          [
            "/ai/docs.md",
            "/ai/animations.md",
            "/ai/showcase.md",
            "/ai/compatibility.md",
            "/ai/validation.md",
          ].includes(pathname),
          target,
        )
        continue
      }
      const page = pathname.endsWith("/") ? pathname + "index.html" : pathname + ".html"
      const html = read(join(site, "../build/pages", page))
      if (hash) assert.ok(html.includes(`id="${hash.slice(1)}"`), `Missing anchor: ${target}`)
    }
  },
)

await test("the Quest replay ships with its complete configuration, rotation and conversion advice", () => {
  const zip = unzipSync(readFileSync(join(assets, "titlemanager-minecraft-config.zip")))
  const reference = artifact("reference.md")
  for (const file of readdirSync(join(skill, "examples/announcements"))) {
    const path = `examples/announcements/${file}`
    const content = read(join(skill, path))
    assert.ok(reference.includes(path), path)
    assert.ok(reference.includes(content.trimEnd()), path)
    assert.equal(strFromU8(zip[`titlemanager-minecraft-config/${path}`]), content)
  }
  for (const hint of [
    "--announcements=preview",
    "interval: 60s",
    "10 TPS",
    "120 seconds",
    "selection: weighted",
    "avoidRepeats",
    "persistSelection",
    "/tm ann preview -schedule=tours exit",
  ]) {
    assert.ok(reference.includes(hint), hint)
  }
})

await test("release Welcome guidance includes the three designs and replay instructions", () => {
  const zip = unzipSync(readFileSync(join(assets, "titlemanager-minecraft-config.zip")))
  const reference = artifact("reference.md")
  for (const design of ["single", "variants", "world"]) {
    for (const file of readdirSync(join(skill, "examples/welcome", design))) {
      const path = `examples/welcome/${design}/${file}`
      const content = read(join(skill, path))
      assert.ok(reference.includes(path), path)
      assert.ok(reference.includes(content.trimEnd()), path)
      assert.equal(strFromU8(zip[`titlemanager-minecraft-config/${path}`]), content)
    }
  }
  for (const hint of [
    "selection: random",
    "sequential",
    "shuffle",
    "weighted",
    "avoidRepeats: false",
    "onJoin",
    "onEnter",
    "seed",
    "--welcome=preview",
    "20 ticks",
  ]) {
    assert.ok(reference.includes(hint), hint)
  }
})

await test("the documented shadow pulse ships with both Sidebar columns and every animation frame", () => {
  const page = read(join(site, "manual/animations.mdx"))
  const reference = artifact("reference.md")
  for (const file of [
    "sidebar.yml",
    "styles.yml",
    "animations/warning.txt",
    "animations/recipient.txt",
  ]) {
    const example = read(join(skill, "examples/shadows", file)).trimEnd()
    assert.ok(page.includes(example), file)
    assert.ok(reference.includes(example), file)
  }
  const api = read(join(site, "manual/developers.mdx"))
  for (const call of ['HudText.shadow("#663300", 0.8)', "TextShadow.disabled()"]) {
    assert.ok(api.includes(call))
    assert.ok(reference.includes(call))
  }
})
