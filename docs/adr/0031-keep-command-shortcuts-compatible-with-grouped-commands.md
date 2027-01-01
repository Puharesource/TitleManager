# Keep command shortcuts compatible with grouped commands

Existing command blocks and integrations rely on shortcuts. For 3.0.0, teach one spelling for each operation and keep existing shortcuts for supported operations executable with the same 3.x permission checks. Share command definitions between the plugin, permission-aware help, tab completion and generated website reference.

## Discovery

Group commands under `/tm title`, `actionbar`, `bossbar`, `sidebar`, `playerlist`, `announce`, `countdown` and `toggle`. Keep `animations`, `diagnostics`, `reload` and `version` at the root. Use `send` for one recipient and `broadcast` for an audience. For example, show `/tm title send Steve Hello` in help. Continue accepting `/tm title message Steve Hello` and `/tm msg Steve Hello`.

Keep the current animation list in 3.0.0. Use the website for discovering effects. Defer detailed in-game examples and search until after 3.0.0 and reuse verified examples when adding them.

## Personal preferences

Show the player's available choices and current states with `/tm toggle`. Accept `sidebar`, `playerlist`, `welcome-title`, `welcome-actionbar`, `background-actionbar` and `bossbar` as targets. Preserve the distinction between the background display and a persistent foreground message. For example, the old `/tm actionbar toggle persistent` selects `background-actionbar`.

On fresh installations and upgrades allow players to change their own preferences by default. Honour explicit permission denials. Keep administrative actions restricted by default. Mandatory Boss bars remain eligible. Applying a preference must respect the [installed mode](0022-support-installed-and-embedded-minecraft-runtimes.md) and [display ownership](0023-scope-resources-to-their-owners.md). A toggle cannot restart automatic displays in API-only mode or remove an API-owned session.

Publish a 2.x to 3.x permission migration table and explain the new player defaults. Leave grants to administrators. Automatically mapping a 2.x Actionbar broadcast grant could give the sender permission to clear other messages.

## Release checks

Enforce the same permissions during normal operation and safe mode, including aliases. Restrict failure details to authorised senders. Verify that an unauthorised player cannot reload the plugin or inspect diagnostics after a configuration failure.

Use one audience selection rule for broadcasts. An unrestricted broadcast requires the absence of targeting options. Reject invalid or conflicting options, unknown worlds and radius requests without a location. Test that an invalid selection sends nothing. Document the change for console commands that previously broadcast to everyone when given a radius.
