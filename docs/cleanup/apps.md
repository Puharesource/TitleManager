# Application and automation cleanup

The [initial cleanup](https://github.com/Puharesource/TitleManager/issues/767) used Doctor for Kotlin and the Astro website, the docs site's Vite Plus for maintained Docusaurus and web Viewer sources, and Ruff for Python. The Viewer has no separate formatter. Scope excluded release data, assets, generated sources, legacy substitution templates, lockfiles, fixtures and authored Markdown and YAML. The [native checks](../../scripts/doctor/native.md) cover workflows, shell scripts and Python. The packaged Viewer smoke test now checks for a single executable launcher before starting the preview.

Five simulation files retain version identifiers in their package names. The adapters discover the server revision and load CraftBukkit classes by name. Changing `v1_17_R1`, `v1_20_R2` or `v1_20_R3` would invalidate those fixtures. The exception in each file covers only ktlint's package name rule. Each version of `CraftPlayer` now has its own directory.

## Review of existing detekt findings

The [detekt pilot](../detekt.md) reported these twelve existing cyclomatic complexity findings against `97b38b43`. This review records what to preserve if the methods are split later. All twelve remain visible to the scanner.

| Simulation method | Complexity | Review |
| --- | ---: | --- |
| `playerWriter` in `ApiServer.kt` | 17 | Keep packet ID translation exhaustive. The roster flags adjustment also depends on the target protocol and payload. |
| `BenchmarkWorkload.validate` | 29 | Each branch checks a distinct workload. Preserve the difference in score visibility between the frozen default and shipped designs. |
| `Trace.work` | 19 | The same time, player and display filters must apply to operation counts and packet bytes. Keep the VarInt size in the byte total. |
| `SimulatedPlayer.move` | 15 | A world change uses the destination spawn before applying coordinates and biome. Teleporting also fires events that a local move avoids. |
| `SimulatedPlayer.update` | 25 | Optional fields are independent, with ordering dependencies such as setting maximum health before checking current health. |
| `Trace.assertMatches` | 17 | Keep first-difference diagnostics for missing or reordered packets and for clock changes that affect fades at the same tick. |
| `previewPackage` | 22 | Retain consent, archive and draft limits, duplicate-path rejection and edit ordering before running a Scenario. |
| `ViewerSession.submit` | 23 | Review action handling separately from replay. Reload checks the original file before saving, while version changes reconstruct the timeline. |
| `SidebarValueDeliveryTest` fifteen-position Scenario | 15 | Keep the two versions and two animation modes comparable. Only the modern animated case should emit updates before toggle. |

| Load harness method | Complexity | Review |
| --- | ---: | --- |
| `runClients` | 20 | Keep worker failures observable while pacing stress joins and waiting for clients. Preserve shutdown on timeout. |
| `QuickHud.receive` | 23 | Distinguish readiness from later packet collection. A Sidebar containing another player's name must still fail immediately. |
| `Snapshot.matches` | 38 | Each phase checks content, formatting and ordering. Preserve Nether membership across reload and check animated fields independently. |

## Simulation compiler warnings

These fixtures exercise routes still used by the plugin. Retain the warnings
until replacements can demonstrate the same delivery or failure behaviour.

| Fixture | Compatibility case |
| --- | --- |
| `DeliveryBossBar` | `show` and `hide` forward legacy calls to the visibility setter. |
| `DeliveryScoreboard` | Both String overloads of `registerNewObjective` and the objective's `setDisplayName` capture the Sidebar path on older servers. |
| `ModernServer` | The String `sendTitle` and `sendActionBar` methods capture adapter calls alongside component delivery. |
| `SimulatedIntegrations` | `dispatchIncomingMessage` sends the lobby count through the server messenger so plugin listeners receive the actual channel payload. |
| `SimulatedPlayer` | `Registry.BIOME` validates the requested key against the simulated server before applying it to the destination block. Test both valid and unknown biomes before changing registry access. |
| `Spigot17Server` | The String Actionbar throws a missing-method error to force fallback. Both component `sendMessage` overloads and the String Title exercise legacy delivery. |
| `SpigotPlayer` | The `BaseComponent` input and `ComponentSerializer.toString` call preserve the Bungee representation across the target class loader boundary. |
| `ActionbarDeliveryTest` | Sending `Hello`, an empty String and a reset through the deprecated overload verifies that only the first and last produce Reference packets. |

The load harness has one unused-result warning in `Quick.runClients`.
After all players have joined, the `verifyWorkload` callback polls for
worker failures. It intentionally discards a successful player name.
Retain `getOrThrow` so a failed session interrupts the workload.
