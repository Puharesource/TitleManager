import {
  cpSync,
  existsSync,
  readdirSync,
  readFileSync,
  rmSync,
  statSync,
  writeFileSync,
} from "node:fs"
import { browser, jar, version, coreVersion } from "./src/generated/bukkit-api.json"
import { dokkaPage } from "./api-pages"

import topics from "./src/generated/manual.json"

const aliases = "../build/docs/aliases"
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
// Astro emits separate module scripts for the components on each page. Let the
// browser fetch their static dependencies in parallel on a first visit.
const scan = new Bun.Transpiler({ loader: "js" })
const imports = new Map<string, string[]>()
for (const name of readdirSync(output + "/_astro")) {
  if (!name.endsWith(".js")) continue
  const file = "/_astro/" + name
  const modules = scan.scanImports(readFileSync(output + file))
  imports.set(
    file,
    modules
      .filter((entry) => entry.kind === "import-statement" && entry.path.startsWith("./"))
      .map((entry) => "/_astro/" + entry.path.slice(2)),
  )
}
for (const name of new Bun.Glob("**/*.html").scanSync(output)) {
  if (name.startsWith("api/")) continue
  const file = output + "/" + name
  const html = readFileSync(file, "utf8")
  const modules = new Set<string>()
  for (const [, src] of html.matchAll(/<script type="module" src="(\/_astro\/[^"]+\.js)"/g))
    modules.add(src)
  for (const src of modules) {
    for (const dep of imports.get(src) ?? []) modules.add(dep)
  }
  if (!modules.size) continue
  const hints = Array.from(modules, (src) => `<link rel="modulepreload" href="${src}">`).join("")
  writeFileSync(file, html.replace("</head>", hints + "</head>"))
}
// Keep the original API addresses alongside the current per-module URLs.
cpSync("../build/docs/api/kotlin", output + "/api/kotlin", { recursive: true })
// The old Kotlin links still serve Dokka pages. Give them the same initial
// tab state and signature layout as the current API docs.
for (const name of new Bun.Glob("**/*.html").scanSync(output + "/api/kotlin")) {
  if (name.endsWith("navigation.html")) continue
  const file = output + "/api/kotlin/" + name
  writeFileSync(file, dokkaPage(readFileSync(file, "utf8")))
}

// The public URL has no trailing slash. Keep the same file in the release ZIP.
cpSync(output + "/manual/web-viewer/index.html", output + "/web-viewer.html")

// Pages serves only the sample replay. The standalone viewer can also connect
// to a live server and must keep its own controls.
const viewer = output + "/hud-preview/index.html"
writeFileSync(
  viewer,
  readFileSync(viewer, "utf8")
    .replace("<body>", '<body class="sample">')
    .replace('id="sampleInfo" hidden', 'id="sampleInfo"')
    .replace('id="detail"', 'id="detail" hidden')
    .replace(
      "</head>",
      `<style>
      header h1 { min-inline-size: 8.7em }
      #connection { min-inline-size: 7rem; text-align: end; line-height: 1.5rem }
      #count { min-block-size: calc(1.6em + 4px) }
      #version { min-inline-size: 10.6em }
      #recipient { min-inline-size: 5em }
      #position { min-height: 1.6em }
      #viewport { --gui-font: 1.875cqw }
    </style></head>`,
    ),
)
// Cloudflare uses the existing redirects. Static release hosts can serve the
// original flat filenames directly, including their in-page bookmarks.
rmSync(aliases, { recursive: true, force: true })
for (const { id } of topics) {
  if (id === "introduction" || id === "web-viewer") continue
  if (!(id in redirects) && !existsSync(output + "/" + id + "/index.html"))
    throw Error("Unmapped manual page " + id)
  cpSync(output + "/manual/" + id + "/index.html", aliases + "/" + id + ".html")
}
for (const name of ["dokka", "javadoc"]) {
  const target = "/" + redirects[name] + "/index.html"
  writeFileSync(
    aliases + "/" + name + ".html",
    `<!doctype html><meta charset="utf-8"><title>TitleManager API</title><a href="${target}">Open API reference</a><iframe title="API reference" src="${target}" style="width:100%;height:92vh;border:none"></iframe>`,
  )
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
if (
  !browser ||
  !readFileSync(output + browser).equals(
    readFileSync("../build/distributions/titlemanager-browser-" + coreVersion + ".zip"),
  )
)
  throw Error("Pages must ship the tested browser packages")
for (const path of [
  "_headers",
  "hud-preview/index.html",
  "hud-designer/titlemanager-minecraft-config.zip",
  "titlemanager-minecraft-config.zip",
  "fonts/minecraft/Minecraft.otf",
  "fonts/minecraft/Minecraft-Bold.otf",
  "fonts/minecraft/LICENSE",
  "Minecraft-font-LICENSE.txt",
  "api/kotlin/index.html",
  "api/bukkit/index.html",
  "api/core/index.html",
  "api/javadoc/index.html",
  "ai/docs.md",
  ".well-known/ai-catalog.json",
  "sitemap.xml",
  "404.html",
]) {
  if (!statSync(output + "/" + path).size) throw Error("Empty " + path)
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
