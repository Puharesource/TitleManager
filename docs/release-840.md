# TitleManager 3.0.0 pre-release review

[Phase 5](https://github.com/Puharesource/TitleManager/issues/840) used the [same packaged candidate](compatibility-885.md) for installs, upgrades and server checks. See the [release notes](../CHANGELOG.md#300-unreleased), [administrator guide](../website/src/pages/docs/migration.astro), [developer migration](../website/manual/migration-2-to-3.mdx) and [server matrix](compatibility-885.json). No stable tag, marketplace submission or change to a public download was made.

## Release index still needs deployment

On 2027-01-01 an anonymous GET of [releases.json](https://repo.tarkan.dev/releases.json) returned HTTP 404, including with the website Origin header. The candidate contains the [index publishing job](../.github/workflows/publish.yml). Before tagging, deploy the index of existing releases and confirm anonymous access, byte equality with a fresh generation and a matching Access-Control-Allow-Origin header. Repeat the browser and plugin checks against that response.

The local generator ran against all public GitHub Releases with a full checkout and snapshot tags. The website parsed all 49 entries (32 stable, one alpha, 16 snapshots). With 2.3.6 installed, the packaged update selector chose 2.3.6 for stable and beta and 3.0.0-alpha.1 for alpha and snapshot. No beta existed. The alpha ranks ahead of the same version’s snapshots. A fresh install has checking off and the stable track selected.

| Public download checked | SHA-256 |
| --- | --- |
| [2.3.6](https://github.com/Puharesource/TitleManager/releases/tag/2.3.6) | `ec4bc7c01dfdee686552c8ef6cc0c689945b2db5ba4f029aabbc28f422a851be` |
| [3.0.0-alpha.1](https://github.com/Puharesource/TitleManager/releases/tag/v3.0.0-alpha.1) | `c7ff7d870e3065855971aab17f4bd71ddf85206482e34065e4d718a385f40a18` |
| [snapshot-f1930c9](https://github.com/Puharesource/TitleManager/releases/tag/snapshot-f1930c9) | `01c8345233b9d94383a1c38e60d39c657338c5c7a132f45352b20ffe19ea828c` |

Both 3.x digests matched their public checksum assets. Generate the same input with `python3 -B .github/scripts/release_index.py`. The number of entries changes when releases are published.

## Packaged checks

- Repeated the [six-start rehearsal](install-upgrade-838.md) on Paper 1.21.11 build 133. The fresh installation, tagged 2.3.6 defaults, customised configuration, old scripts, imported preferences, restarts, invalid reload, recovery and failed-save checks passed.
- Checked all 29 [example directories](../skills/titlemanager-minecraft-config/examples/) on Java 11 with the packaged validation entry point for 1.21.11. Two expected warnings remain. The dispatch example preserves an extension without a provider. The player-status example shadows the built-in Health name. The schema ZIP passed its three package tests. The website checked 141 configuration fragments and prepared 24 Java and Kotlin examples for compilation.
- Staged the Maven and browser distributions and ran [consumer compatibility checks](contracts.md). Unchanged Java, Kotlin and TypeScript consumers passed with the additive fixture. The incompatible fixture and missing packages were detected. The embedded Arena example delivered and cleared the Title in six packets and 76 bytes with and without TitleManager installed.
- Compared 20 presentation frames on the JVM, macOS ARM64 and Chromium, and six Sidebar frames on JVM and Chromium. Checked the vendored HUD bundle, texture digests, captured packets, [simulated frames](../website/README.md#compare-simulated-hud-frames) for 1.21.5 and 1.21.11 and the shipped Showcase.

## Marketplace previews

Reviewed the [listing copy](marketplace/listing.md), [banner, icon and five animated captures](marketplace/media/) and the four gallery examples. Regenerated listing media matched the tracked files byte for byte. All 20 distinct website destinations in the listing and the four in the release notes resolved in the staged site. The preview uses the tested Spigot and Paper combinations in the description, with 39 Paper versions that passed standard startup for flat upload catalogs, subject to each destination’s availability.

Use the [local preview commands](plugin-publishing.md) to render the Markdown, HTML and BBCode descriptions, private preview page and mock Hangar, Modrinth, CurseForge and Voxel Shop payloads. The previews use version 3.0.0 with the snapshot JAR. Repeat with the actual release assets and live destination catalogs at publication. Keep the drafts private until release.
