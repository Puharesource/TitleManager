import published from "../releases.json"
import { version, jar } from "../generated/bukkit-api.json"

export const docsBuild = jar
  ? {
      tag: version,
      channel: version.endsWith("-SNAPSHOT") ? "snapshot" : "stable",
      page: "/docs/install/",
      jar,
    }
  : undefined
export const releases = docsBuild
  ? docsBuild.channel === "snapshot"
    ? [docsBuild, ...published]
    : [...published, docsBuild]
  : published

export function releaseNote(r: (typeof releases)[number] | undefined) {
  return !r
    ? "No builds in this channel in the current release index. Check GitHub for updates."
    : r === docsBuild
      ? "This build matches the site examples."
      : /^v?2\./.test(r.tag)
        ? "This release uses config.yml. For the separate files in the examples, use the documentation build."
        : "This build may use different settings. Check its release notes before copying examples."
}
