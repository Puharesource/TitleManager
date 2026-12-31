import { defineConfig } from "astro/config"
import { fileURLToPath } from "node:url"
import mdx from "@astrojs/mdx"
import react from "@astrojs/react"
import tailwindcss from "@tailwindcss/vite"

export default defineConfig({
  integrations: [mdx(), react()],
  build: { inlineStylesheets: "auto" },
  redirects: {
    "/docs/commands/sidebar": "/docs/commands/toggle/#sidebar",
    "/docs/commands/playerlist": "/docs/commands/toggle/#playerlist",
    "/reference/scoreboard": "/reference/sidebar/",
    "/reference/announcer": "/reference/announcements/",
    "/reference/hooks": "/docs/migration/",
    "/reference/integrations": "/docs/migration/",
    "/learn/welcome": "/playground/?feature=welcome",
    "/learn/return": "/playground/?example=return",
    "/learn/animate": "/playground/?example=animate",
    "/learn/sidebar": "/playground/?feature=sidebar",
    "/learn/announce": "/playground/?feature=announcements",
    "/learn/countdown": "/playground/?feature=countdown",
  },
  vite: {
    plugins: [tailwindcss()],
    resolve: {
      alias:
        process.env.TITLEMANAGER_SITE_BUILD === "1"
          ? {
              "@titlemanager/sidebar": fileURLToPath(
                new URL(
                  "./src/generated/sidebar/TitleManager-minecraft-sidebar.mjs",
                  import.meta.url,
                ),
              ),
            }
          : {},
    },
  },
  site: "https://titlemanager.tarkan.dev",
  devToolbar: { enabled: false },
})
