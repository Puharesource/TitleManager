import { readdirSync } from "node:fs"
import { apiPath } from "../../api-pages"
import type { APIRoute } from "astro"
import { descriptions, resources } from "../lib/discovery"
import { repo } from "../lib/content"
import { guides } from "../lib/guides"

export function getStaticPaths() {
  return ["robots.txt", "sitemap.xml", "llms.txt", ".well-known/ai-catalog.json"].map(
    (resource) => ({ params: { resource } }),
  )
}

export const GET: APIRoute = ({ site, params }) => {
  const url = (path: string) => new URL(path, site).href
  const send = (body: string, type = "text/plain") =>
    new Response(body + "\n", { headers: { "Content-Type": type + "; charset=utf-8" } })
  switch (params.resource) {
    case "robots.txt":
      return send("User-agent: *\nAllow: /\n\nSitemap: " + url("/sitemap.xml"))
    case "sitemap.xml": {
      const api = readdirSync("public/api", { recursive: true, encoding: "utf8" })
        .filter((path) => path.endsWith(".html") && !path.endsWith("/navigation.html"))
        .sort()
        .map(apiPath)
      return send(
        [
          '<?xml version="1.0" encoding="UTF-8"?>',
          '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">',
          ...[...Object.keys(descriptions), ...api].map(
            (path) => "<url><loc>" + url(path).replaceAll("&", "&amp;") + "</loc></url>",
          ),
          "</urlset>",
        ].join("\n"),
        "application/xml",
      )
    }
    case "llms.txt": {
      const link = (name: string, path: string) => "- [" + name + "](" + url(path) + ")"
      return send(
        [
          "# TitleManager",
          "",
          "> TitleManager is a Minecraft server plugin for animated titles, actionbars, boss bars, sidebars and player lists.",
          "",
          "## Configuration and integration",
          "",
          ...resources.map(([name, path]) => link(name, path)),
          link("Settings, placeholders and Minecraft compatibility", "/reference/"),
          link("Bukkit API Javadoc", "/api/javadoc/"),
          link("Kotlin API for Bukkit", "/api/bukkit/"),
          link("Shared core API", "/api/core/"),
          link("Source code", repo),
          "",
          ...guides.flatMap(({ label, sections }) => [
            "## " + label,
            "",
            ...sections.slice(1).map(({ name, href }) => link(name, href)),
            "",
          ]),
          "## Examples",
          "",
          link("Server designs and animation gallery", "/showcase/"),
          "",
          "## Optional",
          "",
          link("Downloads and release notes", "/download/"),
          link("Plugin performance benchmarks", "/performance/"),
          link("Plugin usage statistics", "/stats/"),
        ].join("\n"),
      )
    }
    default:
      return send(
        JSON.stringify(
          {
            specVersion: "1.0",
            entries: [
              {
                identifier: "urn:air:" + site!.hostname + ":titlemanager-minecraft-config:skill",
                displayName: "TitleManager HUD Designer",
                type: "application/agent-skills+zip",
                url: url("/titlemanager-minecraft-config.zip"),
                representativeQueries: [
                  "How do I configure a welcome title for a Minecraft server?",
                  "Help me build a TitleManager sidebar in YAML.",
                  "How do I animate a player list header with TitleManager?",
                ],
              },
            ],
          },
          null,
          2,
        ),
        "application/ai-catalog+json",
      )
  }
}
