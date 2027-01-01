import assert from "node:assert/strict"
import { readFileSync, readdirSync } from "node:fs"
import { unzipSync } from "fflate"
import { browserDeclarations } from "./browser-declarations"

process.chdir(import.meta.dir)
const version = readFileSync("../gradle.properties", "utf8").match(
  /^titleManagerCoreVersion=(\S+)/m,
)?.[1]
assert(version)
function check(path: string, expected: Uint8Array) {
  const actual = readFileSync("vendor/" + path)
  if (actual.equals(expected)) return
  if (path.endsWith(".d.mts")) {
    assert.deepEqual(
      browserDeclarations(actual.toString("utf8")),
      browserDeclarations(new TextDecoder().decode(expected)),
      "Stale Kotlin browser declarations: vendor/" + path,
    )
    return
  }

  // Show the first difference even for minified modules, without dumping the entire bundle.
  let offset = 0
  while (offset < actual.length && actual[offset] === expected[offset]) offset++
  const context = (bytes: Uint8Array) =>
    JSON.stringify(new TextDecoder().decode(bytes.subarray(Math.max(0, offset - 40), offset + 80)))
  assert.fail(
    `Stale Kotlin browser input: vendor/${path} at byte ${offset}\n` +
      `Checked in: ${context(actual)}\nGenerated:  ${context(expected)}`,
  )
}

// Compare against a fresh build without modifying the inputs used by JDK-free development.
const hud = await Bun.build({ entrypoints: ["hud-entry.js"], target: "browser", minify: true })
check("hud-" + version + ".mjs", new Uint8Array(await hud.outputs[0].arrayBuffer()))
check(
  "core-" + version + ".d.mts",
  readFileSync(
    "../minecraft/core/build/dist/js/productionLibrary/TitleManager-minecraft-core.d.mts",
  ),
)
const prefix = "@titlemanager/sidebar/"
const files = unzipSync(
  readFileSync("../build/distributions/titlemanager-browser-" + version + ".zip"),
  {
    filter: ({ name }) => name.startsWith(prefix) && name !== prefix,
  },
)
const directory = "sidebar-" + version
assert.deepEqual(
  readdirSync("vendor/" + directory).sort(),
  Object.keys(files)
    .map((name) => name.slice(prefix.length))
    .sort(),
)
for (const [name, bytes] of Object.entries(files))
  check(directory + "/" + name.slice(prefix.length), bytes)
