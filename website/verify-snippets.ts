// Read the actual copyable text after Astro and Shiki have rendered it.
import { readFileSync, rmSync, mkdirSync, writeFileSync } from "node:fs"
import { decodeHTML } from "entities"
import { parse, stringify } from "yaml"
import { designFiles } from "./src/lib/designs"
import { designs, exampleServer } from "./src/lib/content"
import { features } from "./src/lib/features"
import { playgroundDraft, render, setMotion } from "./src/lib/examples"
import { playgroundEffects } from "./src/lib/effects"
import { settingsByFile } from "./src/lib/settings"
import { version } from "./src/generated/bukkit-api.json"

const root = "../build/site-snippets"
const jar = "../build/release-assets/TitleManager-" + version + ".jar"
rmSync(root, { recursive: true, force: true })
const configs = new Map<string, Record<string, string>>()
const seen = new Set<string>()
function add(id: string, files: Record<string, string>) {
  const key = JSON.stringify(files)
  if (seen.has(key)) return
  seen.add(key)
  configs.set(id, files)
}
for (const i of designs.keys()) add("design-" + i, designFiles(i, exampleServer))
for (const { id } of features) {
  const d = playgroundDraft(id)
  add("feature-" + id, { [d.file]: stringify(render(d).config, { lineWidth: 0 }) })
}
for (const { id } of playgroundEffects) {
  const d = playgroundDraft("welcome")
  setMotion(d, id)
  add("effect-" + id, { [d.file]: stringify(render(d).config, { lineWidth: 0 }) })
}

const filesById = new Map<string, string>()
for (const [file, { groups }] of Object.entries(settingsByFile)) {
  for (const group of groups) filesById.set(group.id + "-yaml", file)
}
const methods: Record<string, string[]> = { java: [], kotlin: [] }
function write(file: string, body: string) {
  const path = root + "/" + file
  mkdirSync(path.slice(0, path.lastIndexOf("/")), { recursive: true })
  writeFileSync(path, body)
}
let count = 0
for (const path of new Bun.Glob("**/index.html").scanSync("dist")) {
  if (!/^(docs|ai|reference|developers)\//.test(path)) continue
  const html = readFileSync("dist/" + path, "utf8")
  for (const match of html.matchAll(/<pre\b([^>]*?)>([\s\S]*?)<\/pre>/g)) {
    const id = match[1].match(/\bid="([^"]+)"/)?.[1]
    const lang = match[1].match(/data-language="([^"]+)"/)?.[1]
    if (!id || !lang || id === "gradle") continue
    const body = decodeHTML(match[2].replace(/<\/?span\b[^>]*>/g, "")).trim()
    if (lang === "yaml") {
      parse(body)
      // These three snippets belong to the consumer plugin.
      if (["plugin-depend", "soft-depend", "level"].includes(id)) continue
      const label = html.slice(0, match.index).split('class="filename"').at(-1)?.split("</span>")[0]
      const file = filesById.get(id) ?? label?.match(/[\w-]+\.yml\b/)?.[0]
      if (!file) throw Error(path + " missing YAML filename for " + id)
      const files: Record<string, string> = { [file]: body }
      // Supply only the companion settings named beside the example.
      if (/^\s*bossBar:/m.test(body)) files["boss-bars.yml"] = "enabled: true"
      if (file === "boss-bars.yml" && body.includes("countdown: event")) {
        files["countdowns.yml"] = settingsByFile["countdowns.yml"].groups.find(
          (group) => group.id === "example-countdowns-warnings",
        )!.source
      }
      add(path.split("/").slice(0, -1).join("-") + "-" + id, files)
    }
    if (lang !== "java" && lang !== "kotlin") continue
    count++
    const java = lang === "java"
    if (body.startsWith("package ")) {
      // Both alternatives declare LevelUp. Use separate packages for one compilation.
      write(
        java ? "java/LevelUp.java" : "kotlin/LevelUp.kt",
        java
          ? body
          : body.replace("package dev.example.levels", "package dev.example.kotlinlevels"),
      )
      continue
    }
    const name = id.replaceAll("-", "_")
    const code = body.replace(/^import [^\n]+\n+/, "")
    methods[lang].push(
      java
        ? "void " +
            name +
            "(PlayerLevelChangeEvent event) { var player = event.getPlayer();\n" +
            code +
            "\n}"
        : "fun " +
            name +
            "(event: PlayerLevelChangeEvent) { val player = event.player\n" +
            code +
            "\n}",
    )
  }
}
const imports = [
  "dev.tarkan.titlemanager.bukkit.api.*",
  "dev.tarkan.titlemanager.time.*",
  "org.bukkit.event.player.PlayerLevelChangeEvent",
  "org.bukkit.plugin.java.JavaPlugin",
].map((x) => "import " + x)
for (const lang of ["java", "kotlin"]) {
  if (!methods[lang].length) throw Error("Missing " + lang + " examples")
  const java = lang === "java"
  write(
    java ? "java/JavaSamples.java" : "kotlin/KotlinSamples.kt",
    imports.join(java ? ";\n" : "\n") +
      (java
        ? ";\nclass JavaSamples extends JavaPlugin { TitleManagerApi api;"
        : "\nclass KotlinSamples : JavaPlugin() { lateinit var api: TitleManagerApi") +
      "\n" +
      methods[lang].join("\n") +
      "\n}",
  )
}
console.log("Prepared " + count + " Java and Kotlin examples for Gradle")
let errors = 0
for (const [id, files] of configs) {
  for (const [file, body] of Object.entries(files)) write("configs/" + id + "/" + file, body)
  const result = Bun.spawnSync([
    "java",
    "-jar",
    jar,
    root + "/configs/" + id,
    "--json",
    "--server-version=1.21.9",
  ])
  if (!result.stdout.length) throw Error(result.stderr.toString())
  const report = JSON.parse(result.stdout.toString())
  if (result.exitCode || report.errors.length || report.warnings.length) {
    console.error(id, JSON.stringify([report.errors, report.warnings]))
    errors++
  }
}
console.log(configs.size + " unique configurations and fragments checked against " + version)
if (count < 24 || configs.size < 120)
  throw Error("Some expected examples are missing from the built site")
if (errors) throw Error(errors + " examples failed validation")
