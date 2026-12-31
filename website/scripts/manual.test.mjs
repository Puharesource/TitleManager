import assert from "node:assert/strict"
import { readFileSync, readdirSync } from "node:fs"
import { test } from "node:test"
import { decodeHTML } from "entities"

const built = (file) => readFileSync("../build/pages/" + file, "utf8")
const manual = (topic) => built("manual/" + topic + "/index.html")
const text = (html) => decodeHTML(html.replace(/<[^>]+>/g, ""))

await test("each manual page and release alias preserves its section links", () => {
  for (const file of readdirSync("manual")) {
    const id = file.replace(/\.mdx$/, "")
    const html = manual(id)
    if (id !== "introduction")
      assert.equal(readFileSync("../build/docs/aliases/" + id + ".html", "utf8"), html)
    for (const [, topic, hash] of html.matchAll(/href="\/manual\/([\w-]+)\/#([^"]+)"/g)) {
      assert.ok(manual(topic).includes('id="' + hash + '"'), file + " → " + topic + "#" + hash)
    }
  }
})

await test("admins can inspect the release prompt, install the skill and review a proposal", () => {
  const guide = manual("configure-with-ai")
  const prompts = Array.from(guide.matchAll(/<textarea[^>]*>(.*?)<\/textarea>/gs), (m) =>
    text(m[1]),
  )
  assert.deepEqual(prompts, [built("hud-designer/titlemanager-hud-prompt.txt")])
  assert.ok(prompts[0].includes("https://titlemanager.tarkan.dev/ai/prompt.md"))
  assert.ok(guide.includes('href="https://titlemanager.tarkan.dev/ai/docs.md"'))
  assert.ok(built("index.html").includes('href="/ai/"'))
  for (const asset of ["titlemanager-hud-reference.md", "titlemanager-minecraft-config.zip"]) {
    assert.ok(guide.includes('href="/hud-designer/' + asset + '" download'), asset)
    assert.ok(built("hud-designer/" + asset).length, asset)
  }
  for (const source of ["./titlemanager-minecraft-config", "Puharesource/TitleManager"])
    assert.ok(
      text(guide).includes(
        "npx skills@latest add " + source + " --skill titlemanager-minecraft-config",
      ),
    )
  assert.ok(guide.includes('href="/showcase/"'))
  assert.ok(guide.includes('href="/playground/"'))
  const rules = built("_redirects")
  assert.ok(rules.includes("/web-viewer.html /playground/ 301"))
  assert.ok(rules.includes("/hud-preview/ /showcase/ 301"))
  assert.ok(built("reference/index.html").includes("docs/offline-validation.md"))
})

await test("the HUD Designer guide leads to the offline editor instructions for the installed release", () => {
  assert.ok(
    manual("configure-with-ai").includes('href="/manual/configuration/#check-yaml-in-your-editor"'),
  )
  const configuration = manual("configuration")
  assert.ok(configuration.includes('id="check-yaml-in-your-editor"'))
  for (const term of [
    "titlemanager-schemas-",
    "snapshot-",
    "vscode-settings.json",
    "yaml.schemas",
    "textFormat: html",
  ])
    assert.ok(text(configuration).includes(term), term)
})
