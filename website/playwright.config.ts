import { defineConfig } from "@playwright/test"
export default defineConfig({
  testDir: "tests",
  testMatch: "**/*.spec.ts",
  timeout: 60000,
  use: { baseURL: "http://127.0.0.1:4392", reducedMotion: "reduce" },
  webServer: {
    command: "vp preview --host 127.0.0.1 --port 4392 --strictPort",
    port: 4392,
    reuseExistingServer: false,
  },
})
