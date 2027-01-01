# TitleManager 3.0.0 server verification

[Issue #885](https://github.com/Puharesource/TitleManager/issues/885) follows the [Java 25 baseline](compatibility-839.md). The [packaged results](compatibility-885.json) record the exact server builds, SHA-256 digests, JVMs, selected modules and packet decoders. Use the [generated table](../skills/titlemanager-minecraft-config/references/configuration.md#minecraft-compatibility) to check a particular release. See [ADR 0003](adr/0003-group-minecraft-versions-by-behavior.md) for what the table promises.

The same 3.0.0-SNAPSHOT plugin from [517440ba](https://github.com/Puharesource/TitleManager/commit/517440ba4a4d5d0938edf1b7d7d5be28a124b391) passed on **68 distinct Minecraft versions** (41 Paper and 27 Spigot builds), including all 35 previously sampled servers. Its SHA-256 was `59f560c821f7de8ad05a9e6d01186639b109f3e54accb7a846dac014f3e89947`. No launcher version checks were disabled. This is a pre-release test on macOS ARM64.

## What changed

- Use Java 25 to build. Ship Java 11 bytecode throughout the plugin, including the relocated Adventure 4 runtime. Older server converters inspect dependencies even when the JVM could run them. The [packaged compatibility tests](../apps/bukkit-plugin/src/test/kotlin/PackagedCompatibilityTest.kt) check class versions and resolve references compiled against the newer Paper API.
- Use Bukkit’s synchronous task API on Spigot. Load saved preferences after join on servers without a reliable connection-close event. Keep Paper preloading. Isolate the packaged SQLite implementation when another driver wins class loading. The older drivers could lack native support or the backup operation.
- Keep Gson private and use the component representation required by older clients. Retain the response size and timeout limits on the Java 11 update client. Use streaming comparisons for large backups. Close the isolated loader when the last connection drains. On Java 11, a loopback probe confirmed the HTTP connection closed after a timeout both before headers and during a stalled body. A regression test covers a world change while join preferences are pending.
- BuildTools aliases for 1.11.1, 1.21.2 and 26.1 point to later patches. For each of these tests, build the matching source commits with BuildTools 203 using `--dev --dont-update --nogui --compile SPIGOT`. For 1.11.1, resolve the retired Sonatype snapshot and Spigot compiler plugin from the public Spigot Maven archive, then resume Maven in the patched Spigot project.

| Minecraft | BuildData | Bukkit | CraftBukkit | Spigot | Build JDK |
| --- | --- | --- | --- | --- | ---: |
| 1.11.1 | bc05720 | 506e9411 | 8ea0c87f5 | 9deaa4c1 | 8 |
| 1.21.2 | 0ea6fcc | f6ac7075 | 459c38af3 | a084d85d | 21 |
| 26.1 | 5bf19be | 4d4e9c6e | 14fa48a3a | facb0a14 | 25 |

## How delivery was checked

1. Build with `./gradlew preparePluginReleaseJar :testing:load-test:installDist`. Match the installed plugin and input server hashes to the manifest. Use an empty plugin directory and a fresh disposable world per release. Run only on loopback with the Minecraft EULA accepted, compression off, metrics disabled and a Java version accepted by the host. The Java 8 negative control rejected the plugin class format. Spigot 1.8 on Java 11 passed. The selector rejects Minecraft 1.7.10.
2. Start the server and confirm its reported release. Run `tm diagnostics` and require normal mode, active SQLite and no validation errors. Review the log for startup, conversion, linkage or shutdown errors. The test stopped each server after disconnect.
3. Join as HudProbe using the [release’s protocol](../testing/hud-simulation/src/main/kotlin/Releases.kt). A temporary headless client recorded Play packets for seven seconds. Decode with the [HUD client](../testing/hud-client/src/commonMain/kotlin/dev/tarkan/titlemanager/hud/Client.kt) using the decoder column. The 1.12 capture maps packet IDs at or above 0x3a up by one for the 1.12.2 decoder.
4. Require the Skyhaven Title, personalised welcome Subtitle, 8/32/10 timing, changing Player list with one player online, Status Sidebar with player, online count and time, and the delayed “Press Tab for the player list” Actionbar. Accept system chat only with its overlay flag set. Screenshots and optional capabilities need separate checks.

## Host differences

- Paper 1.12 and 1.12.1 used the hash-checked patched JAR directly. The old Paperclip wrapper expects a URL system class loader. The manifest hashes the input Paperclip download.
- Spigot 1.20.3 used its server JAR with the matching Spigot API snapshot 1.20.3-R0.1-20231207.085553-9, ASM and ASM Commons 9.5 and supporting libraries from the 1.20.4 bootstrap. Its published server artifact lacked those dependencies. This verifies the Bukkit API route only.
- Paper 1.16.2 and 1.16.4 and Spigot 1.16.3 logged “Not a registry ops” during world generation before plugin enable. All three passed diagnostics and delivery. The Paper builds for 1.18, 1.20.5, 1.21.5, 1.21.9 and 26.1.1 were classified Alpha.
- A build from another fork, another patch or a different JVM needs its own live check.

## Seven releases with protocol coverage only

The [Paper catalog](https://fill.papermc.io/v3/projects/paper), [Spigot revisions](https://hub.spigotmc.org/versions/), [BuildData history](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/builddata/commits), [GetBukkit](https://getbukkit.org/api/jars) and [MCJars Spigot catalog](https://mcjars.app/api/v2/builds/SPIGOT) yielded no exact Bukkit-compatible builds for these releases. Their [fallback results](../testing/hud-simulation/MATRIX.md) still apply. The 68 verified host versions above remain unchanged.

Both checks passed for each row on Java 11.

1. Verify the exact vanilla server JAR against the SHA-1 in [Mojang’s release metadata](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json). Confirm the version and protocol in its status response. Join as HudProbe and use vanilla commands to send the same title, subtitle and timing as above, plus a Status sidebar with a score of 1 for HudProbe. On 1.16 also send the actionbar. Decode the received packets. These servers cannot load TitleManager.
2. Run the packaged plugin on the listed Spigot build from the [manifest](compatibility-885.json). Connect a headless client using the protocol reported by the vanilla server. Repeat the diagnostics and full HUD checks above, including the animated player list and delayed actionbar. Two connections required [ViaVersion 4.10.2](https://github.com/ViaVersion/ViaVersion/releases/tag/4.10.2). The plugin selected its adapter for the Spigot host.

| Vanilla release | Client protocol | Spigot host | Connection | HUD decoder |
| --- | ---: | --- | --- | --- |
| 1.8.1 | 47 | 1.8 | Direct | 1.8.8 |
| 1.8.2 | 47 | 1.8.3 | Direct | 1.8.8 |
| 1.8.9 | 47 | 1.8.8 | Direct | 1.8.8 |
| 1.9.1 | 108 | 1.9 | ViaVersion to 107 | 1.9 |
| 1.9.3 | 110 | 1.9.4 | Direct | 1.9.4 |
| 1.10.1 | 210 | 1.10.2 | Direct | 1.10.2 |
| 1.16 | 735 | 1.15.2 | ViaVersion to 578 | 1.16.1 |
