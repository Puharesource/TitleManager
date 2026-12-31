# Modern API coverage

All 17 targets below run the plugin with automatic selection and a matching
client in tests and local capture. Both 1.20.2 and 1.20.4 must select
`bukkit-api` even with the direct module installed. Force that API to repeat
the same scenario. The [Hello check](src/test/kotlin/TargetTest.kt) compares
timings, title and subtitle bytes in order against independent captures.
The [mixed scenario](src/test/kotlin/MixedHudTest.kt) checks replacement,
clearing, expiry, player list retention, sidebar shrinkage and isolation.
The [formatting test](src/test/kotlin/FormattingDeliveryTest.kt) sends a bold
RGB gradient to all four surfaces. Sidebar cases also exercise 15 rows,
overflow rejection, duplicate suppression and cleanup.

| Range | Simulation target | Reason for the case |
|---|---|---|
| 1.17–1.17.1 | Spigot 1.17.1 | First split titles. Spigot chat actionbar with sender UUID and string scoreboard criteria |
| 1.18–1.18.2 | 1.18.2 | Dedicated Paper actionbar and single-action roster before profile keys |
| 1.19 | 1.19 | Optional roster profile key and changed IDs |
| 1.19.1–1.19.2 | 1.19.2 | New IDs before roster split |
| 1.19.3 | 1.19.3 | Roster flags and separate removal |
| 1.19.4–1.20.1 | 1.20.1 | Last byte display slot |
| 1.20.2 | Paper 1.20.2 | VarInt display slot, last JSON components and combined score change/removal |
| 1.20.3–1.20.4 | Paper 1.20.4 | Anonymous network NBT, separate score reset and optional number formats |
| 1.20.5–1.21.1 | 1.21.1 | Changed IDs before list order |
| 1.21.2–1.21.3 | 1.21.3 | List order on join |
| 1.21.4 | 1.21.4 | Hat field after list order and custom text shadows |
| 1.21.5–1.21.8 | 1.21.5 | Team visibility and collision become VarInts |
| 1.21.9–1.21.10 | 1.21.9 | Native Sprite and Player head components |
| 1.21.11 | 1.21.11 | Vanilla item sprites move to the items atlas |
| 26.1–26.1.2 | 26.1.2 | Last team format with color before prefix and suffix |
| 26.2 | 26.2 | Same IDs, reordered team parameters and optional color |
| 26.3 | 26.3 | Latest Play IDs |

### What the checks establish

Spigot 1.17.1 and Paper 1.20.2 and 1.20.4 use their own isolated server
classes. The simulation dispatches Bukkit operations to their text conversions,
scoreboard objects, Play registries and packet writers. Spigot lacks
`Player.sendActionBar(String)` and the `Criteria` class. The plugin now sends
a Spigot Bungee actionbar when the Paper method is missing and registers
dummy objectives via the Bukkit string overload. Spigot's Bungee conversion
resets to explicit white. Its empty title or subtitle can serialize as JSON
null, which the simulated client displays as empty.

The other targets verify **protocol behavior with a shared API conversion**.
For 1.18.2–1.20.1 the simulation reuses Paper 1.20.2 conversions. Before
1.19.3 it uses Spigot 1.17.1 roster serialization and adds an absent profile
key in 1.19–1.19.2. For 1.21.1 onward it reuses Paper 1.20.4 conversions.
[Protocol data](../../testing/hud-client/src/commonMain/kotlin/dev/tarkan/titlemanager/hud/PaperProtocol.kt)
selects packet IDs and changed fields. A separate team writer uses Paper's
converted components in the layouts from 1.21.5 and 26.2.
Only the listed targets have packet cases. The original CraftPlayer
implementations on the other builds, different forks, Spigot system chat
after 1.18 and server startup remain unverified. These cases use the
dedicated Paper actionbar, default team parameters, offline survival
profiles without keys, list order zero and hats enabled. They do not model
arbitrary roster flags, skin rendering or non-default ordering.
The simulation also supports styled and fixed Sidebar values.

From protocol 769, the simulation passes an explicit shadow colour through
the isolated 1.20.4 writer in the otherwise unused HUD insertion field.
[NetworkBuffer](../../testing/hud-paper/src/main/kotlin/NetworkBuffer.kt)
restores the signed `shadow_color` integer before Paper writes network NBT.
The server still constructs the packets and converts the rest of the text.
A [protocol 769 reference](REFERENCES.md#shadow-colour-on-a-1214-title)
checks the channel order, absent field and explicit zero independently.
The formatting tests also check the delivered fields across the 1.21.3
and 1.21.4 boundary and both later team layouts.

From protocol 773, the isolated writer receives Adventure's object JSON as
a marked text run. NetworkBuffer converts just the object fields to NBT,
including 32-bit UUID words. The [object references](REFERENCES.md#inline-graphics)
check this conversion independently. Protocols 773 and 774 share the same
packet IDs and ordinary HUD fixtures. They use separate object references
to check the change of atlas.

### Reproduce the reference packets

The [modern cases](src/test/kotlin/ModernApiTest.kt) use the
[fixed streams](src/test/resources/modern) with the packet ID first on each
line. Run the independent probes without TitleManager. Use the same
[title and actionbar inputs](REFERENCES.md) and [sidebar operations](SIDEBAR.md)
as the original cases, with these details.

* **Spigot 1.17.1** uses `3171-Spigot-610a8c0-fb556bf` from Elmakers
  (jar SHA-1 `eb8940b4a3fcb7247771a933832090d84afcdec1`). Inspect CraftPlayer
  and its Spigot overloads. Construct split titles with
  `CraftChatMessage.fromStringOrNull`. For list strings use the keep-newlines
  overload and substitute empty literal text for null. Give PacketPlayOutChat
  the Bungee components from `TextComponent.fromLegacyText`, position two and
  UUID zero. Construct sidebar packets from CraftScoreboard's underlying
  teams and objective. Resolve IDs via `EnumProtocol.a(packet)` and
  `EnumProtocolDirection.b`, then call `packet.a(PacketDataSerializer)`.
  The sidebar probe supplies the initial zero and 42 as separate writer
  inputs. It does not measure live broadcast order.
* **Paper 1.20.2** uses `git-Paper-318` (`9271ee7`) and Adventure 4.14.0.
  Repeat the CraftPlayer ASM and CraftScoreboard tracking probes for 1.20.4
  with package v1_20_R2. The API title and actionbar have empty parents
  with a literal child. The header and footer use literal JSON objects.
  The scoreboard sends an initial zero before 42 and resets the row with
  action one and empty objective. Use the existing 1.20.4 references for
  the NBT conversion.
* **1.18.2 through 1.20.1 and 1.21.x** use the PrismarineJS packages pinned
  in [REFERENCES.md](REFERENCES.md). Use a clientbound Play serializer for
  each exact target and the component shapes above. For the JSON cases
  prepend Alice's add packet and the three Hello packets. For all cases
  send Hello on the actionbar, then Hello and an empty footer. Create
  objective `obj` with display name Hello and display it in slot one.
  Create team `team` with default parameters, add `row`, and set the
  prefix to `pre` with an empty parent. Send score 42 (preceded by zero
  for JSON), reset the owner across all objectives, remove the team,
  then remove the objective. For the separate NBT roster cases use all
  available actions, Alice's offline UUID, latency zero, no display name
  and the profile defaults above.
* **26.x** uses the official [26.1.2](https://piston-data.mojang.com/v1/objects/97ccd4c0ed3f81bbb7bfacddd1090b0c56f9bc51/server.jar),
  [26.2](https://piston-data.mojang.com/v1/objects/823e2250d24b3ddac457a60c92a6a941943fcd6a/server.jar)
  and [26.3](https://piston-data.mojang.com/v1/objects/33680f5f2ac32864d6d7cf5e56a705fdb3e05f4c/server.jar)
  server distributions. With JDK 26 initialize SharedConstants and Bootstrap,
  bind GameProtocols.CLIENTBOUND_TEMPLATE to a registry-aware buffer and
  encode the same examples with its codec. Use `Component.empty().append("Hello")`
  for the converted text and literal components for the list. Populate
  the info update's entries field with one offline profile. Additional
  [client vectors](../../testing/hud-client/src/commonTest/kotlin/dev/tarkan/titlemanager/hud/SidebarTest.kt)
  use literal Hello, team prefix pre, suffix post, optional red color
  and a score with a blank number format.

### Run locally

```sh
./gradlew --offline :testing:hud-simulation:test --tests ModernApiTest --tests SpigotModernTest --tests MixedHudTest --tests SidebarReferenceTest
./gradlew --offline :testing:hud-client:jvmTest :testing:hud-client:jsNodeTest
```

With a configured sidebar and player list, open the player list during
Alice's Hello title. Run `/tm actionbar msg Alice &aReady` and pause.
Switch from 1.19.2 to 1.19.3 and inspect the roster add action. Switch
from 26.1.2 to 26.2 to inspect team packet `0x6d`. The browser replay
check showed the title, green actionbar, wrapped list and five sidebar rows
on all 16 targets at tick 24, including the return to 1.20.4.
