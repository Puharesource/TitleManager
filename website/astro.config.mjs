import { defineConfig } from "astro/config"
import tailwindcss from "@tailwindcss/vite"

export default defineConfig({
  build: { inlineStylesheets: "always" },
  redirects: {
    "/learn/welcome": "/playground/?feature=welcome",
    "/learn/return": "/playground/?example=return",
    "/learn/animate": "/playground/?example=animate",
    "/learn/sidebar": "/playground/?feature=sidebar",
    "/learn/announce": "/playground/?feature=announcements",
    "/learn/countdown": "/playground/?feature=countdown",
  },
  vite: { plugins: [tailwindcss()] },
  site: "https://titlemanager.tarkan.dev",
  devToolbar: { enabled: false },
})
