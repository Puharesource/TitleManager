<p align="center">
  <img src="website/public/img/titlemanager_logo.svg" alt="TitleManager" width="160" />
</p>

<h1 align="center">TitleManager</h1>

<p align="center">
  Animated titles, actionbars, tab lists, scoreboards, gradients, and placeholders for Bukkit, Spigot, and Paper servers.
</p>

<p align="center">
  <a href="https://titlemanager.tarkan.dev"><img alt="Documentation" src="https://img.shields.io/badge/docs-titlemanager.tarkan.dev-2f81f7?style=for-the-badge" /></a>
  <a href="https://github.com/Puharesource/TitleManager/actions/workflows/ci.yml"><img alt="CI" src="https://img.shields.io/github/actions/workflow/status/Puharesource/TitleManager/ci.yml?branch=main&amp;style=for-the-badge&amp;label=CI" /></a>
  <a href="https://github.com/Puharesource/TitleManager/releases"><img alt="Releases" src="https://img.shields.io/github/v/release/Puharesource/TitleManager?include_prereleases&amp;style=for-the-badge" /></a>
  <a href="LICENSE.md"><img alt="License: Apache 2.0" src="https://img.shields.io/badge/license-Apache%202.0-green?style=for-the-badge" /></a>
</p>

---

TitleManager is the presentation layer for Minecraft servers that care about polish. Welcome players with animated titles, keep the tab list alive with gradients and placeholders, publish announcements without command-block gymnastics, and show a clean sidebar that updates without spamming duplicate packets.

The 3.x line is a modern rebuild of the classic TitleManager plugin: a safer configuration model, a shared animation engine for the plugin and web previews, explicit runtime support, generated API docs, and CI/CD-ready releases.

## Why server owners use it

- **First impressions that move**: configurable join titles, subtitles, actionbars, timings, and first-join variants.
- **A richer TAB screen**: animated player-list headers and footers with online counts, world time, server time, gradients, and custom animation files.
- **Clean sidebars**: up to 15 animated scoreboard lines backed by Bukkit scoreboard output.
- **Broadcasts and announcements**: send titles or actionbars on demand, or schedule rotating announcements from config.
- **Placeholder-friendly**: use TitleManager placeholders, PlaceholderAPI, Vault values, and BungeeCord-aware data when those integrations are installed.
- **Reload checks** keep the current HUD running if `/tm reload` cannot parse the new configuration. Later runtime checks can put TitleManager in safe mode.
- **Diagnostics when it matters**: `/tm diagnostics` reports runtime selection, integrations, animation health, and safe-mode failures.

## Supported servers

TitleManager targets Minecraft **1.8 through 26.3**. The plugin requires **Java 25** or later, including on older servers. Check that your server build can run on Java 25 before upgrading.

- Minecraft 1.17+ prefers stable Bukkit/Paper APIs.
- Minecraft 1.8 through 1.16 uses explicit per-version legacy NMS modules only where the API cannot cover the feature.
- Minecraft 1.7 is intentionally no longer supported in the 3.x line.

See the [runtime support matrix](https://titlemanager.tarkan.dev/reference/compatibility/) for the exact behavior by server version.

## Install

1. Download the plugin jar from [GitHub Releases](https://github.com/Puharesource/TitleManager/releases), Hangar, or the existing [SpigotMC resource page](https://www.spigotmc.org/resources/titlemanager.1049/).
2. Place the jar in your server's `plugins/` directory.
3. Restart the server.
4. Edit the generated files in `plugins/TitleManager/`.
5. Run `/tm reload`.

Fresh installs include default configs and animation files, so the default player-list footer works immediately.

## TitleManager HUD Designer

Use an assistant with web access. Copy the short prompt from [Configure with AI](https://titlemanager.tarkan.dev/ai/) or import the [skill ZIP](https://titlemanager.tarkan.dev/titlemanager-minecraft-config.zip). Both use the [online Markdown reference](https://titlemanager.tarkan.dev/ai/docs.md) for current settings, examples, commands and compatibility.

To install just this skill from the repository with the Skills CLI, run

```sh
npx skills@latest add Puharesource/TitleManager --skill titlemanager-minecraft-config
```

Include your plugin build (`/tm version`) and Minecraft server and client versions when they affect the request. For example, ask your assistant to do the following.

> Greet every player by name. Show a short welcome on the first visit and “Welcome back” on later visits.

Release assets include the matching reference and examples for comparing older builds. Check the build commit for snapshots.

## Configuration preview

```yaml
# plugins/TitleManager/player-list.yml
enabled: true
updateIntervalMilliseconds: 50
header: |-

  ${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}
  &r
footer: |-

  &7World time: &b%{12h-world-time}
  &7Server time: &b%{server-time}


  ${right-to-left} &b%{online}&7/&b%{max} &7Online Players ${left-to-right}
```

The docs site includes local animation previews and a playground, so you can tune animation timing before putting a config on a live server:

- [Animation playground](https://titlemanager.tarkan.dev/playground/)
- [Configuration guide](https://titlemanager.tarkan.dev/docs/configuration/)
- [Built-in animation examples](https://titlemanager.tarkan.dev/showcase/)

## Commands

| Command | Purpose |
| --- | --- |
| `/tm version` | Show the running TitleManager version and update status. |
| `/tm reload` | Reload configuration and animations. |
| `/tm diagnostics` | Inspect runtime modules, integrations, and safe-mode details. |
| `/tm animations` | List registered animation placeholders. |
| `/tm title ...` | Send or broadcast title messages. |
| `/tm actionbar ...` | Send or broadcast actionbar messages. |
| `/tm scoreboard toggle` | Toggle your sidebar. |
| `/tm playerlist toggle` | Toggle your player-list customization. |

## Developer API

TitleManager publishes a small Bukkit-facing API plus the shared animation core.

```kotlin
repositories {
    maven("https://repo.tarkan.dev")
}

dependencies {
    compileOnly("dev.tarkan.titlemanager:titlemanager-bukkit-api:3.0.0-SNAPSHOT")
}
```

Use `TitleManagerServices.findFor(plugin)` for optional integrations, or `TitleManagerServices.requireFor(plugin)` when TitleManager is a hard dependency.

API references are generated with both JavaDoc and Dokka:

- [API overview](https://titlemanager.tarkan.dev/developers/api/)
- [JavaDoc](https://titlemanager.tarkan.dev/api/javadoc/)
- [Dokka Kotlin docs](https://titlemanager.tarkan.dev/api/kotlin/)

For migration details, see the [2.x to 3.0 migration guide](https://titlemanager.tarkan.dev/docs/migration/).

## Build locally

Use JDK 25, Node.js 26 with npm and Bun 1.5. The Gradle wrapper downloads the project's Gradle version.

```bash
./gradlew check buildDocsSite :apps:bukkit-plugin:shadowJar prepareReleaseAssets
```

Useful outputs:

- Plugin jar: `apps/bukkit-plugin/build/libs/bukkit-plugin-<version>-all.jar`
- [Website and Pages build](website/README.md): `build/pages/`
- Astro documentation archive in `build/distributions/titlemanager-docs-site-<version>.zip`
- [Animation previews](website/manual/animation-playground.mdx) in `build/pages/manual/animation-playground/`
- HUD Designer skill ZIP and chat downloads: `build/release-assets/hud-designer/`
- Local public Maven repository bundle: `build/maven-repository/`

Run the [HUD Designer conversation evaluations](evals/hud-designer/README.md) separately when reviewing assistant behaviour. CI checks the files and release formats without model credentials.

## Contributing

Commit freely. Immediately before opening a pull request or draft, preview the net changes from your target's merge base with [TitleManager Doctor](scripts/doctor/README.md). Run one scoped fix pass, inspect the changes and verify the final candidate. CI and subsequent updates use read-only verification.

Use the [scoped Kotlin formatter](scripts/formatting/README.md) to check or fix selected Kotlin files and Gradle scripts.

Read the [performance requirements](docs/agents/performance.md) before designing a runtime change. The [PR workflow](docs/agents/performance.md#before-opening-a-pr) covers deterministic checks, CPU and memory comparisons, the 100-player Paper run and evidence for documentation-only changes.

## Preview the HUD locally

Run `./gradlew runViewer` to open a local HUD viewer. Join players, send
commands and inspect titles, actionbars, the player list and sidebars on
[32 matching server and client targets](testing/hud-simulation/MATRIX.md)
from 1.8 through 26.3. The [HUD simulation guide](testing/hud-simulation/README.md)
covers the Kotlin DSL, offline checks and reproducing a packet mismatch.

## Project layout

```text
engine/                     Portable presentation libraries
minecraft/                  Minecraft behaviour, authoring, platform contracts and Core
platforms/bukkit/           Public Bukkit API, adapters and version-specific NMS modules
apps/bukkit-plugin          Bukkit/Paper application and bundled defaults
apps/web-viewer             Local animation web viewer
testing/                    Conformance, simulation, packet writers and load tests
website/                    Astro website, documentation and Playground
```

## Release channels

- `main` publishes `3.0.0-SNAPSHOT` artifacts when repository publishing is enabled.
- `vX.Y.Z-alpha.N` publishes an Alpha release.
- `vX.Y.Z-beta.N` publishes a Beta release.
- `vX.Y.Z` publishes a stable release.

Publishing requires the repository publishing switch. Numbered 3.x releases can upload the same verified JAR to Modrinth, CurseForge and Voxel Shop. Each destination is enabled separately. See [publishing on plugin sites](docs/plugin-publishing.md) for setup, previews, retries and manual SpigotMC submission.

## License

TitleManager is licensed under the [Apache License, Version 2.0](LICENSE.md).

The documentation preview font is bundled from [IdreesInc/Minecraft-Font](https://github.com/IdreesInc/Minecraft-Font) under the SIL Open Font License 1.1.
