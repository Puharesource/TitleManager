import { defineConfig } from "vite-plus"
import { lint as templates } from "./lint-templates.config"

const generated = [
  "public/**",
  "vendor/**",
  "src/generated/**",
  "src/releases.json",
  "dist/**",
  ".astro/**",
  "test-results/**",
]

export default defineConfig({
  test: { include: ["tests/**/*.test.ts"] },
  fmt: {
    semi: false,
    printWidth: 100,
    sortPackageJson: false,
    ignorePatterns: generated,
  },
  lint: {
    ignorePatterns: generated,
    options: { typeAware: true, typeCheck: true },
    extends: [templates],
    jsPlugins: [{ name: "vite-plus", specifier: "vite-plus/oxlint-plugin" }],
    rules: { "vite-plus/prefer-vite-plus-imports": "error" },
  },
})
