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
