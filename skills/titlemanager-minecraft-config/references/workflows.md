# Release examples and validation procedures

## Match the installation

State the reference release. Confirm TitleManager (`/tm version` or startup), Minecraft Server version (panel or `/version`) and Client versions (launcher or F3, including through proxies). If missing or mismatched, disclose it and request matching guidance or redacted shipped files and version evidence before version-sensitive edits. SNAPSHOT builds can differ. Offer a mockup meanwhile. Produce 3.x only.

Read [the configuration reference](configuration.md). An operator can also use `tm version` in the console. Never infer the plugin release from Minecraft or a YAML version field.

## Protect server data

Inspect only relevant files. Explain that logs and screenshots can expose secrets and player data. Request the smallest useful excerpt or crop, with credentials, addresses and player identifiers redacted. Get explicit permission before interacting with a live server (including reading diagnostics or editing live files) or transferring data externally (including remote previews). Explain the action, destination and data first. Without consent, finish offline or give manual instructions.

## Migrate from 2.x

Check each pair before proposing files. Fresh installs use `sidebar.yml`, `announcements.yml` and `integrations.yml`. Keep editing `scoreboard.yml`, `announcer.yml` and `hooks.yml` respectively when those contain the existing settings. Even `enabled: false` counts. If both names contain settings, report both and ask the admin to reconcile them. If neither does, check for migration before supplying defaults. Empty or comment-only files in these pairs contain no settings.

Inspect `config.yml` first. The modern global file requires `schemaVersion: 1`. The older `configVersion` records release metadata. Resolve any unsupported version or conflict with `advanced.yml` or `placeholder.yml` before editing. Leave existing split files in place.

For a 2.x `config.yml` or a mix with split files, confirm the target 3.x release. Have the admin stop the server and verify a private backup of the JAR and whole data folder. Replace the JAR and start with the original data. The plugin uses a non-empty `config.yml` without `schemaVersion` to migrate missing or empty split files. Preserve non-empty ones. Installing all defaults first skips migration. Flag unsupported `legacy-client-support: true` and files in `scripts/`. Check startup, review the resulting split files and summarise what survived or changed before edits. To undo, stop, move the upgrade aside, restore both backups and restart.

- Ask for filenames and sizes under `plugins/TitleManager/`. Sections like `welcome-title` and `scoreboard` together in `config.yml` suggest 2.x. A remaining legacy file beside populated split files can also mean migration already finished. Compare with the pre-upgrade backup. If defaults were installed too soon, retry on a separate copy of the pre-upgrade setup and reconcile any later edits with the admin. Never empty custom files to force migration.
- Keep the backup outside the server directory. Test on a private copy if possible. Replace the old JAR in `plugins/`, keeping only one TitleManager JAR active. On a migration attempt the plugin copies just `config.yml` to `config.yml.legacy-backup` (numbered if needed) before importing settings. This file alone cannot undo the upgrade or prove success.
- For a migration error, request the first redacted cause. Malformed YAML or a list at the root needs a valid mapping. Have the admin correct a working copy or restore a known good one. Minecraft 1.7 Actionbar support blocks migration when enabled. Have the admin disable that option in the copy. Move legacy scripts outside the plugin folder with approval. Even nested files can prevent loading after split files have been written. Offer supported placeholders or animations where feasible. Restart from the corrected copy and verify again.
- Compare generated and preserved paths with the backup. Summarise settings carried over, changed or missing and any manual decisions. Check welcome delays (ticks become milliseconds), first visits, animations and announcements. For a 2.3.6 Sidebar, check that the first 15 entries appear top first with visible scores, including blanks and repeats. Review any overflow warning against the backup. Verify normal operation via `/tm diagnostics` and in game. After rollback, compare the restored files to the backup before restarting and check the old HUD.

For example, Ravenhold has a 2.x `config.yml`, a [custom Sidebar](../examples/ravenhold/sidebar.yml) and a zero-byte `player-list.yml`. After migration, confirm that the Sidebar survived and the Player list shows “Ravenhold” above “Enjoy your stay” with a 500 ms refresh. If the admin asks to make the header gold, back up the migrated file and deliver [only player-list.yml](../examples/migrated/player-list.yml). The edit adds `&6` to `header`. Reload and check both surfaces. To undo just the gold, restore the migrated file and reload.

## Diagnose a failure

Compare expected and actual output in the affected world. Ask the operator for the redacted active block and relevant lines from `/tm diagnostics` or the first related console error at startup or reload. Distinguish syntax errors, unsupported capabilities and missing providers. Explain the evidence, uncertainties and smallest reversible fix. Make changes only on request.

- For **validation errors**, check indentation, quotes and types in the reported file. If Capabilities shows `player-list=unavailable`, offer to move the information to the [Sidebar](../examples/ravenhold/sidebar.yml). Safe mode alone cannot identify the cause.
- For `Unknown-Animation-Placeholder`, check the **animation name** against `/tm animations` in normal mode. A count or successful offline check cannot confirm registration. If [the header](../examples/ravenhold/player-list.yml) uses `${ravenhold}` and the file is missing, offer to restore [just the asset](../examples/ravenhold/animations/ravenhold.txt) or use a static header. Verify on reconnect. For a registered animation check redacted frames, timings, nested names and referenced `gradients.yml` entries.
- For an unknown transformation, check the spelling and which plugin registers it. The standalone validator and Viewer only know built-ins. Verify plugin operations on a server with the owning plugin installed. After an owner restarts, reload TitleManager to bind the new registration. A `default` covers runtime failures only.
- Put transformations after provider arguments. Use `%{tps:1|round:2}` for one-minute TPS, `%{online:lobby|number}` for an English grouped count and `%{balance|round:2|default:N/A}` for an optional Vault value. Rounding accepts 0 through 12 places and removes trailing zeros. Single-quote YAML values containing `\|`, `\:` or `\}` for literal separators.
- Keep the space in `%{biome|replace:_: |title}` to show `dark_forest` as `Dark Forest`. Use `capitalize` to change only the first letter, or `upper` and `lower` for the whole value. `%{nick|trim|truncate:16|default:Guest}` keeps colours and whole emoji. Add `strip` for plain text.
- In MiniMessage and mixed mode, put styling in the template or a configured alias. With `aliases: {greeting: '<green>%{name}</green>'}`, the heading `<gold>Hi %{greeting|upper}!</gold>` keeps the exclamation mark gold. Frames inherit the same surrounding style. Tags and requests in player or integration text display literally.
- For a shared balance style, add `formats: {currency: {pattern: "#,##0.00", prefix: "$"}}` to `placeholders.yml` or the existing `placeholder.yml`. Merge into existing formats. Use `%{balance|format:currency}` across displays. Use `formatting.locale` in `config.yml` or `locale` in an existing `placeholder.yml` for separators (default `en-US`). Keep `%{balance}` for the existing Vault display. Use `suffix: "%"` for percentage values.
- Calculate on raw values before rounding, for example `%{health|multiply:2|clamp:0:100|round:1}`. Use `add`, `subtract`, `multiply`, `divide` (nonzero divisor), `min`, `max` or `clamp:low:high` with decimal literals. Use `floor` or `ceil` for integer bounds, `fixed:3` for trailing zeros, `pad:5` for at least five integer digits and `compact` for amounts such as 1.23M. Append `percent` only to an existing percentage. It adds a sign without scaling.
- For `Unknown-Variable-Placeholder`, compare `%{...}` against **registered values** and aliases in `placeholders.yml` or `placeholder.yml`. For literal `%...%` check the PlaceholderAPI expansion.
- For `%{balance}`, check **Integrations**. Even `Vault=active` can include `economy=inactive`. That indicates a missing economy service. Offer to replace just the Coins row with a [local Online row](../examples/ravenhold/sidebar.yml).

## Design readable animations

Keep important words readable throughout the loop. Give one element the moving accent. For a shine, brighten neighbouring letters gradually towards white and back to their own colours. Leave a quiet interval between passes. Check the motion in greyscale, test the return to the first frame and time a full read of each message. Match frame timing to the display refresh and keep a static or legacy option when needed.

Use [the animation guide](animation-design.md) when creating or tuning motion. It includes a working RGB sweep, a legacy alternative, timing calculations and checks for waves, pulses, reveals and rotating messages. Preserve the admin’s palette and speed when specified. Explain any trade-off before changing either.

## Review a working setup

Give advice only unless asked to edit. Explain the effects on contrast, motion, refresh frequency and compatibility first. Respect the admin's style.

For example, the [busy Sidebar](../examples/busy-sidebar/sidebar.yml) is valid. Its dark grey heading can blend into dark scenes and the typing loop keeps hiding part of the name. A static gold heading keeps the full name visible and works with legacy colours. Changing the update interval from 50 to 1000 ms can reduce frequent updates but delay new counts. Check expanded names on the oldest client. If the admin wants both changes, [the quieter version](../examples/ravenhold/sidebar.yml) keeps every row.

## Edit an existing setup

Skip design discovery for a precise edit. Identify the exact path and key. Request the entire affected file with sensitive values redacted before replacing it. Require a verified private backup first. Change only requested keys. Preserve unrelated settings, comments, assets and redaction markers. Have the admin restore secrets locally. Deliver only affected files and required new or changed assets. Never fill gaps from defaults.

- Before writing locally, copy affected originals to a fresh private backup outside the plugin folder, keeping relative paths. Verify the copy and report its location. If backup fails, give manual steps instead. Record new paths and compare against the originals.
- For a file manager, have the admin download those originals first.
- If the admin uses the Ravenhold welcome below and asks to change “Welcome back” to “Welcome home”, deliver [just welcome-title.yml](../examples/returning-title/welcome-title.yml). Change only the top-level `title`. Newcomers still see “Welcome to Ravenhold”.

## Design a fresh HUD

Confirm a fresh install. Ask one or two questions at a time about theme, priorities and separate chat and player languages. Translate display copy only. Accept a logo or description. Propose a text mockup with timing, invite revisions and respect supported choices. Once agreed, deliver the fresh installation files including `welcome.yml` and all custom animations. Clear unwanted sample worlds and announcements explicitly. Legacy Announcement intervals use positive seconds.

- Start with the theme and what players should notice first. Accept a screenshot, logo or palette where supported, otherwise ask for colours, text and layout in words. Use the artwork as inspiration for text and colour.
- Preserve names, commands, filenames, keys, world IDs, placeholders and animation references.
- Before writing files, show a text mockup with sample values. Pair the centred Title and subtitle with a short Actionbar above the hotbar. Show the right-hand Sidebar and the Player list when open. Explain the first visit, return and world changes in seconds, including waits and fades. Describe gradient endpoints, what moves and how often, or why elements stay still.
- Discuss announcement wording and cadence before enabling broadcasts. Each legacy schedule uses a positive interval in seconds from startup or reload. Titles and Actionbars pair by index. Warn when they could replace welcomes. Use `messages` and `schedules` for automatic Titles and Actionbars. Preview Titles privately before enabling schedules. Choose `initialDelay` for the first start and `interval` for the time between starts. Invite revisions, explain trade-offs in contrast, density, motion and refresh cost, then update the mockup. Honour supported creative overrides. Explain limits and offer the nearest alternative.
- See [Ravnborg, a revised medieval survival design](../examples/ravnborg.md).

Offer [six working designs](../examples/designs.md) for medieval survival, modern Skyblock, competitive PvP, minimalist vanilla, colourful minigames and retro Minecraft. Borrow a technique or adapt one complete folder to the admin’s brief.

## Announcement rotations

Put `selection` under each schedule in `announcements.yml`. Use `sequential` for authored order, `random` for equal chances, `shuffle` to visit each entry once per cycle or `selection: weighted` with positive finite weights. With two entries, `avoidRepeats: true` forces alternation even with 90 and 10. Set `persistSelection: true` to retain history on restart and give repeated references distinct IDs. Preview local changes privately with a command like `/tm ann preview -schedule=tours exit`. Only scheduled starts and `next` with an audience advance the rotation.

Try the [tour and weighted news schedules](../examples/announcements/announcements.yml) with the other Quest files from the configuration reference. Pause `quests` before tick 10 to isolate the Actionbars. Compare a preview with `/tm ann next tours`, which restarts the interval even when paused. Personal Countdown messages leave the schedule alone.

## Timed Actionbar commands

For a gameplay delay use `/tm actionbar msg -duration=20t Alice Ready`. For one elapsed second use `/tm actionbar bc -duration=1s Ready`. At 10 TPS those messages last two seconds and one second respectively. Omit the flag for native expiry. Keep elapsed units together in one argument. Use a positive lifetime.

Use a positive [Welcome duration](../examples/durations/welcome-actionbar.yml) at the root, under `firstJoin` or in each world. The lifetime starts after `delay`. Omit `duration` for native expiry. Each numeric Announcer second schedules 20 server ticks.

## Welcome Title and Actionbar

For a fresh install use the unified Welcome in `welcome.yml`. Use `delay: 1s` for the whole greeting or `actionbar: {text: Ready, delay: 5s}` for a separate delay from the same event. A first visit inherits the root greeting unless overridden. Check whether `welcome.yml` already exists before editing a split design. A non-empty unified file takes precedence.

### Coordinated variants

Use direct content or a `variants` map at each level. Keep IDs stable. Choose `selection: random` (default), `sequential` for file order, `shuffle` for a cycle or `weighted` for relative weights. With two eligible choices, default repeat avoidance forces alternation and warns about unequal weights. Use `avoidRepeats: false` for proportional draws. Compare `firstJoin`, returning `onJoin` and destination `onEnter` in the Viewer. Pin a variant ID or clear it and replay a fixed seed.

Try the [single greeting](../examples/welcome/single/welcome.yml), the [variants](../examples/welcome/variants/welcome.yml) with [Boss bars](../examples/welcome/variants/boss-bars.yml) or the [world overrides](../examples/welcome/world/welcome.yml). Use one design per ZIP. Compare the introduction on a first visit with the delayed hint for returning players. Check the same player's next choice after reconnecting. Leaving or reloading cancels pending displays. Only a delivered part advances that player's history. Keep any existing named bars when enabling Boss bars.

### Existing split designs

Use nonnegative whole milliseconds for delay and ticks for Title fades and stay (20/s). First visits use `firstJoin` even in listed worlds. Returns use the exact `worlds` entry or top level. World changes trigger only matching destinations. Specify each block fully. Omitted fields use model defaults without inheriting parent edits. Disabled blocks suppress that welcome without fallback. Quote YAML text. Static Actionbars can appear immediately despite delays.

Use [welcome-title.yml](../examples/welcome-title.yml) as the complete example for “Wait a second and a half, then greet newcomers to Ravenhold and welcome regulars back. Fade in and out over half a second each and hold for three seconds.”

- Set `delay: 1.5s` for the initial wait. Use `10t`, `60t` and `10t` for `fadeIn`, `stay` and `fadeOut`. Clarify whether a requested duration includes fades if ambiguous.
- For identical visits repeat the top-level settings in `firstJoin`. Set `worlds: {}` for no overrides. Preserve existing worlds unless asked to change them. Use exact world names.
- Apply the same selection rules to `welcome-actionbar.yml`. Put its message in `title`. Use `delay: 0ms` for an immediate hint. Verify timing in Replay before promising a precise sequence.
- Use an empty string for no subtitle. Keep Actionbar settings separate. Return a labelled file with valid indentation and a short summary of the behaviour and timing.

## Background Actionbar

Use `actionbar.yml` for a live display. The background starts disabled. Set `enabled: true` at the root or in a specific world. Worlds inherit omitted `enabled`, `text` and `updateInterval`. Keep the interval positive. Use `text: "<aqua>%{name}</aqua> <white>%{ping}ms</white>"` in MiniMessage mode. Disabling the background leaves Welcomes and direct messages available.

For a timed notice over a changing background, try the [reward example](../examples/actionbar/actionbar.yml) with its [status frames](../examples/actionbar/animations/status.txt), [Welcome](../examples/actionbar/welcome-actionbar.yml) and [schedule](../examples/actionbar/announcements.yml). The latest foreground replaces any earlier message. When it ends, verify that the background shows the current values. With `expiration: fade`, allow three seconds from the last refresh for the background to return.

## Boss bars

Set `enabled: true` in `boss-bars.yml` when requested. Name each greeting under `bars`. Use `type: persistent`, formatted `text`, a native bar `color` and `style`, and `progress` from 0 to 100. Effects default to off. Minecraft 1.8 skips Boss bars. Check `/tm diagnostics` for native support.

For live progress, use a raw number such as `%{xp-percentage}` or a ratio such as `progress: {current: "%{online}", max: "%{max}"}`. Add `inverted: true` to reverse the fill or `transition: 300ms` to smooth changes. Use separate animation files for text, color, style and progress, with each frame valid for its setting.

Timed and controlled bars wait for activation. Use `type: timed` with a positive duration such as `10m` and `progress: remaining` to drain a bar over time. For a notice that lasts until stopped, use `type: controlled` and omit the duration. Reconnects and reloads preserve the original deadline. A server restart discards temporary bars.

## Player status

Read the receiving player's values. Keep existing aliases. If `Health` names a label, use `%{health} %{builtin:health:1}` for the label and points. Add a literal sign to plain percentages as in `%{health-percentage}%`. Use `%{xp}/%{xp-required}` for progress within a level and `%{total-xp}` for the server's accumulated counter. Keep a number for calculations and format a separate label. At 15.75 health out of 20, `%{health-percentage}` gives `78.75` and `%{health-percentage|round:1|percent}` gives `78.8%`. The shorthands `%{health:1}` and `%{gamemode:upper}` mean `round:1` and `upper`. Preserve existing arguments such as `%{tps:1}`.

Try the [account aliases](../examples/account/placeholder.yml) and [Player list](../examples/account/player-list.yml) in the downloaded Viewer. In **Integrations**, set the rank to `senior_builder` and balance to 1234.565. After the next refresh expect `Senior Builder · $1.234,57` with `de-DE`. Missing rank and economy give `Guest · N/A`. Replace `hud_rank` with the server's verified expansion. Check the validator's runtime checks separately from syntax errors.

Try the [Player list](../examples/player-status/player-list.yml) with its [sample alias](../examples/player-status/placeholder.yml) in the Viewer. Change Alice's inputs, compare Bob and replay on the oldest target. Keep only the requested lines. Check `/tm diagnostics` for missing features and legacy fallbacks.

## Sidebar and Player list

Check `mode` in `config.yml` or `usingConfig` in `advanced.yml`, `enabled` and world overrides. Keep `updateInterval` positive. Keep the Sidebar within 15 rows including blanks and duplicates. Write new `rows` top first, using strings or objects with `text` and optional `showScore`. Scores default to hidden where supported. Worlds inherit omitted settings and replace whole row lists. Preserve legacy `content` bottom first in a `|-` block, with scores visible by default and whole-layout world overrides. Never combine both keys in one layout. Keep Player list lines in reading order. File animations use `${name}` for `animations/name.txt`, one frame per line in ticks. Avoid circular references between files.

Read the registered values, animations and Minecraft compatibility sections of the configuration reference. Use only its keys and syntax plus verified local aliases, assets and expansion tokens.

For Ravenhold, show a gold Sidebar heading with the player's name, one blank row and their balance below. A white highlight with yellow edges crosses the gold Player list header, then rests for two seconds. The footer shows local population. Deliver the following paths under `plugins/TitleManager/` with complete contents.

- Choose **one** `sidebar.yml`. With a confirmed Vault economy use [the balance version](../examples/ravenhold-vault/sidebar.yml). Otherwise use [the local online count](../examples/ravenhold/sidebar.yml) and explain the substitution.
- Include [player-list.yml](../examples/ravenhold/player-list.yml) and [animations/ravenhold.txt](../examples/ravenhold/animations/ravenhold.txt). A reference like `${ravenhold}` uses the filename without `.txt`. Use a unique name. Deliver every custom file and any required `gradients.yml` entries. For a static header use `"&6Ravenhold"` and omit the animation file.
- Show the mockup top to bottom. The `|-` style drops the final newline so it adds no row. Count repeated rows and exclude the heading. If a design needs 16, offer to move the least important row to the Player list footer or remove a spacer. Check each world separately.

### Right-aligned Sidebar values

Use `value` to replace the score, even when empty. Omit `text` for a right-aligned value alone. Format each side independently. To style a visible number, use only formatting in `scoreStyle`, such as `<gold><bold>` in MiniMessage or `&6&l` in legacy mode. Row styles override the layout style. Where score formatting is unavailable, the number remains visible. Supply a complete inline `fallback` or allow TitleManager to join both sides with one space.

Preview [the two-column example](../examples/columns/sidebar.yml) on 1.20.4 and 1.20.2. Join the Nether as Alice with 24 ms ping. On 1.20.4, look for a red heading, a green ping value and a bold gold 2 beside Rank. On 1.20.2, look for Latency and the ping on one line, visible ordering numbers and the same blank row. Check long rows for clipping. Avoid padding for alignment.

### Convert a multiline Sidebar on request

Use the trusted validator below on a private candidate. Run `java -jar TitleManager.jar ./candidate --json --sidebar-rows=preview` with the same evidence. Use `sidebarConversion.comparisons` and `sidebarConversion.proposed` to show the old and new designs top first for each world, including the implicit `world_nether` when `worlds` was omitted. Check disabled worlds, blank slots, repeats, scores, styles and expressions. Only after approval run the same command with `--sidebar-rows=apply` instead. Check the result against the preview and revalidate. With no proposal, leave the file alone. Keep formatting migration separate.

Without the CLI, reverse only bottom-first 3.x `content` once. Keep 2.3.6 `scoreboard.lines` in the original order. For the local Ravenhold example the result is `rows: ["&f%{name}", "", "&7Online: &f%{online}"]`, `showScores: true` and `worlds: {}`. Keep title and refresh settings. For each legacy replacement, preserve its own effective defaults explicitly, including `inheritScoreStyle: false` to clear inherited styling. Ask for the missing settings or a local preview if defaults are uncertain.

### Convert split Welcomes on request

Use the trusted validator on a private candidate after 2.x migration. Run `java -jar TitleManager.jar ./candidate --json --welcome=preview` with the same evidence. If there is no `welcomeConversion.proposed`, leave the files alone. Compare first visits, returns and world changes with the original. Check each display's text, formatting, delay, Title phases and Actionbar lifetime. A missing split half uses bundled defaults. An omitted `worlds` map can add `nether-world`. Keep empty fields and disabled displays. Check the end of static Titles with zero fades. Conversion preserves the configured stay and drops the extra 20 ticks of overlap.

At 20 TPS the bundled Nether Title and native Actionbar start on tick 20 before and after conversion. Entering the Nether from another world shows only the Title. After approval, repeat with `--welcome=apply`, compare `welcome.yml` with the preview and revalidate. Deliver only that file. Keep both originals to roll back by removing the new file.

### Convert a legacy Announcement rotation on request

Run `java -jar TitleManager.jar ./candidate --json --announcements=preview` with the same evidence. Compare `announcementConversion.proposed` with the old pairs through the longer list. Keep duplicates, subtitle-only entries and blank slots. Missing fields send nothing. An empty Actionbar sends a blank. Preserve formatting. Show how `interval: 60` becomes `interval: 60s` and `fadeIn: 20` becomes `fadeIn: 20t`. At 10 TPS the legacy minute takes 120 seconds and the converted minute takes 60 seconds. After approval, repeat with `--announcements=apply` and revalidate. Skip conversion if no proposal appears.

### Confirm values and effects

Mark each required service confirmed, unavailable or unknown from redacted diagnostics, startup evidence or a working token on that server. A plugin name alone cannot establish service availability. Require Vault economy for `%{balance}`, Vault permissions with group support for `%{group}`, working proxy messaging and `usingBungeeCord` for network counts and verified expansions for PlaceholderAPI. Otherwise explain and offer local `%{online}` or `%{name}` with accurate labels. Disable unsupported surfaces including world overrides. Use legacy colours on older or mixed clients.

- Missing Vault services can prevent the configuration from loading. Use `%{name}` in place of a missing group. Never invent a balance.
- Check the enabled PlaceholderAPI plugin, expansion and exact working token. Ordinary `%vault_eco_balance%` expands once. For a plain decimal, use `%{papi:vault_eco_balance|compact|default:N/A}`. For a rank, use `%{papi:luckperms_primary_group_name|title|default:Guest}`. Remove the surrounding percent signs inside `papi:`. Missing expansions and nonnumeric input to arithmetic use the fallback. Without it, the original text or unresolved token stays visible. Verify on the server after offline validation.
- Network counts and server names require working proxy messaging and `integrations.bungeeCord: true` in `config.yml` or `usingBungeeCord: true` in an existing `advanced.yml`. Without those, relabel the count as local and use `%{online}`. Use `%{world}` for a world name.
- Check the Server version and actual capabilities before enabling a surface. If Player list updates are unavailable, offer the server name in the Sidebar heading and counts in its rows. For a missing Actionbar offer a short subtitle.
- For older or mixed Client versions, replace a smooth gold RGB gradient with `&6` gold and `&e` yellow highlights as in Ravenhold. Nearest colours can collapse several gradient steps. Check width after values expand. Test with the oldest client through the actual proxy as translation may change colours or clipping.

## Review in the Viewer

Offer the admin a manual preview before installation. The public Ravenhold sample is read-only. For their own files use the matching `titlemanager-viewer-<version>.zip` from GitHub Releases (Java 25, internet on first launch). Extract it and run `Viewer.bat` or `sh Viewer.command`. If the Viewer is unavailable or consent is declined, continue with a timed text mockup and labelled files. Never send files to another service without separate explicit permission.

- The [Viewer guide](https://titlemanager.tarkan.dev/web-viewer#preview-your-own-package) explains startup and size limits. Use a private copy. Exclude logs, scripts, databases and legacy files. After setup the admin can start the Viewer with `--offline`.
- Preview consent covers sending these files and edits to the Viewer on this computer for temporary processing. It grants no live access. Ask for feedback in words. The admin can keep all files local.

### Try a Scenario

Use **Import ZIP** with redacted 3.x YAML at the ZIP root and assets in `animations/`. In text chat have the admin save and zip the labelled files. Choose **Fresh** for a complete design or **Focused changes** for a current baseline ZIP plus whole replacement files in a second ZIP. Choose a matching Minecraft version, worlds for Alice’s first visit and Bob’s return, and 10–120 seconds. With consent to local processing, select **Preview**. Check any defaults used. **Replay** and compare both players at the same tick across versions. Simulated provider values and fonts cannot prove live availability or rendering.

For [Ravnborg](../examples/ravnborg.md), try 1.20.4, both in `world`, for ten seconds. Check Bob’s subtitle at two seconds and Alice’s at four. Open the Player list and watch the brackets. For a Sidebar edit compare the heading and unchanged rows against the original. Check the nearest supported version only as an approximation if the requested pair is unavailable.

### Revise and export

Ask what to change at which tick for which player. Revise the proposal and repeat the import, or guide the admin through **Edit files** and **Apply and replay**. Review the result together. **Download ZIP** saves the last successful preview, even after a failed edit. Confirm its paths and contents. Revalidate the actual export with the CLI when possible, overlaying focused changes on a private copy of the same baseline. Deliver only the reviewed revision. If the export stays local, guide the admin through validation and installation of that download.

To save unfinished edits, use **Download draft**. Reopen the draft in the same mode with the original baseline for focused changes. Keep comments, escapes and unknown extension settings intact. A draft can contain invalid YAML or expressions. Repair it and replay successfully before downloading an installation ZIP.

Have the admin repeat validation locally after restoring redacted values. If any visible behaviour changes, review it again before installation.

## Validate before delivery

Stage the exact files and animations directly inside a private offline `candidate/` folder. For edits overlay them on a copy of the relevant existing configuration. Identify omissions and redactions since missing or empty files use bundled defaults. Use Java 25+ and only a trusted official release JAR. Never execute uploads or trust filenames. Before execution verify the source and build (including SNAPSHOT tag), check that `plugin.yml` names TitleManager with the installed and documented version, and confirm manifest `Main-Class` is `dev.tarkan.titlemanager.bukkit.configuration.ValidatorCliKt`. From a clean directory with that JAR named `TitleManager.jar`, run `java -jar TitleManager.jar ./candidate --json` automatically when possible.

Use the plugin JAR from the matching [GitHub release](https://github.com/Puharesource/TitleManager/releases). Inspect the archive as data, outside the candidate. Metadata alone cannot prove origin. Never fetch tools or send files to a service without permission. Confirm the directory contains the intended files directly, including `animations/` as needed. An empty directory can pass.

### Interpret the report

Pass only confirmed evidence such as `--server-version=1.15.2` or `--vault-economy=unavailable`. Omit unknowns. Fix candidate errors (exit 1) within scope and rerun after every change with the same evidence. On exit 2 check arguments and access. Require exit 0 and matching JSON `exitCode` with no errors for success. Report the scope, assumptions, warnings and `runtimeChecks` in plain language. For a passing Coins row with unknown provider say “Offline checks passed. Confirm Vault economy and actual balances on the server.” Never reload without explicit consent.

- Match **Offline diagnostics** to the CLI `diagnostics` array by code, severity, context and location. A live `extension.unavailable` warning means the validator preserved that section without evaluating it. Confirm the provider on the server. An `animation.missing` error in a display needs a corrected reference or the missing file.
- The other flags are `--titles`, `--actionbar`, `--player-list`, `--sidebar` and `--vault-groups`. Each capability or service accepts `=available`, `=unavailable` or `=unknown`. Server version alone cannot establish these. For an RGB warning explain that colours can converge on legacy clients and offer legacy codes.
- If the economy is unavailable, propose replacing Coins with Online. After approval, validate the revised Sidebar with the **same** evidence. Keep any unresolved errors visible. Never drop evidence to make a check pass.

### Without a matching validator

If the trusted CLI is missing or mismatched, skip execution. If tools or reliable results are unavailable say why, for example “Draft only. The validator targets a different release. Loading and runtime compatibility are unverified.” Give labelled text and the validation command for the admin to run locally. Check indentation, filenames, assets, Sidebar row counts and providers. Ask for the redacted report if the admin can run the matching command locally.

## Apply and verify

Without uploads, request pasted redacted text. Without downloads, give complete UTF-8 blocks labelled by path, one per file. Otherwise offer a ZIP with paths relative to `plugins/TitleManager/` and no enclosing folder. Summarise changed paths and effects. A text mockup illustrates intent. Report a successful offline check only for the files and assumptions checked. Describe a simulated result with its Scenario and tick. Attribute live observations to the operator or an authorised test. Report only edits and checks actually performed and what remains unverified. Without server access give manual steps.

### Installation and recovery

Have the admin stop the server for a fresh install, place the matching JAR in `plugins/`, extract or paste files into `plugins/TitleManager/` with subfolders intact and start. For edits, install changed files there and run `/tm reload`. Check the response, console, `/tm diagnostics`, changed and unchanged behaviour. Undo edits by restoring backups and removing only new files, then reload and verify. To undo a fresh install, stop, move the new plugin and data folder aside, restore any previous installation and restart.

A running plugin keeps its settings on a YAML parse failure. Later runtime checks can leave it in safe mode even if reload reports completion.

For welcomes compare text and timing on first visit, reconnect and relevant world changes. Check `mode` in `config.yml` or `usingConfig` in `advanced.yml`, the selected block and the player's welcome preference if missing. For a full design open the Player list, check Sidebar rows, watch a full animation loop and verify any scheduled messages.
