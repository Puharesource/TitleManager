<p align="center">
  <img src="docs/site/static/img/titlemanager_logo.svg" alt="TitleManager" width="160" />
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

See the [runtime support matrix](https://titlemanager.tarkan.dev/runtime-support) for the exact behavior by server version.

## Install

1. Download the plugin jar from [GitHub Releases](https://github.com/Puharesource/TitleManager/releases), Hangar, or the existing [SpigotMC resource page](https://www.spigotmc.org/resources/titlemanager.1049/).
2. Place the jar in your server's `plugins/` directory.
3. Restart the server.
4. Edit the generated files in `plugins/TitleManager/`.
5. Run `/tm reload`.

Fresh installs include default configs and animation files, so the default player-list footer works immediately.

## TitleManager HUD Designer

Run `/tm version` in Minecraft or check the startup log. Find that version on [GitHub Releases](https://github.com/Puharesource/TitleManager/releases). For a snapshot, match the build commit too. Use **Assets** from the same release as your JAR. The GitHub source archives can contain a development reference.

- **Skill upload** — Import `titlemanager-minecraft-config.zip` intact in a client that supports skill ZIPs and bundled files.
- **Chat** — Paste `titlemanager-hud-prompt.txt` offline, attach `titlemanager-hud-reference.md` or paste `titlemanager-hud-browse.txt` in a chat that can open links.
- **Skills CLI** — With Node.js and npm installed, extract the skill ZIP into your agent project. From the directory containing the extracted folder, install only HUD Designer.

```sh
npx skills@latest add ./titlemanager-minecraft-config --skill titlemanager-minecraft-config
```

For the current development snapshot, install directly from the default branch.

```sh
npx skills@latest add Puharesource/TitleManager --skill titlemanager-minecraft-config
```

Check the installed `references/configuration.md` against your plugin. If the release predates these assets or you cannot confirm a match, share the exact version and redacted shipped files. Ask for a mockup until release-specific settings can be verified. For 2.x, back up and let the plugin migrate first. Give the assistant your Minecraft server and client versions and describe what players should see.

> Wait 1.5 seconds after joining. Show “Welcome to Ravenhold” on the first visit and “Welcome back” on later visits. Hold for three seconds with a half-second fade on each end.

See the [example welcome file](skills/titlemanager-minecraft-config/examples/welcome-title.yml). The installed skill includes its own references and works without browsing or a checkout.

## Validate a configuration offline

Use **Java 25 or later** and the plugin JAR from the [GitHub release](https://github.com/Puharesource/TitleManager/releases) you intend to deploy. Releases with this command run the validator directly, without a Minecraft installation, extra libraries or a source checkout. Rename the downloaded JAR to `TitleManager.jar` for this example.

```sh
mkdir candidate
echo 'updateIntervalMilliseconds: 50' > candidate/player-list.yml
java -jar TitleManager.jar ./candidate
```

For an existing installation, pass `./plugins/TitleManager` instead. Use the plugin data directory itself. Missing or empty split files use bundled defaults, so an empty directory tests the defaults. The validator uses a disposable copy for defaults, 2.x migration and backups. It leaves the original files untouched. To upgrade, back up your installation and let the plugin migrate it on startup.

| Exit code | Meaning |
| --- | --- |
| `0` | Offline checks passed. Verify the remaining checks on the target server. |
| `1` | Invalid configuration. Correct the reported setting or animation and run again. |
| `2` | Invocation or file access error. Check the directory, permissions and temporary storage. |

Offline checks include loading, animation compilation, the 15-row Sidebar limit and the proxy setting in `advanced.yml`. To check compatibility, supply evidence from the target server's `/tm diagnostics` or your host. For example, this command checks a server that can display the Player list and lacks an economy provider.

```sh
java -jar TitleManager.jar ./candidate --server-version=1.15.2 \
  --player-list=available --vault-economy=unavailable --json
```

- `--server-version` accepts a numeric Minecraft release such as `1.15.2` or `26.3`. It determines the RGB fallback warning. The same release can use different server adapters, so confirm capabilities separately.
- Set `--titles`, `--actionbar`, `--player-list`, `--sidebar`, `--vault-economy` and `--vault-groups` individually with `=available`, `=unavailable` or `=unknown`. Vault needs a registered economy provider for balances and a permission provider with group support for group names.
- Omitted evidence is unknown. A required feature known to be unavailable is an error. An unknown requirement stays on the runtime checklist. Warnings describe possible changes in appearance. Neither warnings nor outstanding checks change a successful exit code.

Use `--json` for one JSON object on standard output, including on failure. The integer `exitCode` matches the process status. The `assumptions` object records option names without the leading dashes and their string values, or is empty for invocation errors. The `errors`, `warnings` and `runtimeChecks` arrays contain the same diagnostic strings as readable output. Fix errors and rerun before relying on the checklist, since loading may have stopped early. Check live placeholder values, proxy responses and in-game appearance on the server. Review diagnostics for sensitive values before sharing them.

### Preview legacy text conversion

Back up your 3.x installation and work on a copy. Run `java -jar TitleManager.jar ./candidate --text-format=preview` to see the proposed YAML. Stop here to cancel. Review warnings by file and field, then use `--text-format=apply` to write the validated changes. Normal upgrades and validation leave formatting alone. See the [migration guide](docs/site/docs/configuration.mdx#convert-legacy-text) for shared animations and combined conversions.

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

- [Animation playground](https://titlemanager.tarkan.dev/animation-playground)
- [Configuration guide](https://titlemanager.tarkan.dev/configuration)
- [Built-in animation examples](https://titlemanager.tarkan.dev/built-in-animation-examples)

## Commands

| Command | Purpose |
| --- | --- |
| `/tm version` | Show the running TitleManager version and update status. |
| `/tm reload` | Reload configuration and animations. |
| `/tm diagnostics` | Inspect runtime modules, integrations, and safe-mode details. |
| `/tm animations` | List registered animation placeholders. |
| `/tm scripts` | Check legacy script support. |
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

Use `TitleManagerServices.get(plugin)` for optional integrations, or `TitleManagerServices.require(plugin)` when TitleManager is a hard dependency.

API references are generated with both JavaDoc and Dokka:

- [API overview](https://titlemanager.tarkan.dev/api-reference)
- [JavaDoc](https://titlemanager.tarkan.dev/javadoc)
- [Dokka Kotlin docs](https://titlemanager.tarkan.dev/dokka)

For migration details, see the [2.x to 3.0 migration guide](https://titlemanager.tarkan.dev/migration-2-to-3).

## Build locally

Use JDK 25 and Node.js 26 with npm. The Gradle wrapper downloads the project's Gradle version.

```bash
./gradlew check buildDocsSite :apps:bukkit-plugin:shadowJar prepareReleaseAssets
```

Useful outputs:

- Plugin jar: `apps/bukkit-plugin/build/libs/bukkit-plugin-<version>-all.jar`
- Documentation site: `docs/site/build/`
- Browser preview bundle: `docs/site/vite-dist/`
- HUD Designer skill ZIP and chat downloads: `build/release-assets/hud-designer/`
- Local public Maven repository bundle: `build/maven-repository/`

Run the [HUD Designer conversation evaluations](evals/hud-designer/README.md) separately when reviewing assistant behaviour. CI checks the files and release formats without model credentials.

## Contributing

Read the [performance requirements](docs/agents/performance.md) before designing a runtime change. The [PR workflow](docs/agents/performance.md#before-opening-a-pr) covers deterministic checks, CPU and memory comparisons, the 100-player Paper run and evidence for documentation-only changes.

## Preview the HUD locally

Run `./gradlew runViewer` to open a local HUD viewer. Join players, send
commands and inspect titles, actionbars, the player list and sidebars on
[32 matching server and client targets](apps/hud-simulation/MATRIX.md)
from 1.8 through 26.3. The [HUD simulation guide](apps/hud-simulation/README.md)
covers the Kotlin DSL, offline checks and reproducing a packet mismatch.

## Project layout

```text
apps/bukkit-plugin          Bukkit/Paper plugin
apps/hud-simulation         Local HUD scenarios and viewer launcher
apps/web-viewer             Local animation web viewer
modules/core                Shared animation parser and timeline engine
modules/bukkit/api          Public Bukkit API
modules/bukkit/defaults     Default config and animation resources
modules/bukkit/runtime-*    Runtime contracts and Bukkit API adapter
modules/hud-client          Shared JVM and browser HUD client
modules/hud-paper           Isolated Paper 1.20.4 packet writer
modules/hud-paper-json      Isolated Paper 1.20.2 packet writer
modules/nms                 Versioned NMS adapters for legacy gaps
docs/site                   Docusaurus documentation site
```

## Release channels

- `main` publishes `3.0.0-SNAPSHOT` artifacts when repository publishing is enabled.
- `vX.Y.Z-alpha.N` publishes an Alpha release.
- `vX.Y.Z-beta.N` publishes a Beta release.
- `vX.Y.Z` publishes a stable release.

Publishing is intentionally gated by repository configuration so the imported `main` branch can be validated before public deploys are switched on.

## License

TitleManager is licensed under the [Apache License, Version 2.0](LICENSE.md).

The documentation preview font is bundled from [IdreesInc/Minecraft-Font](https://github.com/IdreesInc/Minecraft-Font) under the SIL Open Font License 1.1.
