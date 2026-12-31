import assert from "node:assert/strict"
import { createHash } from "node:crypto"
import { readFileSync, readdirSync } from "node:fs"
import { textures } from "./src/lib/minecraft-assets"
import { files } from "./public/minecraft/manifest.json"

process.chdir(import.meta.dir)
const bundled = readdirSync("public/minecraft", { recursive: true, encoding: "utf8" })
  .filter((name) => name.endsWith(".png"))
  .map((name) => name.replaceAll("\\", "/"))
assert.deepEqual(bundled.sort(), Object.keys(files).sort(), "Untracked or missing Minecraft PNGs")
assert.deepEqual([...textures].sort(), bundled, "The renderer and texture manifest disagree")
function check(path: string, expected: string) {
  const digest = createHash("sha256").update(readFileSync(path)).digest("hex")
  assert.equal(digest, expected, "Unexpected HUD asset: " + path)
}
for (const [path, { sha256 }] of Object.entries(files)) check("public/minecraft/" + path, sha256)
check(
  "public/fonts/minecraft/Minecraft.otf",
  "ebc7a7be9f69479f02875af1fe79a2b93cc868b83be4f6369ecceb45fabe5ee6",
)
check(
  "public/fonts/minecraft/Minecraft-Bold.otf",
  "2a7216d047fd2991aa8a2fcbc002e0782a903d68de3cc248092ffa88aa941b4f",
)
check("public/valley.svg", "0995b9ef52c1a86884074b4f86d600484e9efccc44eddb3d8af7792dcdead37e")
