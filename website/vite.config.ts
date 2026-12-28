import { defineConfig } from "vite-plus"
import { lint as templates } from "./lint-templates.config"

const generated = [
  "public/**",
  ".generated/**",
  "manual/**",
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
    // The animation islands share manual.css, loaded by the manual layout.
    overrides: [
      {
        files: ["src/manual/*.tsx"],
        rules: {
          "shadcn/no-unknown-classes": [
            "error",
            {
              allow: [
                "tm-animation-playground",
                "tm-animation-playground__controls",
                "tm-animation-playground__examples",
                "tm-animation-playground__field",
                "tm-animation-playground__meta",
                "tm-animation-preview",
                "tm-animation-preview--error",
                "tm-animation-preview__obfuscated",
                "tm-animation-preview__output",
                "tm-animation-preview__status",
                "tm-animation-preview__title",
                "tm-comparison",
                "tm-comparison__row",
                "tm-comparison__stops",
              ],
            },
          ],
        },
      },
    ],
    jsPlugins: [{ name: "vite-plus", specifier: "vite-plus/oxlint-plugin" }],
    rules: { "vite-plus/prefer-vite-plus-imports": "error" },
  },
})
