# Version configuration independently of releases

Give configuration documents an explicit `schemaVersion` for incompatible changes in interpretation. Additive settings can ship without changing that number. Keep release-specific editor schemas so authors can still discover the settings available in their particular build.

Versionless files retain their established interpretation. Keep the legacy `configVersion` metadata distinct from the format version. Preserve [Sidebar ordering](0010-preserve-sidebar-order-when-introducing-structured-rows.md), [duration clocks](0011-preserve-the-clock-of-shared-durations.md) and [text formatting](0012-use-minimessage-for-rich-text.md) when reading existing designs.

## Discoverable defaults for 3.0.0

On a fresh installation in [standard mode](0022-support-installed-and-embedded-minecraft-runtimes.md), generate the full set of examples so administrators can discover features without consulting a manual. This is the target layout for 3.0.0.

| Purpose | Files under `plugins/TitleManager/` |
| --- | --- |
| Global settings | `config.yml` |
| Visible by default | `welcome.yml`, `player-list.yml`, `sidebar.yml` |
| Disabled examples | `actionbar.yml`, `boss-bars.yml`, `announcements.yml`, `countdowns.yml` |
| Reusable content | `placeholders.yml`, `gradients.yml`, `styles.yml`, `icons.yml` |
| Example animations | `animations/left-to-right.txt`, `animations/right-to-left.txt` |
| [Saved player and server state](0030-consolidate-installed-plugin-state-in-sqlite.md) | `data/titlemanager.sqlite` |

Make the visible HUD a single [Showcase design](0029-use-the-website-for-hud-previews-and-automate-verification.md). Animate the Welcome Title with a personalised subtitle. Show an animated gradient, online count and time in the Player list. Use a subtle shine on the Sidebar with aligned rows. Use simple references in the existing animation syntax and short comments where needed. Generate guidance for the website, editor schemas and HUD Designer from shared definitions wherever possible.

Use `%{safe-online}` for counts in the default Player list and Sidebar so a hidden player does not change the count for a viewer who cannot see them. Preserve `%{online}` as the full local count in existing and custom designs. Test two viewers with different visibility and measure the cost of the per-viewer checks in the shipped workload.

## Global settings

Put `schemaVersion: 1` and `mode: standard` at the top level of the new `config.yml`. Keep [update notifications](0022-support-installed-and-embedded-minecraft-runtimes.md#release-tracks) optional. Preserve existing choices about enabling checks when migrating.

```yaml
general:
  debug: false
  checkForUpdates: false
  updateTrack: stable
```

Group `textFormat` (default `minimessage`), `locale` (default `en-US`), `dateFormat` and `numberFormat` under `formatting`. Put `bungeeCord` under `integrations` and leave it off by default. Keep aliases, named formats and refresh settings in `placeholders.yml`.

Omit the unused `databaseConnectionString` and unsupported `combatLogX` settings from new files. Stop generating `integrations.yml` solely for the latter. CombatLogX has no working hook. Remove its soft dependency, runtime setting and integration status. Recognise retired settings in old files only to warn during migration. Keep checking for conflicting legacy filenames.

## Authoring conventions

Use MiniMessage, structured Sidebar `rows`, unified Welcomes and named Announcement messages and schedules in new examples, templates and HUD Designer output. Follow the [shared duration rules](0011-preserve-the-clock-of-shared-durations.md). Keep historical forms readable and document them in the migration guide. Conversions that change behaviour require an explicit choice.

| Existing file | New default |
| --- | --- |
| `scoreboard.yml` | `sidebar.yml` |
| `announcer.yml` | `announcements.yml` |
| `placeholder.yml` | `placeholders.yml` with global formatting in `config.yml` |

A filename change alone must leave the design's behaviour intact.

## World overrides and automatic displays

In modern configurations, inherit omitted settings from the main design. A Player list override that changes the header keeps the main footer and refresh interval. Define example worlds explicitly in the shipped files. Omitting `worlds` must never turn on a disabled display in the Nether. Preserve the existing replacement and implicit world rules when reading older files. Make inherited or implicit values explicit during conversion wherever omitting them would change the result.

Use the feature-level `enabled` switch for automatic behaviour. It controls greetings, automatic Player lists and Sidebars, the Background Actionbar, automatic persistent Boss bars and scheduled Announcements. Keep named definitions available for commands and API requests, subject to permissions and capabilities. The switch does not start or stop another [display owner's session](0023-scope-resources-to-their-owners.md). Require explicit migration before changing the meaning of an existing switch.

Keep Welcomes, Announcements and Countdowns separate. A Welcome records choices for a player and context. An Announcement schedule records its own choices. A Countdown tracks time and can trigger a named Announcement at a Milestone. Share message definitions, selection rules, formatting and delivery where the behaviour agrees. Show the difference between a visual `${countdown:10}` and the managed timer read by `%{countdown:event}` in website examples and HUD Designer guidance.

## External placeholders

Use `%{papi:luckperms_prefix}` in examples, website content, HUD Designer guidance and validation messages. Prefer short built-ins such as `%{balance}` where they provide the intended value. Accept legacy `%luckperms_prefix%` requests throughout 3.x, including in animations and aliases. Offer conversion during explicit migration, avoid per-render warnings and reconsider removal for 4.0.0.

Use the provider request before transformations as the refresh key in `placeholders.yml`.

```yaml
refreshIntervals:
  '%{papi:luckperms_prefix}': 5s
  '%{balance}': 2s
  '%{group}': 10s
```

Keep reading `refreshIntervalsMilliseconds` with its original units. Apply the [same refresh policy](0007-avoid-unnecessary-hud-work-before-adding-parallelism.md) to equivalent requests in either spelling. Share a lookup when the player, provider request and freshness requirements agree. Format each use independently.

Only authored expressions can request further lookups. Preserve composition through aliases and transformations. Treat player names and provider results as data even when they resemble expressions. Document the change for API consumers whose Player list previously expanded a second request from a nickname.

## Resolve filenames before creating files

The plugin, validator and editor tooling use the same rules. Inspect all sources before writing anything. The name `config.yml` alone cannot distinguish the global settings from a 2.x migration source.

- Require `schemaVersion: 1` for the new global file. Reject unsupported versions. Leave versionless `config.yml` on the 2.x migration path. Other files retain their existing version rules.
- Load existing 3.x `advanced.yml` and `placeholder.yml` in place. If modern and legacy files supply conflicting settings, report a Diagnostic naming the files and settings and leave the directory untouched.
- A preserved 2.x source can coexist with migrated files. Check the actual targets before filling missing defaults. A backup alone does not establish that migration completed.

For alternate filenames, including `hooks.yml` and `integrations.yml`, apply these rules.

| Files containing settings | Result |
| --- | --- |
| Existing name only | Load it in place. Leave the new name absent. |
| New name only | Load it in place. |
| Both names | Fail validation with a Diagnostic naming both files. Leave both intact. |
| Neither name | Apply any applicable legacy migration, then supply the appropriate default if still missing. |

For example, `enabled: false` in `scoreboard.yml` counts as an existing setting. Creating a fresh `sidebar.yml` first could turn the Sidebar back on. Read-only validation supplies defaults without changing the source directory.

## Migration

Ordinary loading leaves user-authored files untouched. Create missing defaults only when appropriate. Keep the documented automatic 2.x migration path that preserves the original files. For explicit changes, preview the conversion and back up affected files before applying it. Preserve comments and formatting wherever possible.

After backing up 2.x inputs, migrate directly to modern files where equivalent. Preserve legacy text formatting, timing and [2.3.6 Sidebar order](0010-preserve-sidebar-order-when-introducing-structured-rows.md). Use unified Welcomes and named Announcements when they reproduce the original behaviour. Protect the original global source before replacing its filename with a versioned document. Report unsupported and ignored content, including customised 2.x command responses in `messages`. Retire that section and keep command localisation separate. Explain [permission changes](0031-keep-command-shortcuts-compatible-with-grouped-commands.md) in the upgrade guide.

Leave legacy `scripts/` files untouched and never execute them. Warn about their presence during migration without entering safe mode solely because the directory contains files. Identify unresolved expressions in affected configurations and reject them with actionable Diagnostics. Apply the same rules in offline validation.

Validate a candidate before replacing the running configuration. A validation failure leaves the previous working configuration active. Follow the [ownership rules](0023-scope-resources-to-their-owners.md) for programmatic resources during a successful reload.
