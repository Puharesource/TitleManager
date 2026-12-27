# Version configuration independently of releases

Give configuration documents an explicit `schemaVersion` for incompatible changes in interpretation. Additive settings can ship without changing that number. Keep release-specific editor schemas so authors can still discover the settings available in their particular build.

Versionless files retain their established interpretation. Keep the legacy `configVersion` metadata distinct from the format version. Preserve [Sidebar ordering](0010-preserve-sidebar-order-when-introducing-structured-rows.md), [duration clocks](0011-preserve-the-clock-of-shared-durations.md) and [text formatting](0012-use-minimessage-for-rich-text.md) when reading existing designs.

## Names for fresh 3.0.0 installations

Align filenames, property names, duration syntax and terminology across defaults, APIs, documentation and tooling. Use the same names in generated schemas and migration previews.

| Existing file | New default |
| --- | --- |
| `scoreboard.yml` | `sidebar.yml` |
| `announcer.yml` | `announcements.yml` |
| `hooks.yml` | `integrations.yml` |

Keep `welcome.yml`, `player-list.yml`, `actionbar.yml`, `boss-bars.yml` and `countdowns.yml`. A filename change alone must leave the design's behaviour intact.

## Resolve filenames before creating files

The plugin, validator, Viewer and editor tooling use the same rules. Identify both names before deciding whether the installation is fresh, migrating legacy data or supplying missing defaults.

| Files containing settings | Result |
| --- | --- |
| Existing name only | Load it in place. Leave the new name absent. |
| New name only | Load it in place. |
| Both names | Fail validation with a Diagnostic naming both files. Leave both intact. |
| Neither name | Apply any applicable legacy migration, then supply the appropriate default if still missing. |

For example, `enabled: false` in `scoreboard.yml` counts as an existing setting. Creating a fresh `sidebar.yml` first could turn the Sidebar back on. Read-only validation supplies defaults without changing the source directory.

## Migration

Ordinary loading leaves user-authored files untouched. Create missing defaults only when appropriate. Keep the documented automatic 2.x migration path that preserves the original files. For explicit changes, preview the conversion and back up affected files before applying it. Preserve comments and formatting wherever possible.

Validate a candidate before replacing the running configuration. A validation failure leaves the previous working configuration active. Follow the [ownership rules](0023-scope-resources-to-their-owners.md) for programmatic resources during a successful reload.
