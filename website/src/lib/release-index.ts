import { repo } from "./content"

export const tracks = ["stable", "beta", "alpha", "snapshot"]
const endpoint = "https://repo.tarkan.dev/releases.json"

export async function releaseIndex() {
  const response = await fetch(endpoint, {
    credentials: "omit",
    referrerPolicy: "no-referrer",
    signal: AbortSignal.timeout(5000),
  })
  if (!response.ok) throw Error("Release index unavailable")
  const rows: unknown = await response.json()
  if (!Array.isArray(rows)) throw Error("Expected a release index")
  const releases = rows.map((row) => {
    const { tag, version, track, downloadUrl, notesUrl } = row
    if (
      typeof tag !== "string" ||
      !/^(?:snapshot-[a-f0-9]{7,40}|v?\d+\.\d+\.\d+(?:-(?:alpha|beta)\.\d+)?)$/.test(tag) ||
      typeof version !== "string" ||
      !/^\d+\.\d+\.\d+(?:-(?:SNAPSHOT|(?:alpha|beta)\.\d+))?$/.test(version) ||
      typeof track !== "string" ||
      !tracks.includes(track) ||
      notesUrl !== `${repo}/releases/tag/${tag}` ||
      downloadUrl !== `${repo}/releases/download/${tag}/TitleManager-${version}.jar`
    )
      throw Error("Invalid release links")
    return { tag, channel: track, page: String(notesUrl), jar: String(downloadUrl) }
  })
  if (!releases.some((r) => r.channel === "stable")) throw Error("No stable plugin")
  return releases
}
