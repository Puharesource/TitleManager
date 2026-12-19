import {
  cpSync,
  existsSync,
  readdirSync,
  readFileSync,
  rmSync,
  statSync,
  writeFileSync,
} from "node:fs"
import { jar, version } from "./src/generated/bukkit-api.json"

const legacy = "../docs/site/build"
const output = "../build/pages"
const redirects: Record<string, string> = {
  "actionbar-messages": "docs/actionbar",
  "animation-playground": "playground",
  animations: "docs/animations",
  "api-reference": "developers/api",
  "broadcast-actionbar-message-command": "docs/commands/actionbar",
  "broadcast-title-command": "docs/commands/title",
  "built-in-animation-examples": "showcase",
  commands: "docs/commands",
  configuration: "docs/configuration",
  "configure-with-ai": "ai",
  dokka: "api/kotlin",
  "generated-defaults": "reference",
  "getting-started": "docs/getting-started",
  "gradient-colors": "reference/gradients",
  javadoc: "api/javadoc",
  "list-animations-command": "docs/commands/animations",
  "list-scripts-command": "docs/migration",
  "message-actionbar-command": "docs/commands/actionbar",
  "message-title-command": "docs/commands/title",
  "migration-2-to-3": "docs/migration",
  permissions: "docs/commands",
  placeholders: "docs/placeholders",
  "player-list": "docs/player-list",
  "reload-command": "docs/commands/reload",
  "runtime-support": "reference/compatibility",
  "scoreboard-toggle-command": "docs/commands/sidebar",
  scoreboard: "docs/sidebar",
  scripts: "docs/migration",
  "server-administrators": "docs/server",
  setup: "docs/install",
  "timings-syntax": "docs/animations",
  timings: "docs/formats",
  "title-messages": "docs/getting-started",
  troubleshooting: "docs/troubleshooting",
  "version-command": "docs/commands/version",
}

rmSync(output, { recursive: true, force: true })
cpSync("dist", output, { recursive: true })
// Keep the full standalone Viewer and existing release and API URLs. Astro owns all other pages.
for (const asset of [
  "web-viewer.html",
  "assets",
  "fonts",
  "img",
  "hud-preview",
  "hud-designer",
  "api/kotlin",
]) {
  cpSync(legacy + "/" + asset, output + "/" + asset, {
    recursive: true,
    force: false,
    errorOnExist: true,
  })
}
for (const file of readdirSync(legacy)) {
  if (!file.endsWith(".html") || ["404.html", "web-viewer.html"].includes(file)) continue
  const slug = file.slice(0, -5)
  if (!(slug in redirects) && !existsSync(output + "/" + slug + "/index.html") && slug !== "index")
    throw Error("Unmapped legacy page " + file)
}
const rules: string[] = []
for (const [from, to] of Object.entries(redirects)) {
  if (!existsSync(output + "/" + to + "/index.html")) throw Error("Missing destination " + to)
  for (const suffix of ["", "/", ".html"]) rules.push("/" + from + suffix + " /" + to + "/ 301")
}
rules.push("/developers.html /developers/ 301", "/web-viewer/ /web-viewer 301")
writeFileSync(output + "/_redirects", rules.join("\n") + "\n")
if (
  !jar ||
  !readFileSync(output + jar).equals(
    readFileSync("../build/release-assets/TitleManager-" + version + ".jar"),
  )
)
  throw Error("Pages must ship the validated plugin")
for (const path of [
  "_headers",
  "hud-preview/index.html",
  "hud-designer/titlemanager-minecraft-config.zip",
  "api/javadoc/index.html",
  "ai/docs.md",
  ".well-known/ai-catalog.json",
  "sitemap.xml",
  "404.html",
]) {
  if (!existsSync(output + "/" + path)) throw Error("Missing " + path)
}
for (const file of new Bun.Glob("**/*").scanSync(output)) {
  if (statSync(output + "/" + file).size > 25 * 1024 * 1024)
    throw Error("Oversized Pages asset " + file)
}
console.log(
  "Staged TitleManager " +
    version +
    " in " +
    output +
    " with " +
    rules.length +
    " legacy redirects",
)
