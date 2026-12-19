import { createHash } from "node:crypto"
import { textures } from "./src/lib/minecraft-assets"
const api = "https://mc-api.bisai.dev/v1/assets/"
// Puharesource's fixed account ID keeps the snapshot tied to the same player across name changes.
const customSkin = "entity/player/custom/puharesource.png"
const skinUrl = "https://mc-api.bisai.dev/v1/skin/143b3b133d37419193f8cc9df4dee85f"
const versionResponse = await fetch(api + "version")
if (!versionResponse.ok) throw Error("mc-api version lookup failed: " + versionResponse.status)
const { version } = await versionResponse.json()
const files: Record<string, { url: string; sha256: string }> = {}
const downloads = new Map<string, Buffer>()
for (const path of textures) {
  const url = path === customSkin ? skinUrl : api + "textures/" + path
  const response = await fetch(url, { signal: AbortSignal.timeout(15000) })
  if (!response.ok) throw Error(url + " returned " + response.status)
  const data = Buffer.from(await response.arrayBuffer())
  const size = path.startsWith("item/") ? 16 : path.startsWith("particle/") ? 8 : 64
  if (
    data.length < 24 ||
    data.toString("hex", 0, 8) !== "89504e470d0a1a0a" ||
    data.readUInt32BE(16) !== size ||
    (data.readUInt32BE(20) !== size && !(path === customSkin && data.readUInt32BE(20) === 32))
  )
    throw Error("Unexpected PNG dimensions or format at " + url)
  files[path] = { url, sha256: createHash("sha256").update(data).digest("hex") }
  downloads.set(path, data)
  console.log(path, data.length)
}
// Only replace the working set after all assets have been verified.
for (const [path, data] of downloads) await Bun.write("public/minecraft/" + path, data)
await Bun.write(
  "public/minecraft/manifest.json",
  JSON.stringify({ version, files }, null, 2) + "\n",
)
