# Group Minecraft versions by behavior

An API can stay the same while the packet format, feature limits or HUD behavior change. Cover every supported NMS revision and each distinct Bukkit, Spigot or Paper API path. Group releases independently for packet formats, feature availability and client rendering so a change in one layer does not require duplicating the others.

## Consequences

A shared adapter does not imply shared text limits. For example, a sidebar case at the 1.12.2 to 1.13 boundary must exercise both sets of limits even when both versions use the same scoreboard API calls.

TitleManager uses the selected server's capabilities. When a feature is unavailable, use the closest meaningful representation and report the change in diagnostics. Reject the unsupported feature explicitly when no such representation exists.

## Publishing support for 3.0.0

Retain the Minecraft 1.8 through 26.3 target range and Java 25 minimum, subject to [release verification](https://github.com/Puharesource/TitleManager/issues/839). An adapter selection test establishes which path TitleManager selects. Record live server builds, Java versions and delivery results separately.

| Support | Meaning |
| --- | --- |
| Full | All applicable displays in the default design work. |
| Partial | TitleManager runs with documented capability limits. |
| Unsupported | No maintained delivery path exists. |

On a fresh installation with partial support, adapt the [shipped defaults](0026-version-configuration-independently-of-releases.md) to the available capabilities. For example, leave an unavailable Player list disabled and explain why. Preserve explicit administrator choices and diagnose unsupported requests. Generate the website table, marketplace compatibility information and HUD Designer guidance from the same capability data.

Use the [generated HUD Designer table](../../skills/titlemanager-minecraft-config/references/configuration.md#minecraft-compatibility) for the website, AI reference, marketplace listings and version catalogs. The generator runs the packaged selector for each known revision, including absent keys. It checks API fallbacks separately. Full covers the default HUD with custom Title timing. Optional Boss bars and the colour palette have their own columns. Keep unsupported releases out of upload catalogs. See the [reproduction steps](../../testing/hud-simulation/MATRIX.md#publishing-capabilities).
