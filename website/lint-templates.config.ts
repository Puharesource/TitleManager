import type { OxlintConfig, OxlintOverride } from "vite-plus/lint"

// shadcn reads the shared CSS. Astro scopes these selectors to individual templates.
const scopedStyles = {
  "components/Editor": "editor row monitor stage playback",
  "components/FeatureScenes": "panorama encounter description interaction view",
  "components/HudSample": "sample",
  "components/WelcomeFrame": "mc-welcome", // From the shared Minecraft HUD stylesheet.
  "pages/manual/*": "manual-layout contents",
  "pages/ai": "row",
  "components/DocCode": "snippet tools filename",
  "layouts/Guide": "guide jump pager topic",
  "pages/docs/index": "directory audiences shortcuts",
  "pages/download": "row",
  "pages/index": "hero landscape daylight story round track hook phone-ai worlds",
  "pages/reference/*": "reference-sample setting-pair setting-details",
  "pages/showcase": "chooser preview vista row",
  "pages/stats": "series numbers plot time-marker high low axis count share",
}

export const lint = {
  jsPlugins: ["@shadcn/lint"],
  rules: {
    "shadcn/no-arbitrary-values": "error",
    "shadcn/no-raw-colors": "error",
    "shadcn/require-static-classes": "error",
    "shadcn/no-unknown-classes": "error",
  },
  overrides: Object.entries(scopedStyles).map(([name, classes]): OxlintOverride => ({
    files: [`**/${name}.astro.tsx`],
    rules: { "shadcn/no-unknown-classes": ["error", { allow: classes.split(" ") }] },
  })),
} satisfies OxlintConfig

export default { lint }
