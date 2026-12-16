# Group Minecraft versions by behavior

An API can stay the same while the packet format, feature limits or HUD behavior change. Cover every supported NMS revision and each distinct Bukkit, Spigot or Paper API path. Group releases independently for packet formats, feature availability and client rendering so a change in one layer does not require duplicating the others.

## Consequences

A shared adapter does not imply shared text limits. For example, a sidebar case at the 1.12.2 to 1.13 boundary must exercise both sets of limits even when both versions use the same scoreboard API calls.

TitleManager uses the selected server's capabilities. When a feature is unavailable, use the closest meaningful representation and report the change in diagnostics. Reject the unsupported feature explicitly when no such representation exists.
