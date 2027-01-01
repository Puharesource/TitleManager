# HUD compatibility matrix

[Releases.kt](src/main/kotlin/Releases.kt) lists the 75 advertised Java releases,
their protocol numbers and the package keys used to check the selector. The
[selector test](src/test/kotlin/MatrixTargetTest.kt) runs production selection
with those inputs and checks the service-loaded factory inventory. It makes no
claim that the plugin can start on each server.

[TitleTargets.kt](src/main/kotlin/TitleTargets.kt) lists the matching server
and client pairs used in the capture command and Kotlin scenarios. The independent
[required list](src/test/kotlin/MatrixTargetTest.kt) checks all 32 targets,
their adapter references and coverage of all packaged NMS factories.
The [mixed scenario](src/test/kotlin/MixedHudTest.kt) exercises all four HUD
surfaces on 32 automatic and 34 forced routes. Other combinations remain
**unverified**. The [modern matrix](MODERN.md) distinguishes native writers
from shared conversions. Run the [title case](src/test/kotlin/TargetTest.kt)
and mixed scenario after [setup](README.md#verify-the-simulation).

```sh
./gradlew --offline :testing:hud-simulation:test --tests '*TargetTest' --tests MixedHudTest
```

| Server and client | Automatic title | Also verified by forcing | Protocol and title format |
|---|---|---|---|
| Spigot 1.8 | `legacy-direct-nms-v1_8_R1` | Same | 47, combined JSON |
| Spigot 1.8.3 | `legacy-direct-nms-v1_8_R2` | Same | 47, combined JSON |
| Spigot 1.8.8 | `legacy-direct-nms-v1_8_R3` | Same | 47, combined JSON |
| Spigot 1.9 | `legacy-direct-nms-v1_9_R1` | Same | 107, combined JSON |
| Spigot 1.9.4 | `legacy-direct-nms-v1_9_R2` | Same | 110, combined JSON |
| Spigot 1.10.2 | `legacy-direct-nms-v1_10_R1` | Same | 210, combined JSON |
| Spigot 1.11.2 | `legacy-direct-nms-v1_11_R1` | Same | 316, combined JSON with actionbar |
| Spigot 1.12.2 | `legacy-direct-nms-v1_12_R1` | Same | 340, combined JSON with actionbar |
| Spigot 1.13 | `legacy-direct-nms-v1_13_R1` | Same | 393, combined JSON with actionbar |
| Spigot 1.13.2 | `legacy-direct-nms-v1_13_R2` | Same | 404, combined JSON with actionbar |
| Spigot 1.14.4 | `legacy-direct-nms-v1_14_R1` | Same | 498, combined JSON with actionbar |
| Spigot 1.15.2 | `legacy-direct-nms-v1_15_R1` | Same | 578, combined JSON with actionbar |
| Spigot 1.16.1 | `legacy-direct-nms-v1_16_R1` | Same | 736, combined JSON with actionbar |
| Spigot 1.16.3 | `legacy-spigot-api` | Same | 753, combined JSON with actionbar |
| Spigot 1.16.5 | `legacy-spigot-api` | Same | 754, combined JSON with actionbar |
| Spigot 1.17.1 | `bukkit-api` | Same | 756, split JSON |
| [Shared Paper JSON cases](MODERN.md) | `bukkit-api` | Same | 758–761 and 763, split JSON |
| Paper 1.20.2 | `bukkit-api` | Same and `nms-v1_20_R2` | 764, split JSON |
| Paper 1.20.4 | `bukkit-api` | Same and `nms-v1_20_R3` | 765, separate packets with network NBT |
| [Shared Paper NBT cases](MODERN.md) | `bukkit-api` | Same | 767–770 and 773–777, split NBT |

```kotlin
val automatic = runTitle("1.20.4", "Hello")
val forced = runTitle("1.20.4", "Hello", adapter = "nms-v1_20_R3")
```

Both traces show the selected adapter and deliver the same text. In the
[reference packets](REFERENCES.md), the Bukkit conversion yields an NBT
compound and the direct send yields an NBT string. The simulation loads the
unmodified direct module with the target's packet types and a simulated
CraftPlayer connection. Both routes use the same Paper writer. Only the
simulation supplies a selector override.

[PaperHudTest](src/test/kotlin/PaperHudTest.kt) repeats the same scenario
on both builds and routes. It checks every packet against [independent
Paper captures](REFERENCES.md#paper-hud-comparison), including order,
recipient and tick. Run it alongside Replay checks.

```sh
./gradlew --offline :testing:hud-simulation:test --tests PaperHudTest --tests ReplaySessionTest
```

[ReplaySessionTest](src/test/kotlin/ReplaySessionTest.kt) switches between automatic and forced NMS adapters on 1.20.2 and 1.20.4.
For plain Hello, the displayed size (including ID) changes from 40 to 18
bytes on 1.20.2 and from 32 to 9 bytes on 1.20.4. The text, playback time
and other HUD surfaces stay the same. Automatic restores the original bytes.

## Spigot 1.8 through 1.11

[MixedHudTest](src/test/kotlin/MixedHudTest.kt) runs a single session with
all four surfaces on each of the seven revisions above. Automatic and forced
runs must produce identical per-player bytes. The plugin sends the title,
actionbar and player list directly. Its sidebar uses the Bukkit scoreboard
API. The [sidebar cases](SIDEBAR.md) check the conversion separately.

```sh
./gradlew --offline :testing:hud-simulation:test --tests LegacyHudTest --tests MixedHudTest --tests SidebarReferenceTest
```

Compare the header ID across 1.8, 1.9, 1.9.4 and 1.11.2. It changes from `0x47` to `0x48` and back, and the first timing byte changes from `02` to `03` on 1.11.2.

Coverage is per revision. Only the listed builds have delivery evidence.
Other patch releases, unmatched-key fallbacks, skins, live server startup
and exact game rendering remain outside these checks.

## Spigot 1.12 through 1.16

The six packaged revisions use Spigot for timed titles and actionbars,
Bukkit for sidebars and direct NMS for player list headers and footers.
The complete Spigot API route covers the two remaining 1.16 revisions.
Use the [build inventory](SIDEBAR.md#reference-provenance) and
[packet captures](REFERENCES.md#mixed-spigot-output) to reproduce them.

```sh
./gradlew --offline :testing:hud-simulation:test --tests LegacyMixedHudTest \
  --tests MixedHudTest --tests FormattingDeliveryTest --tests '*Sidebar*'
```

Compare [Sidebar limits](SIDEBAR.md) across the 1.12.2 to 1.13 boundary. Use [local captures](SCENARIOS.md#capture-a-private-scenario) at the same tick to inspect formatting changes across versions.

## Modern API coverage

See the [modern API matrix and reproduction guide](MODERN.md) for all 16
representatives and the limits of shared conversion evidence. Local captures
and tests use the same targets, including both sides of roster, score
display and team layout changes.

## Publishing capabilities

For [#852](https://github.com/Puharesource/TitleManager/issues/852) and [#842](https://github.com/Puharesource/TitleManager/issues/842), regenerate the [HUD Designer table](../../skills/titlemanager-minecraft-config/references/configuration.md#minecraft-compatibility) after changing a selector, release or fallback. Review the diff before publishing. The website and its AI reference use these rows. Marketplace listings count Full and Partial releases. For flat upload catalogs, include only verified Paper versions with standard startup inside both the tagged range and the destination catalog.

```sh
./gradlew --offline :apps:bukkit-plugin:generateHudConfigurationGuide
./gradlew --offline :apps:bukkit-plugin:test --tests HudDesignerReferenceTest --tests VersionModuleSelectorTest --tests BukkitApiRuntimeAdapterTest
./gradlew --offline :testing:hud-simulation:test --tests '*TargetTest' --tests MixedHudTest --tests PaperHudTest --tests LegacyHudTest --tests LegacyMixedHudTest --tests BukkitTitlesTest --tests FormattingDeliveryTest --tests SidebarReferenceTest --tests ModernApiTest --tests WorkScenarioTest --tests BossBarDeliveryTest --tests SpigotModernTest --tests TitleDeliveryTest --tests TitleReferenceTest --tests PlayerListDeliveryTest --tests ActionbarDeliveryTest
python3 -B .github/scripts/test_listings.py
python3 -B .github/scripts/test_marketplaces.py
python3 -B .github/scripts/test_spigot.py
(cd website && bun install --frozen-lockfile && bun run test && bun run check && bun run build && bunx playwright test guides.spec.ts --grep 'the compatibility table and HUD|Minecraft picker|version pills|examples distinguish baseline')
```

The 75 automatic selector cases give 68 Full and seven Partial results. All seven fallbacks lack a Player list. Six also lack an Actionbar and custom Title timing. The 1.16 fallback keeps both and supports RGB. The 1.7.10 negative control is unsupported. See [the verified builds, JVMs and live delivery](../../docs/compatibility-885.md).

Keep all 15 direct modules. The seven oldest restore timed Titles, Actionbars and Player lists. The next six restore Player lists. The complete Spigot and Bukkit routes still serve later versions. The two forced Paper routes match their own captures but differ from API bytes as shown above. [BukkitTitlesTest](src/test/kotlin/BukkitTitlesTest.kt) also observes five packets for a changing subtitle on direct 1.20.4 and six on the API. Spigot 1.20.3 passed on the API. There is no separate forced 1.20.3 capture. Preserve these probes until equivalence is established.

## Server paths and gaps

These are the reusable simulation fixtures. The [live checks](../../docs/compatibility-885.json) include additional patch releases. The Spigot system chat overlay is covered on protocols 765, 768 and 775. The client also accepts the dedicated 1.17 Actionbar packet.

| Versions | Packaged NMS keys | Automatic behavior with a matching key | Missing coverage |
|---|---|---|---|
| 1.8–1.11.2 | v1_8_R1/R2/R3, v1_9_R1/R2, v1_10_R1, v1_11_R1 | Direct title, actionbar and player list, Bukkit sidebar | No missing keys. One build per key |
| 1.12–1.16.1 | v1_12_R1, v1_13_R1/R2, v1_14_R1, v1_15_R1, v1_16_R1 | Spigot timed title and actionbar, direct player list, Bukkit sidebar | One build per key. Other patches unverified |
| 1.16.2–1.16.3 | None for v1_16_R2 | Spigot API including player list | 1.16.3 verified, 1.16.2 selector only |
| 1.16.4–1.16.5 | None for v1_16_R3 | Spigot API including player list | 1.16.5 verified, 1.16.4 selector only |
| 1.17–1.20.1 | None | Bukkit API | Spigot 1.17.1 and five shared Paper JSON cases. Other forks unverified |
| 1.20.2 | v1_20_R2 | Bukkit API | All four surfaces checked on Paper through API and forced NMS |
| 1.20.3–1.20.4 | v1_20_R3 | Bukkit API | Both routes checked on Paper 1.20.4. No forced 1.20.3 run |
| 1.20.5–26.3 | None | Bukkit API | Eight shared Paper NBT cases. Native fork conversions unverified |

Without a matching legacy module, the API keeps Titles with default timing and the Sidebar on 1.8–1.11.2
and lacks the player list for 1.12–1.16.1. The modern adapter calls
`Player.sendTitle`, `setPlayerListHeaderFooter` and the Bukkit scoreboard
API. It uses Paper's `sendActionBar` when available and Spigot's
`ChatMessageType.ACTION_BAR` overload otherwise.

Revision inputs follow the [legacy Spigot list](https://www.spigotmc.org/wiki/spigot-nms-and-minecraft-versions-legacy/),
[Spigot 1.16 and later](https://www.spigotmc.org/wiki/spigot-nms-and-minecraft-versions-1-16/)
and [Bukkit artifact inventory](https://github.com/Rapha149/NMSVersions/blob/main/nms-versions.json).
The live checks confirmed revision keys for 1.8.4–7, 1.10, 1.11.1 and 1.14.1.
For 1.8.1–2, 1.8.9, 1.9.1, 1.9.3, 1.10.1 and 1.16 the key is unconfirmed. The selector test passes no key
for these and for modern API-only releases from 1.20.5. Never infer a
revision from a neighboring release.

### Independent Actionbar references

These captures used a separate probe plugin, no TitleManager and no simulation. In a fresh loopback session, schedule one send to HudProbe 20 server ticks after join. Read the uncompressed clientbound Play stream in order, ignoring unrelated packets. Each capture below produced one matching packet. The client elapsed ticks are estimates from the connection clock. They do not measure scheduling cost.

| Server build | Protocol | Client tick | Hex ID | Payload after ID |
| --- | ---: | ---: | --- | --- |
| Paper 1.17 build 79 | 755 | 19 | 41 | `107b2274657874223a2248656c6c6f227d` |
| Spigot 1.20.3 3952-Spigot-9d72885-8232a74 | 765 | 19 | 69 | `08000548656c6c6f01` |
| Spigot 1.21.2 dev-Spigot-a084d85-690a402 | 768 | 17 | 73 | `08000548656c6c6f01` |
| Spigot 26.1 dev-Spigot-facb0a1-690a402 | 775 | 17 | 79 | `08000548656c6c6f01` |

On Paper issue `minecraft:title HudProbe actionbar {"text":"Hello"}` from the console. On Spigot call `player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent("Hello"))`. Only the latter encodes a system chat overlay. The [decoder tests](../hud-client/src/commonTest/kotlin/dev/tarkan/titlemanager/hud/ActionbarTest.kt) reject a missing, false or invalid overlay flag. See [the host setup](../../docs/compatibility-885.md) for the exact builds.

## Wire boundaries

The table groups clientbound Play IDs in hex using the
[PrismarineJS schemas](https://github.com/PrismarineJS/minecraft-data/tree/b06b0d85e8acd4fa73390493ea0931a3428c4292/data/pc)
and standalone server writer probes. 1.9.1 and 1.14.2 use provisional IDs.
For 26.x the probes used official server jars from the
[Mojang release manifest](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json)
and the clientbound Play stream codec. Only the checked-in references above
are used as delivery evidence.

- Titles gives the combined ID or title, subtitle, times and clear.
- Bars gives chat, actionbar and system chat.
- List gives header/footer, roster and removal.
- Sidebar gives objective, display, team, score and reset.

| Java release | Protocol | Titles | Bars | List | Sidebar |
|---|---|---|---|---|---|
| 1.8–1.8.9 | 47 | 45 | 02/-/- | 47/38/- | 3b/3d/3e/3c/- |
| 1.9–1.9.2 | 107, 108, 109 | 45 | 0f/-/- | 48/2d/- | 3f/38/41/42/- |
| 1.9.3–1.11.2 | 110, 210, 315, 316 | 45 | 0f/-/- | 47/2d/- | 3f/38/41/42/- |
| 1.12 | 335 | 47 | 0f/-/- | 49/2d/- | 41/3a/43/44/- |
| 1.12.1–1.12.2 | 338, 340 | 48 | 0f/-/- | 4a/2e/- | 42/3b/44/45/- |
| 1.13–1.13.2 | 393, 401, 404 | 4b | 0e/-/- | 4e/30/- | 45/3e/47/48/- |
| 1.14–1.14.4 | 477, 480, 485, 490, 498 | 4f | 0e/-/- | 53/33/- | 49/42/4b/4c/- |
| 1.15–1.15.2 | 573, 575, 578 | 50 | 0f/-/- | 54/34/- | 4a/43/4c/4d/- |
| 1.16–1.16.1 | 735, 736 | 4f | 0e/-/- | 53/33/- | 4a/43/4c/4d/- |
| 1.16.2–1.16.5 | 751, 753, 754 | 4f | 0e/-/- | 53/32/- | 4a/43/4c/4d/- |
| 1.17–1.17.1 | 755, 756 | 59/57/5a/10 | 0f/41/- | 5e/36/- | 53/4c/55/56/- |
| 1.18–1.18.2 | 757, 758 | 5a/58/5b/10 | 0f/41/- | 5f/36/- | 53/4c/55/56/- |
| 1.19 | 759 | 5a/58/5b/0d | -/40/5f | 60/34/- | 53/4c/55/56/- |
| 1.19.1–1.19.2 | 760 | 5d/5b/5e/0d | -/43/62 | 63/37/- | 56/4f/58/59/- |
| 1.19.3 | 761 | 5b/59/5c/0c | -/42/60 | 61/36/35 | 54/4d/56/57/- |
| 1.19.4–1.20.1 | 762, 763 | 5f/5d/60/0e | -/46/64 | 65/3a/39 | 58/51/5a/5b/- |
| 1.20.2 | 764 | 61/5f/62/0f | -/48/67 | 68/3c/3b | 5a/53/5c/5d/- |
| 1.20.3–1.20.4 | 765 | 63/61/64/0f | -/4a/69 | 6a/3c/3b | 5c/55/5e/5f/42 |
| 1.20.5–1.21.1 | 766, 767 | 65/63/66/0f | -/4c/6c | 6d/3e/3d | 5e/57/60/61/44 |
| 1.21.2–1.21.4 | 768, 769 | 6c/6a/6d/0f | -/51/73 | 74/40/3f | 64/5c/67/68/49 |
| 1.21.5–1.21.8 | 770, 771, 772 | 6b/69/6c/0e | -/50/72 | 73/3f/3e | 63/5b/66/67/48 |
| 1.21.9–1.21.11 | 773, 774 | 70/6e/71/0e | -/55/77 | 78/44/43 | 68/60/6b/6c/4d |
| 26.1–26.2 | 775, 776 | 72/70/73/0e | -/57/79 | 7a/46/45 | 6a/62/6d/6e/4f |
| 26.3 | 777 | 74/72/75/0e | -/59/7c | 7d/47/46 | 6c/64/6f/70/50 |

IDs alone cannot identify the payload. Keep these changes separate.

- Title actions add actionbar at index 2 in 1.11, moving timings to 3.
  Separate packets start in 1.17. JSON components become anonymous network
  NBT in 1.20.3.
- Chat position 2 gains a sender UUID in 1.16. Dedicated actionbar packets
  start in 1.17. System chat uses a type in 1.19 and an overlay flag in 1.19.1.
- Player info splits updates from removals in 1.19.3. Check list order and
  hat flags separately for 1.21.2–1.21.4.
- Team collision rules start in 1.9. Team and objective text use components
  from 1.13. Display slot changes to VarInt in 1.20.2. Score removal becomes
  a dedicated packet and number formats appear in 1.20.3. Visibility and
  collision switch to VarInts in 1.21.5. In 26.2, fields move and team
  color becomes optional despite unchanged packet IDs.

## Feature and HUD boundaries

| Boundary | Capability | Client behavior to check |
|---|---|---|
| All releases | Title timing, actionbar, player list and 15 sidebar rows | Fade, expiry, reopen, sorting and removal |
| 1.12.2 to 1.13 | Legacy 32-character heading and 16-character team fields versus component text | Clipping, wrapping and formatting across split rows |
| 1.15.2 to 1.16 | Named colors versus RGB, Spigot team limits exclude formatting from 1.16 | Color approximation, gradient preservation and 64 visible units per team field |
| 1.17.1 | Spigot string teams retain 64 visible units per field | 65–128 units use a suffix, longer rows report clipping |
| 1.20.2 to 1.20.3 | Optional score display and number format | Visible and hidden score text |
| 1.21.2 through 1.21.4 | Roster ordering and hat flags | Column order and avatar layout |

The [sidebar](SIDEBAR.md), [formatting](REFERENCES.md#formatting) and
[modern API](MODERN.md) checks cover the listed boundaries. Non-default
list ordering and avatar layout remain unverified.

## Add a verified target

1. Add the release and protocol to [Releases.kt](src/main/kotlin/Releases.kt).
   Confirm the runtime key from the server artifact or leave it unknown.
   Update the selector inventory and this document. Compare packet IDs and
   layout, API conversion, feature limits and client behavior separately.
   A release with identical behavior can share an existing representative.
2. For a new representative, add it to the required list in
   [MatrixTargetTest](src/test/kotlin/MatrixTargetTest.kt). Run the focused
   command at the top of this page and check that it flags the missing target.
3. Probe the server **without TitleManager or the simulator**. Record build,
   protocol, input, recipient, ordering, tick assumptions and ID plus payload.
   Follow [REFERENCES.md](REFERENCES.md), the [sidebar probes](SIDEBAR.md#reference-provenance)
   and the [modern probes](MODERN.md#reproduce-the-reference-packets). Reuse
   bytes only after an independent match. Document any borrowed conversion
   and the behavior still unverified.
4. Add [Hello references](src/test/kotlin/TitleReference.kt) for every route
   and independent cases for each changed surface. Exercise the captured
   bytes in the [shared client tests](../../testing/hud-client/src/commonTest/kotlin/dev/tarkan/titlemanager/hud)
   before checking simulated output against them. Include malformed or
   incompatible input. Never populate fixtures from a simulation trace.
5. Wire the matching server and client into `titleTargets`, including the
   actual writer build in [Gradle](build.gradle.kts). Run the focused command,
   then the [full offline checks](README.md#verify-the-simulation). Verify
   automatic selection, compatible overrides and rejection of mismatches.
   Repeat the [Replay checks](README.md#check-replay-and-downloads) on both sides
   of the boundary. Record the results and any remaining gaps here.
