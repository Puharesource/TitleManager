# Support installed and embedded Minecraft runtimes

Some developers need to deliver a HUD without asking administrators to install another plugin. Share Minecraft behaviour across the standalone plugin, integrations using the installed plugin and applications embedding their own runtime. Prefer the installed service for Bukkit plugins that need to coordinate access to the same player's HUD.

## What starts with each mode

Keep embedding focused on the display capabilities a host needs. For 3.0.0, use [Arena](../../scripts/contracts/embedded/README.md) to verify independent Title delivery and coexistence with the installed plugin. Embedding a display carries no promise of parity with the complete plugin.

The standalone plugin assembles the libraries through their public contracts. It handles startup, configuration loading, commands, permissions, integration discovery and diagnostics. Reusable libraries implement display behaviour, Countdown management and Announcement scheduling.

An integration with the installed plugin uses its service and compile-only API. The [3.0.0 configuration](0026-version-configuration-independently-of-releases.md) names two installed modes. Use `mode: standard` for normal operation. Use `mode: api-only` to disable automatic configured displays, scheduled Announcements and automatic Countdowns across the server. Preserve the behaviour of existing `usingConfig: false` installations. Both modes use the installed service.

In API-only mode, skip generating default HUD files and defer unused services. Keep commands, programmatic displays, animations and placeholders available. Load existing definitions that consumers need and honour player preferences from the first request, including the first optional Boss bar. Verify command and integration behaviour before changing when settings or services become available.

An embedding application selects the display features it needs. Configuration files, storage, commands, metrics, update checks and external integrations require explicit opt-in. Start background work only when required. For example, showing a Title must work without creating a database or copying default files.

## Installed integrations for 3.0.0

Discover PlaceholderAPI and Vault automatically. Keep direct Vault balance and primary group lookups so existing designs work without extra expansions. Check economy and group support independently. Use the same availability checks during validation, rendering and diagnostics. Only a live lookup can confirm an individual PlaceholderAPI expansion works.

Keep BungeeCord opt-in and limited to server names and player counts. Distinguish a missing proxy reply from a confirmed count of zero. Clear cached state on disable and report whether the proxy has responded. Leave [network Player lists](https://github.com/Puharesource/TitleManager/issues/617) and [cross-server delivery](https://github.com/Puharesource/TitleManager/issues/630) for later releases.

Automate [integration verification](https://github.com/Puharesource/TitleManager/issues/839) with controlled providers and packaged-plugin checks. Cover missing and working expansions, fallbacks, each combination of Vault services, delayed or absent proxy replies, disabling integrations on reload and disabled or unavailable metrics. Keep these checks in the existing test infrastructure.

## Release tracks

Keep update notifications opt-in. The selected track determines which newer releases qualify, independently of the installed build. A development build can discover a newer stable release.

| `general.updateTrack` | Eligible releases |
| --- | --- |
| `stable` (default) | Stable |
| `beta` | Stable, beta |
| `alpha` | Stable, beta, alpha |
| `snapshot` | Stable, beta, alpha, snapshot |

Read the [shared release index](0013-build-the-website-from-versioned-astro-content.md#release-index) asynchronously with bounded timeouts. Use the build sequence to order snapshots. Commit hashes identify revisions but cannot establish their age. Disabling checks must clear cached notifications and prevent late replies from restoring them.

## Feature adoption

Keep bStats in the installed plugin. Respect the shared opt-out, report its status accurately and document the metrics. Derive custom metrics while loading the accepted configuration, including on reload. Avoid scanning designs or tracking player activity during reporting.

- Preserve the existing flags for automatic configured displays, Player list, Sidebar, Announcements and BungeeCord.
- Report whether Welcomes, the background Actionbar and Boss bars are enabled and whether Countdowns and custom animations are configured.
- Report the text format and whether the configuration contains legacy settings, PlaceholderAPI requests or Vault placeholders.

Limit these custom metrics to categories and booleans. Exclude configuration text, identifiers, animation names, player identities and plugin lists. An enabled feature does not establish how often players see it. Disabling automatic displays does not establish API usage.

## Construction and isolation

Use explicit construction and constructor injection in the reusable engine and Minecraft libraries. Keep Koin and other dependency injection frameworks private to applications. Two runtimes in one process must be able to start and stop independently without touching global dependency injection state.

Each runtime coordinates its own requests. Independent runtimes cannot observe all writes to the same HUD. Even with isolated classes and resources, an embedded runtime clearing a timed Actionbar can overwrite another runtime's newer message. Use a shared runtime when that distinction matters.
