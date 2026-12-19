const response = await fetch(
  "https://api.github.com/repos/Puharesource/TitleManager/releases?per_page=100",
)
if (!response.ok) throw Error("Could not refresh releases")
type Asset = { name: string; browser_download_url: string }
type Release = {
  assets: Asset[]
  draft: boolean
  prerelease: boolean
  tag_name: string
  html_url: string
}
const releases = ((await response.json()) as Release[])
  .filter((r) => !r.draft)
  .map((r) => {
    const url = (pat: RegExp) => r.assets.find((a) => pat.test(a.name))?.browser_download_url
    const tag = r.tag_name
    return {
      tag,
      channel: !r.prerelease
        ? "stable"
        : /snapshot/i.test(tag)
          ? "snapshot"
          : /alpha/i.test(tag)
            ? "alpha"
            : /beta/i.test(tag)
              ? "beta"
              : "preview",
      page: r.html_url,
      jar: url(/^TitleManager-[0-9.]+(?:-(?:SNAPSHOT|alpha|beta)[.\d]*)?\.jar$/i),
      skill: url(/minecraft-config.zip$/),
      ref: url(/hud-reference.md$/),
      api: url(/api-reference.*zip$/),
    }
  })
  .filter((r) => r.jar)
if (!releases.some((r) => r.channel === "stable")) throw Error("No stable plugin")
await Bun.write("src/releases.json", JSON.stringify(releases, null, 2))
export {}
