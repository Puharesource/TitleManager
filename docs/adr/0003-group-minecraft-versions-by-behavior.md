# Group Minecraft versions by behavior

An API can stay the same while the packet format, feature limits or HUD behavior change. Cover every supported NMS revision and each distinct Bukkit, Spigot or Paper API path. Group releases independently for packet formats, feature availability and client rendering so a change in one layer does not require duplicating the others.

## Consequences

A shared adapter does not imply shared text limits. For example, a sidebar case at the 1.12.2 to 1.13 boundary must exercise both sets of limits even when both versions use the same scoreboard API calls.

TitleManager uses the selected server's capabilities. When a feature is unavailable, use the closest meaningful representation and report the change in diagnostics. Reject the unsupported feature explicitly when no such representation exists.

## Publishing support for 3.0.0

Target Minecraft 1.8 through 26.3 with one plugin JAR. Use Java 25 to build and test. Target Java 11 bytecode and APIs for the plugin because stock Spigot 1.13 caps the JVM at 11. Newer servers impose their own minimums. The direct 1.20 adapters can link to their host’s Java 17 records only on those hosts. Check the entire shaded JAR because older server scanners inspect dependencies before enable. Keep the published developer toolchain at JDK 25.

Record each [verified server build and JVM](../compatibility-885.md) separately from the adapter selected for a Minecraft release. Promise the observed default displays on those combinations only. Other builds, JVMs and forks need verification. Keep unconfirmed revisions on the API fallback. A nearby patch or a redirected BuildTools alias cannot establish a live result.

Generate the verified rows from the [packaged results](../compatibility-885.json). Marketplace APIs with one flat game-version list receive the verified Paper versions with standard startup intersected with the destination catalog. Combining all Spigot and Paper versions in one list would advertise untested combinations. Include Spigot's own tested versions and Java requirements in the description.

| Support | Meaning |
| --- | --- |
| Full | All applicable displays in the default design work. |
| Partial | TitleManager runs with documented capability limits. |
| Unsupported | No maintained delivery path exists. |

On a fresh installation with partial support, adapt the [shipped defaults](0026-version-configuration-independently-of-releases.md) to the available capabilities. For example, leave an unavailable Player list disabled and explain why. Preserve explicit administrator choices and diagnose unsupported requests. Generate the website table, marketplace compatibility information and HUD Designer guidance from the same capability data.

Use the [generated HUD Designer table](../../skills/titlemanager-minecraft-config/references/configuration.md#minecraft-compatibility) for the website, AI reference, marketplace listings and version catalogs. The generator runs the packaged selector for each known revision, including absent keys. It checks API fallbacks separately. Full covers the default HUD with custom Title timing. Optional Boss bars and the colour palette have their own columns. Keep unsupported releases out of upload catalogs. See the [reproduction steps](../../testing/hud-simulation/MATRIX.md#publishing-capabilities).
