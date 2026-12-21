import { createHash } from "node:crypto"
import {
  rmSync,
  mkdirSync,
  readFileSync,
  readdirSync,
  writeFileSync,
  cpSync,
  statSync,
} from "node:fs"
import { unzipSync, zipSync } from "fflate"
import { parse } from "yaml"
import { apiPage } from "./api-pages"
const root = "../skills/titlemanager-minecraft-config"
const read = (p: string) => readFileSync(p, "utf8")
const save = (name: string, data: unknown) =>
  writeFileSync("src/generated/" + name + ".json", JSON.stringify(data))
mkdirSync("src/generated", { recursive: true })
const apiVersion = read("../gradle.properties").match(/^titleManagerJvmVersion=(\S+)/m)?.[1]
if (!apiVersion) throw Error("Missing titleManagerJvmVersion in gradle.properties")
// Only package the same build the publication job will run the examples against.
rmSync("public/builds", { recursive: true, force: true })
function download(name: string, bytes: Uint8Array) {
  const digest = createHash("sha256").update(bytes).digest("hex")
  const path = "/builds/" + digest + "/" + name
  mkdirSync("public/builds/" + digest, { recursive: true })
  writeFileSync("public" + path, bytes)
  return path
}
let jar = ""
let browser = ""
if (process.env.TITLEMANAGER_SITE_BUILD === "1") {
  const name = "TitleManager-" + apiVersion + ".jar"
  const bytes = readFileSync("../build/release-assets/" + name)
  const manifest = unzipSync(bytes, {
    filter: (file) => file.name === "plugin.yml" || file.name.endsWith("/welcome.yml"),
  })
  if (
    parse(new TextDecoder().decode(manifest["plugin.yml"])).version !== apiVersion ||
    !Object.keys(manifest).some((path) => path.endsWith("/welcome.yml"))
  )
    throw Error("Incompatible documentation build")
  jar = download(name, bytes)
  const archive = "titlemanager-browser-" + apiVersion + ".zip"
  browser = download(archive, readFileSync("../build/distributions/" + archive))
}
save("bukkit-api", { version: apiVersion, jar, browser })
// The website and local Viewer use the very same HUD geometry, fonts and license.
const viewer = "../modules/hud-client/src/jsMain/resources/"
writeFileSync(
  "src/generated/hud-dom.js",
  read(viewer + "hud-dom.js") + "\nexport { drawBoard, drawBars, drawList }\n",
)
cpSync(viewer + "minecraft-hud.css", "src/generated/minecraft-hud.css")
cpSync("../docs/site/static/fonts/minecraft", "src/generated/fonts", { recursive: true })
cpSync("../docs/site/static/fonts/minecraft/LICENSE", "public/Minecraft-font-LICENSE.txt")
for (const part of ["javadoc", "core", "bukkit"]) {
  rmSync("public/api/" + part, { recursive: true, force: true })
  for (const [name, bytes] of Object.entries(
    unzipSync(readFileSync("vendor/" + part + "-" + apiVersion + ".zip")),
  )) {
    if (name.endsWith("/") || name.includes("..") || name.startsWith("/")) continue
    const file = "public/api/" + part + "/" + name
    mkdirSync(file.slice(0, file.lastIndexOf("/")), { recursive: true })
    if (part === "javadoc" && name === "search.js") {
      // Dokka groups matches with headings. jQuery UI otherwise focuses a
      // heading without a result object, breaking the first keyboard selection.
      const search = new TextDecoder().decode(bytes).replace(
        "this._super();",
        `this._super();
        // TitleManager website: only search results can receive focus.
        this.widget().menu("option", "items", "> :not(.ui-autocomplete-category)");`,
      )
      writeFileSync(file, search)
    } else if (part === "javadoc" && name === "stylesheet.css") {
      // Dokka does not ship the optional DejaVu stylesheet referenced by Javadoc.
      writeFileSync(
        file,
        new TextDecoder().decode(bytes).replace("@import url('resources/fonts/dejavu.css');", ""),
      )
    } else {
      writeFileSync(
        file,
        name.endsWith(".html") ? apiPage(part, name, new TextDecoder().decode(bytes)) : bytes,
      )
    }
  }
}
const files = (dir: string) =>
  readdirSync(dir, { recursive: true, withFileTypes: true })
    .filter((f) => f.isFile())
    .map((f) => (f.parentPath + "/" + f.name).slice(dir.length + 1))
const skill = read(root + "/SKILL.md")
writeFileSync(
  "public/titlemanager-minecraft-config.zip",
  zipSync({ "titlemanager-minecraft-config/SKILL.md": new TextEncoder().encode(skill) }),
)
const workflows = read(root + "/references/workflows.md")
function workflow(heading: string) {
  const section = workflows.split(/^## /m).find((text) => text.startsWith(heading + "\n"))
  if (!section) throw Error("Missing HUD workflow: " + heading)
  return section.slice(heading.length).trim()
}
save("ai", {
  instructions: skill.replace(/^---\n[\s\S]*?\n---\n/, "").trim(),
  animations: read(root + "/references/animation-design.md"),
  migration: workflow("Migrate from 2.x"),
  troubleshooting: workflow("Diagnose a failure"),
  validation: workflow("Validate before delivery"),
})
// The Markdown reference and animation guide link to these working YAML and timing files.
cpSync(root + "/examples", "public/examples", {
  recursive: true,
  filter: (path) => statSync(path).isDirectory() || /\.(yml|txt)$/.test(path),
})
cpSync(root + "/references/configuration.md", "public/configuration.md")
const reference = read(root + "/references/configuration.md")
if (!reference.startsWith("# TitleManager " + apiVersion + " configuration\n"))
  throw Error("Configuration version changed")
const tables = reference
  .split(/^## /m)
  .slice(1)
  .map((block) => {
    const title = block.split("\n")[0].replaceAll("`", "")
    const rows = block
      .split("\n")
      .filter((l) => l.startsWith("| ") && !l.startsWith("| ---"))
      .map((l) => l.slice(2, -2).replaceAll("`", "").split(" | "))
    const example = block.split("```yaml\n")[1]?.split("```")[0] ?? ""
    const defaults = example ? parse(example) : {}
    return {
      title,
      head: rows[0],
      example,
      rows: rows.slice(1).map((row) => {
        if (title.endsWith(".yml")) {
          const value = row[0].split(".").reduce((data, k) => data?.[k], defaults)
          row.push(
            value === undefined ? "—" : typeof value === "object" ? "See YAML" : String(value),
          )
        }
        return row
      }),
    }
  })
  .filter((t) => t.rows.length)
save("reference", tables)
save(
  "effects",
  tables
    .find((table) => table.title === "Registered animations")!
    .rows.map(([syntax, description]) => ({
      id: syntax.slice(2, -1).split(":")[0],
      syntax,
      description,
    })),
)
const defaults = "../modules/bukkit/defaults/src/main/resources/LegacyAnimations"
save("directional", {
  "left-to-right": read(defaults + "/left-to-right.txt"),
  "right-to-left": read(defaults + "/right-to-left.txt"),
})
const designs = ["ravnborg", "cirrus", "clash", "grove", "orbit", "classic"].map((slug) => {
  const dir = root + "/examples/designs/" + slug
  const data = Object.fromEntries(
    files(dir).map((f) => [
      f,
      read(dir + "/" + f)
        .replaceAll("Ravnborg", "Ravenhold")
        .replaceAll(
          "Vægteren minder dig om at tænde fakler.",
          "The watchman reminds you to light your torches.",
        )
        .replaceAll("da-DK", "en-US")
        .replaceAll("Velkommen igen", "Welcome back")
        .replaceAll("Velkommen", "Welcome")
        .replaceAll("Verden", "World")
        .replaceAll("I riget", "Online")
        .replaceAll("Porten står åben.", "The gate is open.")
        .replaceAll("Byg et ly før mørket falder på.", "Build a shelter before nightfall."),
    ]),
  )
  data["advanced.yml"] += "\ntextFormat: legacy\n"
  for (const key of Object.keys(data)) if (key.endsWith(".yml")) parse(data[key])
  return data
})
save("designs", designs)
const perf = read("../docs/performance/reviewed.md")
  .split("\n")
  .filter(
    (l) =>
      /^\| [0-9]/.test(l) &&
      l.split("|").length === 12 &&
      / (steady|animated|static|join) /.test(l),
  )
  .map((l) =>
    l
      .split(" | ")
      .slice(0, 5)
      .map((s) => s.replace(/^\| /, "")),
  )
save("performance", perf)

// Build once after the reference tables have been generated. Vite bundles the
// index with the search UI so navigating to another topic reuses it.
const { searchIndex } = await import("./src/lib/search-index")
save("search-index", searchIndex)
