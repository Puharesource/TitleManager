import topics from "../generated/manual.json"
import { guides } from "./guides"

export const descriptions: Record<string, string> = {
  ...Object.fromEntries(topics.map(({ id, description }) => ["/manual/" + id + "/", description])),
  "/": "Customize your Minecraft server with TitleManager. Preview animated titles, actionbars, sidebars, boss bars and player lists, then download the free plugin.",
  "/showcase/":
    "Explore Minecraft server designs and built-in TitleManager animations. Preview the complete HUD and download the configuration for your server.",
  "/playground/":
    "Edit a Minecraft title, actionbar, boss bar, sidebar or player list in the TitleManager Playground. Preview the result and copy the YAML.",
  ...Object.fromEntries(
    guides.flatMap((group) => group.sections.map((topic) => [topic.href, topic.description])),
  ),
  "/docs/":
    "TitleManager documentation for Minecraft server admins and plugin developers. Installation, YAML settings, Bukkit API integration and troubleshooting.",
  "/ai/":
    "Configure TitleManager with your own AI assistant. Copy a short prompt or install the skill to use current settings and examples from the online docs.",
  "/performance/":
    "Compare TitleManager’s main thread time per tick across Paper server benchmarks, player counts and workloads. Inspect the measurements and raw results.",
  "/download/":
    "Download TitleManager for your Minecraft server. Choose a stable release or development build and check the release notes and installation guide.",
  "/stats/":
    "Explore server and player trends, Minecraft and Java versions, server software, plugin versions and settings reported to bStats by TitleManager servers.",
}

export const resources = [
  ["Documentation", "/docs/"],
  ["Server guide", "/docs/getting-started/"],
  ["Configuration instructions for AI assistants", "/ai/prompt.md"],
  ["Markdown index for settings, examples, commands and compatibility", "/ai/docs.md"],
  ["Configuration reference", "/configuration.md"],
  ["Bukkit developer guide", "/developers/getting-started/"],
  ["Playground", "/playground/"],
  ["Configure with AI", "/ai/"],
]
