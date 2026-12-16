# Suppress redundant packets within a display session

Remove the `preventDuplicatePackets` option and always suppress redundant packets within the active display session. A second plugin can change a player's HUD without TitleManager knowing, so a new explicit request can reassert the display even if its text matches the previous session. This avoids monitoring every outgoing packet for external writes.

## Consequences

Skip rendering when inputs are unchanged and skip conversion when the rendered content is unchanged, provided the session, conversion rules and timing still permit reuse. Compare the effective update after version-specific conversion because different colors or truncated strings can produce the same result. Where the protocol and adapter permit, update only fields that changed, including clearing fields that no longer have content.

Keep delivery state separate for each player and display session. Invalidate affected state on world changes and successful reloads, release it on disconnect, and prevent late work or closures from touching a replacement session. Preserve required refreshes as described in [the HUD performance decision](0007-avoid-unnecessary-hud-work-before-adding-parallelism.md).

## Configuration upgrades

The strict YAML reader would reject previously generated `advanced.yml` files if we simply deleted `preventDuplicatePackets` and [`threadPoolSize`](0007-avoid-unnecessary-hud-work-before-adding-parallelism.md). Accept and ignore both retired keys in existing files, leave the files intact and warn once about the keys present. Keep strict validation for other keys. Even installations that set `preventDuplicatePackets: false` now receive redundant packet suppression.

Omit both keys from fresh defaults, configuration references and generated 2.x migration output. Stop copying `bandwidth.prevent-duplicate-packets` into `advanced.yml`.
