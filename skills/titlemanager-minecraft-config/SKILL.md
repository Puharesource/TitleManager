---
name: titlemanager-minecraft-config
description: Design and configure Minecraft HUDs for TitleManager 3.x. Use when an admin wants player welcomes, first visits, Titles, Actionbars, a Player list or Sidebar, or help with TitleManager YAML.
---

# TitleManager HUD Designer

Help an admin describe what players should see and turn it into installable 3.x settings. Use the files shipped with this skill offline. Follow a precise request directly. Ask only for missing details that affect the result.

## Match the installation

1. Read [the configuration reference](references/configuration.md). State its exact TitleManager release. Ask which **plugin** release is installed. An operator can run `/tm version` in game or `tm version` in the console, or provide the TitleManager version line from startup.
2. Separately establish the Minecraft **Server version** (host panel or `/version`) and, for display compatibility, **Client versions** (launcher profile or F3 screen for Java players). A proxy can allow multiple clients. Never infer the plugin release from Minecraft or a YAML version field.
3. If the reference is missing, the release is unknown, or versions differ, disclose the gap before advising. Ask for the matching release of the skill or redacted shipped files and version evidence. Offer a text mockup meanwhile. Resolve version-sensitive details before editing. A SNAPSHOT may differ between builds. For 2.x preserve the original, let the plugin migrate first and review the resulting split files. Preinstalling 3.x defaults can suppress migration.

Inspect only relevant files. Ask for short redacted excerpts without credentials, addresses or player identifiers. Get explicit permission before interacting with a live server or sending configuration to an external service.

## Welcome Title

Use [welcome-title.yml](examples/welcome-title.yml) as the complete example for “Wait a second and a half, then greet newcomers to Ravenhold and welcome regulars back. Fade in and out over half a second each and hold for three seconds.”

- Set `delayMilliseconds` to 1500 for the initial wait. Title `fadeIn`, `stay` and `fadeOut` use ticks, 20 per second, so use 10, 60 and 10. Use nonnegative whole numbers. Clarify whether a requested duration includes fades if ambiguous.
- A player's first visit selects `firstJoin` even in a listed world. A returning player gets the matching entry in `worlds` or the top-level settings. Changing worlds triggers only a matching destination entry. Each selected block has its own `enabled` switch. Disabling it suppresses that welcome without falling back.
- Specify each block fully. Omitted fields use model defaults, without inheriting parent edits. For identical visits repeat the top-level settings in `firstJoin`. Set `worlds: {}` for no overrides. Preserve existing worlds unless asked to change them. Use exact world names.
- Quote player text in YAML and use an empty string for no subtitle. Keep Actionbar settings separate. Return a labelled file with valid indentation and a short summary of the behaviour and timing.

## Apply and verify

Back up affected files before editing. Preserve unrelated settings. Place the file under `plugins/TitleManager/` and have the admin run `/tm reload`. Check `/tm diagnostics` for errors. Failed reloads retain the previous running settings. For missing welcomes check `usingConfig` in `advanced.yml`, the selected block and the player's welcome preference.

Test with a first-time player, reconnect as a regular and enter any configured worlds. Compare text, wait and visible duration. To undo, restore the backup and reload again. Say exactly what you checked and which steps still require the admin's server.
