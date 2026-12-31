import assert from "node:assert/strict"
import { readFileSync, readdirSync } from "node:fs"
import { unzipSync } from "fflate"

process.chdir(import.meta.dir)
const version = readFileSync("../gradle.properties", "utf8").match(
  /^titleManagerCoreVersion=(\S+)/m,
)?.[1]
assert(version)
function check(path: string, expected: Uint8Array) {
  assert(
    readFileSync("vendor/" + path).equals(expected),
    "Stale Kotlin browser input: vendor/" + path,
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
