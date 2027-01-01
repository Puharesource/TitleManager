# TitleManager website

Run `bun install --frozen-lockfile` and `bun run dev` from this directory. The Astro site reads the configuration skill and reviewed performance report from the parent checkout. Local website work needs no JDK. Without the release JAR, the install page explains how to build it from source.

To [capture a private Scenario](../testing/hud-simulation/SCENARIOS.md#capture-a-private-scenario),
run `bun website/capture.ts` from the repository root with the documented inputs.
This optional simulation command uses Java 25 and reuses the website’s
renderer and bundled assets in headless Chromium.

## Shipped Showcase

The default design replays six seconds of [sample data](../testing/hud-simulation/capture/skyhaven.json). The browser starts on the greeting at tick 34. The ZIP and HUD Designer’s `/ai/showcase.md` use the files from the plugin resources, selected by the [shipped benchmark](../testing/hud-simulation/BENCHMARKS.md). Renaming the server reuses the recorded colours for the edited text. The downloaded YAML lets the plugin animate the new name. Edits stay local.

After installing website dependencies and Chromium, use Java 25 with the HUD simulation dependencies cached. From the repository root, run the following with a new output directory.

```sh
bun website/verify-hud-assets.ts
bun website/verify-showcase.ts build/showcase
```

The check compares the recording, Scenario, benchmark inputs and Packet stream with a fresh installation. It verifies all 120 ticks and replays the download through tick 34. Compare `marketplace/website.png` and `marketplace/frame.png` alongside `packets.json`, `diagnostics.json` and `evidence.txt`. CI includes these files in **listing-preview**. No live server or marketplace credentials are needed.

For intentional changes, review the new output, then run `bun website/verify-showcase.ts build/new-showcase --write` and commit `website/vendor/skyhaven.json`. This command always records the public Scenario. Keep private designs in the separate local capture command above.

## Documentation and releases

Astro builds the main guides, the [plugin manual](manual/introduction.mdx) and the [Animation Playground](manual/animation-playground.mdx). Add a manual topic under `manual/` and register its ID in `prepare.ts`. Preserve existing heading IDs for bookmarks. The animation examples use the Kotlin/JS HUD bundle. The default configuration reference and HUD Designer downloads are generated during preparation.

From the repository root, `./gradlew buildDocsSite` stages the deployable site in `build/pages/`. Use `./gradlew bundleDocsSite` to build `build/distributions/titlemanager-docs-site-<version>.zip`. Serve the extracted directory at the root of a static HTTP server. The archive includes the old flat HTML filenames for servers without Cloudflare redirects. The public website uses the redirects in [stage-pages.ts](stage-pages.ts).

Gradle supplies the current plugin JAR, Kotlin/JS libraries and API documentation. Local development uses the checked-in browser libraries. Both modes use the same Astro pages. The release build leaves the checked-in development bundles untouched.

## Pages publication

The Docs workflow checks pull requests and main. It builds the plugin, API references, browser ZIP and Maven repository together. The stable channel stays selected by default. To reproduce the publication checks, run from the repository root with Java 25, Node 26, Python 3 and Bun installed.

```sh
./gradlew buildDocsSite syncPublicMavenRepository \
  :minecraft:core:verifyJsPackageMetadata :minecraft:formatting:jsNodeTest
cd website
bunx playwright install chromium
bun verify-gradients.ts
python3 ../scripts/contracts/presentation.py --jvm-browser
TITLEMANAGER_SITE_BUILD=1 bun run verify
bun verify-snippets.ts
../gradlew -p snippets classes
bun stage-pages.ts
```

The plugin CLI checks the rendered configuration packages locally. The standalone [snippet build](snippets/build.gradle.kts) compiles the Java and Kotlin examples against the staged BOM and Bukkit API. Only the local Maven repository supplies TitleManager libraries.

The [TypeScript Shop example](src/lib/shop.ts) is both the displayed source and the module executed by the Sidebar guide. The strict site check covers its types. Playwright compares Alice and Bob at 175 ms against the JVM [reference frames](../scripts/contracts/sidebar.txt), steps backwards and checks the published browser ZIP against the module used by the release build. The Playground also uses this package to switch score capabilities without changing copied YAML. Live data, whole-configuration validation and Scenarios stay outside the website.

The Pages artifact in `build/pages/` contains Astro, plugin and browser downloads, HUD Designer packages, Minecraft fonts, API references and redirects. Run `bunx wrangler@4 pages dev ../build/pages` from this directory for a local preview. Only the gated workflow publishes it.

## Development tools

Use Bun with a Node.js release supported by Astro and [Vite+](https://viteplus.dev/guide/). Install Chromium once with `bunx playwright install chromium`. Run `bun run verify` for the full check, unit test and browser test sequence. Vite Task runs these scripts in order.

- `bun run format` formats the website with Oxfmt.
- `bun run lint` runs Oxlint with type information and the [shadcn rules](https://github.com/shadcn-ui/lint).
- `bun run check` checks Astro components, formatting, types, lint rules and template classes.
- `bun run test` runs the example and asset tests with Vitest.
- `bun run test:browser` builds the site and runs Playwright against a local Vite preview.

Astro handles routing and static page generation. Its Vite dependency resolves to the same Vite and Rolldown build as Vite+. Keep the Vite alias in `package.json` aligned with `bunx vp toolchain` when upgrading Vite+. The project config lives in `vite.config.ts`.

## Lighthouse

Run `bun run build` first. Then run `bun run lighthouse` to check all main site pages on mobile and desktop. The command starts a local production preview, runs Lighthouse through Bunx with Playwright Chromium, and exits with a failure if any category scores below 100. Run on an idle machine to reduce timing variation.

Pass sitemap paths to focus on specific pages, for example `bun run lighthouse / /playground/ /api/core/`. Use `bun run lighthouse --all` for every sitemap entry including generated API pages. A full run takes several hours. The browser suite also checks the sitemap, metadata, local links and AI discovery files on every build it tests.

## Website UI

[Tailwind CSS](https://tailwindcss.com/docs/installation/framework-guides/astro) runs through the Vite plugin. Keep the shared theme and reusable control styles in `src/style.css`. The build loads Tailwind’s theme and utilities without Preflight so the site keeps its element defaults and the shared Minecraft HUD keeps its pixel measurements.

[UI SDK Web Components](https://ui-sdk.dev/docs/web-components) provide the controls across the site. Use `Choice.astro`, `Range.astro` and `Disclosure.astro` for selections, sliders and expandable sections. Use the SDK trigger for dialogs and popovers, `ui-toolbar-button` for grouped actions, and `ui-button` with `onAction` for standalone actions. The command palette uses the site index and the SDK text matcher to preserve aliases and abbreviations. Keep Minecraft rendering and plugin configuration in the preview modules.

In browsers with WebMCP, the site registers UI SDK’s snapshot, query and action tools. The browser asks before an agent overwrites the clipboard or downloads a setup. The browser tests simulate the WebMCP host in an isolated context and exercise the real SDK bridge.

Choose icons in [Icones](https://icones.js.org/collection/lucide). Use `<Icon name="search" />` for Lucide and an explicit collection prefix for a fallback, such as `<Icon name="simple-icons:github" />` for a brand. The Astro component renders SVGs from local Iconify packages at build time. Give the containing control an accessible name.

Oxlint checks script code directly. To check Astro markup, `lint-templates.ts` uses Astro’s editor converter to produce temporary TSX, runs the same shadcn rules and maps diagnostics back to the original files. Use the package scripts above to include this step. When a component needs a scoped CSS selector, add its exact name to the matching template in `scopedStyles` in `lint-templates.config.ts`.

## Versioned inputs

The website builds its command pages, manual permission table and AI command reference from
`vendor/commands.json`. To refresh it after changing a command, run
`./gradlew :apps:bukkit-plugin:test --tests CommandReferenceTest` from the repository root.
A mismatch fails the test and writes the installed definitions to
`apps/bukkit-plugin/build/reports/commands.json`. Review and copy the result to
`website/vendor/commands.json`, update the examples in `website/src/lib/commands.ts` and rerun the test.

Bun installs `@titlemanager/sidebar` from the versioned folder under `vendor/`. The import script extracts it from the release browser ZIP. The versioned Kotlin/JS HUD bundle includes both the multiplatform client and core. Rebuild it after changing either module with `./gradlew :testing:hud-client:compileProductionExecutableKotlinJs && sh website/import-hud.sh` from the repository root. The core declarations and three compressed API references in vendor come from TitleManager 3.0.0-SNAPSHOT in this checkout. Website builds use those files directly. To refresh the website inputs without building the full site, run from the repository root.

```sh
./gradlew bundleBrowserPackages :testing:hud-client:compileProductionExecutableKotlinJs :minecraft:core:verifyJsPackageMetadata :minecraft:core:dokkaGeneratePublicationHtml :platforms:bukkit:api:dokkaGeneratePublicationHtml :platforms:bukkit:api:dokkaGeneratePublicationJavadoc
sh website/import-plugin.sh
```

Update version imports and the displayed revision together when changing releases. The Download page reads the [shared release index](../docs/plugin-publishing.md#shared-release-index) on load. The saved releases supply the initial stable link and the fallback if the index is unavailable. Run `bun run releases` from website to refresh that fallback from the same index and review the diff before committing it. Release channels without a JAR remain unavailable. API and configuration files belong to their own build.

The home illustration is original vector artwork from the approved First light sketch. The six other voxel landscapes are generated with `bun scenery.ts`. The existing TitleManager logo is unchanged. HUD typography uses the bundled Minecraft font files and OFL license. The other fonts are self-hosted from Fontsource. Editor changes stay in memory while the page is open. The browser remembers the theme, documentation language, build tool and Minecraft version. No site code sends settings to an external service.

## Plugin stats

The [stats page](https://titlemanager.tarkan.dev/stats/) reads the public [bStats API](https://bstats.org/docs/rest-api) for [TitleManager on Bukkit](https://bstats.org/plugin/bukkit/TitleManager/7318). The homepage requests one server reading when the stats link scrolls into view. The stats page requests 30 days of half-hour server and player counts and loads each breakdown on demand. Requests omit credentials and referrers. Builds and automated tests need no bStats connection.

Each breakdown uses only the servers reporting that chart. Java uses the major version totals in `seriesData`. The patch versions in `drilldownData` count those same servers. Keep [custom chart IDs](../apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/metrics/MetricsService.kt) stable to preserve history. A maintainer needs to register each new SimplePie on bStats before it can show data. Missing charts and empty results leave other charts available. See [what the plugin reports](manual/setup.mdx).

From `website/`, run `bun run test tests/bstats.test.ts`, then `bun run build && bun x playwright test tests/stats.spec.ts`. Controlled responses cover a missing player history, a missing feature chart, recovery after an outage, keyboard navigation and screen reader labels. On a 375-pixel viewport, 2 of 3 reporting servers show 66.7% even when the activity chart shows 100 servers.

## Minecraft textures

The HUD uses unmodified PNGs from [mc-api](https://mc-api.bisai.dev/). Run `bun run assets` from the website directory to refresh the bundled textures. Review the PNGs and [manifest](public/minecraft/manifest.json) together. The manifest records the Minecraft version, source URLs and SHA-256 hashes. Builds and visitor previews read the local files without sending player names or edits to the API.

The roster pairs all nine default Minecraft characters with their skins and includes a snapshot of Puharesource’s skin. Portraits use the face and outer layer of each texture. The asset refresh uses a fixed UUID for Puharesource. The spare hotbar items and roster are sample game state. TitleManager still controls the text, animations, display positions and progress bars. The same assets and layout render [private captures](../testing/hud-simulation/SCENARIOS.md#capture-a-private-scenario).

## Compare simulated HUD frames

The Docs workflow checks the versioned Kotlin/JS HUD, core declarations and Sidebar package against the current build. Kotlin/JS can emit independent TypeScript exports in different orders, so the check compares declarations by name and preserves overload order. It compares all other files byte for byte. Use **Bun 1.5.0** for both verification and [refreshes](#versioned-inputs), since the minifier affects the bundle bytes. With Java 25 and Node 26, run these commands from the root of a clean checkout.

```sh
(cd website && bun install --frozen-lockfile && bunx playwright install chromium)
./gradlew copyDocsSiteCore :testing:hud-simulation:test --tests '*HudCaptureTest'
bun website/verify-browser-bundles.ts
bun website/verify-hud-assets.ts
bun website/verify-capture.ts
bun website/verify-hud-frames.ts build/hud-frames
```

Choose a new output directory for each run. The [Scenario](../testing/hud-simulation/capture/steve.json) sets Steve’s ping, health and level to match the Sidebar guide. At tick 7 the [design](../testing/hud-simulation/capture/sidebar/sidebar.yml) should show the heart and item textures on 1.21.11 and fallback text on 1.21.5. The extra Rank row deliberately references an unavailable resource pack. Expect a missing-texture square on the newer client and “VIP” on the older one. The check compares both screenshots within the same Chromium installation, verifies glyphs and geometry, and checks local assets against their digests. To reproduce a failure in a disposable checkout, replace `particles:heart` with `item/diamond` in the design and repeat the last command.

For PR Evidence, run the same Scenario in clean target and candidate checkouts on the same host. Attach the matching simulated `frame.png` pair as **Before** and **After**, with each `evidence.txt` recording the revision, command, Scenario, recipient, versions, tick and display settings. Compare `website.png` with the simulated frame at each revision. Review the [Client state, Packet stream and Diagnostics](../testing/hud-simulation/SCENARIOS.md#capture-a-private-scenario) alongside them. The Docs artifact `simulated-hud` includes only this public example. These verification scripts, fixtures and browser bundles run outside the installed plugin and require no plugin benchmarks or live Paper runs.
