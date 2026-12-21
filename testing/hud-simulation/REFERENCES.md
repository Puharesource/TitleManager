# Title reference packets

The input at the server boundary is `Hello`, an empty subtitle and 0, 70, 0 ticks
for fade-in, stay and fade-out. These are clientbound Play packets. Each line
starts with the packet ID and continues with the payload in hex. Framing,
compression, recipient and simulation time are outside these bytes.

The [modern API guide](MODERN.md) records the Spigot 1.17.1 and Paper 1.20.2
probes, shared API conversions and independent reference streams through 26.3.

## Independent checks

Two standalone Java 21 probes ran without TitleManager or a running server.

- **Spigot 1.8.8** (`git-Spigot-e4d4710-e1ebe52`, protocol 47). Construct
  `PacketPlayOutTitle(0, 70, 0)`, then the TITLE and SUBTITLE packets with
  `new ChatComponentText("Hello")` and `new ChatComponentText("")`.
  Read IDs from `EnumProtocol.PLAY.a(EnumProtocolDirection.CLIENTBOUND, packet)`
  and write each payload with `packet.b(PacketDataSerializer)`. A plain
  component serializes as a JSON string.
- **Paper 1.20.4** (`git-Paper-499`, commit `9de3f75`, protocol 765). An ASM
  probe copied the five-argument `CraftPlayer.sendTitle` method out of the
  Paperweight development bundle and replaced `getHandle().connection.send`
  with a packet collector. It invoked the original conversion with
  `("Hello", "", 0, 70, 0)`. The isolated JVM set `Bootstrap.isBootstrapped`
  to true so the plain-text codec could initialize without server startup.
  The collector used `ConnectionProtocol.PLAY.codec(PacketFlow.CLIENTBOUND).packetId(packet)`
  and `packet.write(FriendlyByteBuf)`. Paper calls `CraftChatMessage.fromString(input)[0]`
  for each non-null string. The title becomes an anonymous NBT compound with
  empty root text and one child. The empty subtitle becomes an NBT string.

The [common client tests](../../testing/hud-client/src/commonTest/kotlin/dev/tarkan/titlemanager/hud/ClientTest.kt)
also include two Paper 499 title payloads. To reproduce them, pass
`CraftChatMessage.fromString(input)[0]` to `ClientboundSetTitleTextPacket`
and use the same writer. Omit the packet ID `63` when comparing payloads.
For `example.org` Paper adds an `open_url` click event. The HUD retains the
visible text without activating links. For `😀` the NBT string contains
`00 06 ed a0 bd ed b8 80` because Java modified UTF-8 encodes each
surrogate separately. Ordinary protocol strings still use UTF-8.

## Spigot 1.8 through 1.11 captures

Repeat the 1.8.8 title probe on the [seven Spigot builds](SIDEBAR.md#reference-provenance).
Also send `PacketPlayOutChat` with literal `Hello` at position 2, the two
header/footer pairs and the offline Alice profile described under
[Player list](#player-list). On 1.8 the action enums and `PlayerInfoData`
are top-level classes. Use the nested equivalents on later builds.
[TitleReference.kt](src/test/kotlin/TitleReference.kt) and
[LegacyHudTest.kt](src/test/kotlin/LegacyHudTest.kt) record these independent
Java 21 outputs, including the ID as the first byte.

- Spigot 1.9 writes literal text as JSON objects. The chat ID
  changes from `02` to `0f`, roster from `38` to `2d` and header/footer from
  `47` to `48`. On 1.9.4 the header/footer ID returns to `47`.
- On 1.11.2 construct title actions ACTIONBAR with literal `Hello`, CLEAR
  and RESET to check indices 2, 4 and 5. The plugin still uses chat position
  2 for the actionbar. The client handles both encodings.

Gradle compiles [connection fixtures](src/legacy/) for each revision.
The production module constructs the packet, and the fixture invokes its
original writer. The simulator looks up each packet class in the isolated
server jar's PLAY registry because initialization also loads inventory
classes tied to that server's Bukkit API.

## Reproduce the bytes

PrismarineJS produced the same six packets independently with its
[1.8](https://github.com/PrismarineJS/minecraft-data/blob/b06b0d85e8acd4fa73390493ea0931a3428c4292/data/pc/1.8/protocol.json)
and [1.20.3](https://github.com/PrismarineJS/minecraft-data/blob/b06b0d85e8acd4fa73390493ea0931a3428c4292/data/pc/1.20.3/protocol.json)
schemas for protocols 47 and 765. Run this optional check in an empty
directory with Node.js. The tests use fixed references offline.

```sh
npm install --ignore-scripts minecraft-protocol@1.68.0 minecraft-data@3.120.0
node <<'JS'
const { createSerializer } = require("minecraft-protocol");
const times = {fadeIn: 0, stay: 70, fadeOut: 0};
const text = "Hello";
for (const version of ["1.8.8", "1.20.4"]) {
  const codec = createSerializer({state: "play", isServer: true, version});
  function send(name, params) {
    console.log(version, name, codec.createPacketBuffer({ name, params }).toString("hex"));
  }
  if (version === "1.8.8") {
    send("title", {action: 2, ...times});
    send("title", {action: 0, text: JSON.stringify(text)});
    send("title", {action: 1, text: JSON.stringify("")});
  } else {
    send("set_title_time", times);
    send("set_title_text", {text: {type:"compound", value: {
      extra: {type:"list", value:{type:"string", value:[text]}},
      text: {type:"string", value:""}
    }}});
    send("set_title_subtitle", {text:{type:"string", value:""}});
  }
}
JS
```

```text
1.8.8 title 4502000000000000004600000000
1.8.8 title 4500072248656c6c6f22
1.8.8 title 4501022222
1.20.4 set_title_time 64000000000000004600000000
1.20.4 set_title_text 630a09000565787472610800000001000548656c6c6f08000474657874000000
1.20.4 set_title_subtitle 61080000
```

## Forced direct send on Paper 1.20.4

The independent writer probe used the same `git-Paper-499` build and protocol
765. It constructed the three packets below with the server's literal components
and called the same protocol registry and packet writers as the API probe.

```java
send(new ClientboundSetTitlesAnimationPacket(0, 70, 0));
send(new ClientboundSetTitleTextPacket(Component.literal("Hello")));
send(new ClientboundSetSubtitleTextPacket(Component.literal("")));
```

```text
1.20.4 set_title_time 64000000000000004600000000
1.20.4 set_title_text 6308000548656c6c6f
1.20.4 set_title_subtitle 61080000
```

The [matrix](MATRIX.md) checks both routes against separate fixtures. The API
conversion adds an empty parent component around the title. A direct send
that falls back to the API will therefore fail the byte comparison.

## Paper HUD comparison

[PaperHudTest](src/test/kotlin/PaperHudTest.kt) uses [four fixed streams](src/test/resources/paper/).
Each line gives the expected scenario tick in decimal followed by the
hexadecimal Play ID and payload for Alice. The ticks and send order specify
the scenario. The bytes come from a standalone Java 21 probe using the
Paperweight server jars below, without the plugin or simulation.

| Paper build | Protocol | Jar SHA-1 |
|---|---|---|
| git-Paper-318 (9271ee7) | 764 | `428e0426c09b407eff3c42deb87f2a92521260b6` |
| git-Paper-499 (9de3f75) | 765 | `893bde0c23cdbabe77023b41200c92c431bd667d` |

Use the same bootstrap flag, registry lookup and writer as the title probe.
Enable player collisions in Paper's global configuration. Construct the
following packets in order using a fresh scoreboard per route.

* **Ticks 1–3.** Send 0/70/0 timings, Hello and One, then Ready on the
  actionbar, then North and South in a single header/footer packet. Encode
  plain title, subtitle and actionbar text with
  `CraftChatMessage.fromString(text)[0]` for Bukkit and literal components
  for direct sends. Both player lists use literal components. The same
  direct probe with an empty subtitle supplies [the Hello references](src/test/kotlin/TitleReference.kt).
* **Ticks 3–4.** Add a dummy integer objective titled TitleManager and
  display it in the sidebar. Change its title to Stats at tick 4. Use
  CraftChatMessage for both labels and the End prefix. The seed-zero
  Bukkit objective is `c2q21epoa7ct8umb`. Create an empty team `§1`,
  add member `§1`, then change the prefix. The direct objective is
  `tm5k42tjgkep`. Create team `tm5k42tjgkep_1` with member `§0` and
  prefix already populated. Both use score zero and an empty suffix.
* **Ticks 4–7.** In the probe, clear the Title at tick 4 as at tick 8.
  At tick 5 replace both Title lines with 0/70/0 and Next and Two.
  At tick 6 send Go and clear the Player list header and footer. Send
  East and West at tick 7.
* **Tick 8.** Clear the Title once, even if the caller clears twice.
  The API's timed string overload emits 10/70/20 and two empty components.
  Direct sends clear each line once and retain the prior timings.
  Clear the actionbar with a Bukkit formatting reset (`§r`) or
  an empty direct component. Empty the header and footer. Bukkit detaches
  the board with objective then team removal. Direct sends reset the
  specific row, remove the team and remove the objective. For 1.20.2
  use score actions CHANGE and REMOVE. For 1.20.4 leave the score display
  and format absent and use a separate reset packet with the objective.

The plugin now overwrites both fields directly. Keep the independent
captures intact. For each version the test omits only the intermediate
Title and Player list clears on lines 13–15 and 20 (API) or 11–12 and 17
(direct). It checks their bytes against the corresponding tick 8 clears
and compares every remaining packet in order, including its tick.

The client sees the same text and scores despite different component
wrappers, invisible entry names and team updates. Immediately after
clearing, the two routes retain different timing data for the empty title.
The test checks the cleared text and then expiry after both timers elapse.

## Timing, clear and reset inputs

The shared client tests use additional protocol vectors. Reproduce these with
the same PrismarineJS packages and `send` function above. Substitute this
block for the version branch in the loop. The modern title here is a plain
NBT string chosen as a decoder input. The CraftPlayer reference above uses
a compound instead.

```js
const phases = {fadeIn: 4, stay: 2, fadeOut: 6}
if (version === "1.8.8") {
  send("title", {action: 2, ...phases})
  send("title", {action: 1, text: JSON.stringify("Hi")})
  send("title", {action: 3})
  send("title", {action: 4})
} else {
  send("set_title_time", phases)
  send("set_title_text", {text: {type: "string", value: "Hello"}})
  send("clear_titles", {reset: false})
  send("clear_titles", {reset: true})
}
```

```text
1.8.8 title 4502000000040000000200000006
1.8.8 title 45010422486922
1.8.8 title 4503
1.8.8 title 4504
1.20.4 set_title_time 64000000040000000200000006
1.20.4 set_title_text 6308000548656c6c6f
1.20.4 clear_titles 0f00
1.20.4 clear_titles 0f01
```

See [sidebar reference probes](SIDEBAR.md) for scoreboard captures and the Spigot text limits.

## Actionbars

[ActionbarDeliveryTest](src/test/kotlin/ActionbarDeliveryTest.kt) records the
clientbound Play ID and payload for plain `Hello`, bold green `Hello` and
clearing. The independent Java 21 probes used the builds, registry lookups
and writers from the title checks above. To reproduce them, use the following
inputs without TitleManager.

- **Spigot 1.8.8, protocol 47.** Construct
  `PacketPlayOutChat(new ChatComponentText(message), (byte) 2)`
  with `"Hello"`, `"§a§lHello"` and `""`. The ID is `02`. A JSON component
  precedes the final position byte `02`. The styled literal also produced
  the same bytes with the 1.8 and 1.8.3 writers. As a negative control, pass
  `{"text":"Hello","bold":true,"color":"green"}` through
  `IChatBaseComponent.ChatSerializer.a` in place of the literal.
  The [1.8 client overlay](https://github.com/Marcelektro/MCP-919/blob/main/src/minecraft/net/minecraft/client/gui/GuiIngame.java#L1166-L1169)
  reads unformatted component text, losing JSON styling but preserving
  embedded formatting codes. The shared client tests cover both inputs.
- **Paper 1.20.4, protocol 765, direct.** Construct
  `ClientboundSetActionBarTextPacket` with `Component.literal("Hello")`,
  that literal with `.withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)`,
  and `Component.literal("")`. The ID is `4a` followed by an anonymous
  NBT component. There is no position byte.
- **Paper 1.20.4, protocol 765, Bukkit API.** Apply the CraftPlayer ASM probe
  above to `sendActionBar(String)`. Call it with `"Hello"`, `"§a§lHello"`,
  `""` and `"§r"`. The empty string delivers no packet. A formatting reset
  delivers an empty component. Paper uses `CraftChatMessage.fromStringOrNull`
  and the dedicated packet writer, producing a compound with an empty parent
  and a styled child for formatted input.

Run `./gradlew --offline :testing:hud-simulation:test --tests ActionbarDeliveryTest`
to compare complete streams, including replacements and session closure.

## Player list

[PlayerListDeliveryTest](src/test/kotlin/PlayerListDeliveryTest.kt) and
[PlayerListTest](../../testing/hud-client/src/commonTest/kotlin/dev/tarkan/titlemanager/hud/PlayerListTest.kt)
use fixed captures from Java 21 probes on the Spigot 1.8.8 and Paper 1.20.4
builds above. Use the same Play ID lookups and packet writers as for titles.
Run the probes independently of the plugin and simulator.

- **Header and footer.** Use the pairs `("Hello", "")` and `("", "")`.
  On Spigot set fields `a` and `b` of `PacketPlayOutPlayerListHeaderFooter`
  to the corresponding `ChatComponentText` values (ID `47`). On Paper
  construct `ClientboundTabListPacket` with literal components (ID `6a`).
  For the API capture, copy `CraftPlayer.setPlayerListHeaderFooter(String, String)`
  and `updatePlayerListHeaderFooter()` with ASM as for titles, retaining the
  header and footer fields between calls. Also send `("§aHello\n\nAlice", "§lBye")`.
  Paper converts the strings with Adventure's legacy section serializer
  and `PaperAdventure.asVanilla`. The two plain pairs match the direct output.
- **Roster.** Use Alice and Bob with `UUID.nameUUIDFromBytes` applied to the
  UTF-8 bytes of `OfflinePlayer:` followed by the name. Use survival mode,
  no profile properties, no custom list name, and ping 0 on add. Send a
  latency update with ping 325 and then remove the profile.
  On Spigot, construct `PacketPlayOutPlayerInfo` (ID `38`) with each action
  and populate list field `b` with one `PlayerInfoData`. On Paper use a
  listed `ClientboundPlayerInfoUpdatePacket.Entry` without a chat session,
  all actions on add and only `UPDATE_LATENCY` on update (ID `3c`).
  Use `ClientboundPlayerInfoRemovePacket` with the UUID for removal (ID `3b`).

These captures verify the bytes for individual actions. The simulation
sends one entry per packet and applies ping edits immediately. It does
not reproduce a live server's batching or periodic ping broadcasts.

## Formatting

### Nested greetings

The two `formatting/greeting-*.hex` files came from a standalone Java
probe on the mapped Paper 1.20.2 and 1.20.4 server classpaths without
plugin or simulation classes. Each line contains a PLAY ID and payload
in hex. The order is Title, subtitle, Actionbar and Player list. Use the
Paper bootstrap and packet writer above with this Adventure component.

```java
var greeting = Component.text("Hi ", NamedTextColor.GOLD, TextDecoration.BOLD)
    .font(Key.key("hud:heading"))
    .append(Component.text("A", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, false))
    .append(Component.text("!"));
```

Following CraftPlayer's Adventure overloads, construct
`ClientboundSetTitleTextPacket`, `ClientboundSetSubtitleTextPacket` and
`ClientboundSetActionBarTextPacket` with a null vanilla component. Set
`adventure$text` to the greeting. For `ClientboundTabListPacket(null, null)`,
set both `adventure$header` and `adventure$footer` to the greeting. Write
each packet separately. The JSON and NBT captures exercise both server
serializers independently of the Viewer decoder.

### Legacy strings

[FormattingDeliveryTest](src/test/kotlin/FormattingDeliveryTest.kt) uses
[title packets](src/test/resources/formatting) captured independently with
the five-argument CraftPlayer probe described above. For Spigot, replace
`getHandle().playerConnection.sendPacket` with the collector and use the
Spigot PLAY registry and writer. Each file contains the title ID and
payload alone, excluding the timing and subtitle packets. Invoke
`sendTitle(input, "", 0, 70, 0)` with these inputs.

| Build | Protocol | Input | Result for B |
|---|---|---|---|
| Spigot 1.15.2 git-Spigot-a99063f-ffc2b25 | 578 | `§aA§c§lB§rC` | Bold red |
| Spigot 1.16.1 git-Spigot-9639cf7-8fb6585 | 736 | `§aA§x§f§e§5§5§5§5§lB§rC` | Bold #fe5555 |
| Paper 1.20.4 git-Paper-499 | 765 | `§aA§x§f§e§5§5§5§5§lB§rC` | Bold #fe5555 |

The server encodes green A and an unstyled C. The 1.15.2 JSON uses
`color: reset`. On 1.16.1 and Paper, C has false style flags and no color.
A sibling inherits the parent style. It cannot inherit B’s color or bold.

For `%{gradient:[#fe5555,#ffaa00,bold]Go}`, sample the start and midpoint
of the range, rounding channels down. The resulting colors are #fe5555
and #fe7f2a. A standalone Adventure `NamedTextColor.nearestTo` probe
gives red and gold. For both Spigot builds, an independent call to
`TextComponent.fromLegacyText` with a final `§r!` gives white for the
exclamation mark. The 1.15.2 actionbar converts back to legacy text and
1.16.1 writes the Bungee components.

The simulation excludes MockBukkit's legacy serializer provider. Otherwise
its RGB defaults can mask color loss in the plugin's bundled Adventure.
The server writers keep their own class loaders and conversions.

Both Spigot builds accepted 128 plain ASCII characters for a display name
and 64 for a team prefix or suffix, rejecting one more in a standalone
CraftScoreboard probe. The [formatted limit](SIDEBAR.md#text-limits-and-scope)
changes in 1.16. The 1.16.1 `ChatColor.getLastColors` returned `§5§l` for text
prefixed with bold #fe5555. TitleManager carries the entire RGB escape
across a split and omits the carry if the suffix sets its own color.

### Nested Title styles

The [JSON](src/test/resources/formatting/1.20.2-rich-title.hex) and
[NBT](src/test/resources/formatting/1.20.4-rich-title.hex) samples were
captured with the Paper 318 and 499 writers in separate JVMs without
TitleManager. Bootstrap each server as in the direct packet probe, then
pass this input to `net.minecraft.network.chat.Component.Serializer.fromJson`.

```json
{
  "text": "Welcome ", "color": "gold", "bold": true, "italic": true, "font": "myserver:heading",
  "extra": [
    {
      "text": "Alice", "color": "green", "bold": false, "underlined": true,
      "extra": [
        {
          "text": "☆", "color": "#12ab34", "font": "minecraft:uniform",
          "italic": false, "strikethrough": true, "obfuscated": true
        }
      ]
    },
    { "text": "!" }
  ]
}
```

Construct a `ClientboundSetTitleTextPacket` with that component. Write the
clientbound Play ID as a VarInt and call `packet.write(FriendlyByteBuf)`.
Both writers uppercase the RGB digits. The packet preserves local overrides.
The shared client resolves each child's style against its parent for display.

## Mixed Spigot output

Use the [exact Spigot builds](SIDEBAR.md#reference-provenance) from 1.12.2
through 1.16.5. The 1.16.3 artifact comes from ElMakers. The 1.16.5 artifact
comes from [CodeMC build 17](https://repo.codemc.io/repository/nms/org/spigotmc/spigot/1.16.5-R0.1-SNAPSHOT/spigot-1.16.5-R0.1-20210611.090701-17.jar).
The jar packages identify them as `v1_16_R2` and `v1_16_R3` respectively.
An additional package and API check found the same player list method on
1.16.2 (git-Spigot-b5a13e6-a939fbd, R2) and 1.16.4
(git-Spigot-ff439d1-ff2b944, R3). The scenarios cover one build per revision.

The independent JDK 21 probes used ASM 9.7 with each server jar in a
separate process. Use the Spigot PLAY registry and writer above. For
[title references](src/test/kotlin/TitleReference.kt), copy the
five-argument `CraftPlayer.sendTitle` method and replace the connection with
the collector as in the formatting probe. Send `("Hello", "", 0, 70, 0)`.
The timing, title and subtitle arrive in that order. On 1.12.2 the empty
subtitle is `{"text":""}`. Later Spigot builds in this group send JSON
`null`. The client treats this as empty text.

Each [mixed capture](src/test/resources/mixed/) contains five individual
writer samples. The 1.13 and 1.13.2 bytes matched and share `1.13.hex`.

1. Add Alice to the roster with the same profile and player info action
   described above.
2. Copy `CraftPlayer$1.sendMessage(ChatMessageType, BaseComponent...)`,
   substituting the collector for the outer player's connection. Use
   `ACTION_BAR` and the target's `TextComponent.fromLegacyText("Hello")`.
3. Repeat with `"§a§lGo"`. Through 1.15 the method flattens the runs into
   one text component. From 1.16 the packet carries the components and
   appends a zero UUID after position 2.
4. Send the pair `("Hello", "")`. Through 1.16.1 use direct
   `PacketPlayOutPlayerListHeaderFooter` with literal text components.
   On 1.16.3 and 1.16.5 copy the two CraftPlayer methods as in the player
   list probe. Keep the two component fields and the server's own
   `CraftChatMessage.fromStringOrNull(value, true)` conversion.
5. Repeat with two empty strings to clear the overlay text.

The simulation reproduces those CraftPlayer calls with each isolated
server's conversions and packet writers. Bungee components cross the
loader boundary as a JSON array, preserving separate runs. The
[gradient actionbar captures](src/test/resources/formatting/) use step 2
with `§c§lG§6§lo§r!` on 1.15.2 and
`§x§f§e§5§5§5§5§lG§x§f§e§7§f§2§a§lo§r!` on 1.16.1, 1.16.3 and 1.16.5.
The first two 1.16 builds matched. The last changed JSON field order.
The [sidebar sequences](SIDEBAR.md) have a separate broadcast probe.

## Native Boss bars

`BossBarDeliveryTest` uses independent Java probes run without TitleManager
or MockBukkit. The fixtures omit the 16 random UUID bytes after the packet ID.
The tests also check that the UUID remains constant during changes and that
concurrent bars have different UUIDs.

For each Spigot jar from 1.9 through 1.16.5 in `servers.gradle.kts`, construct
`CraftBossBar("Quest", BarColor.WHITE, BarStyle.SOLID)`. Read its `handle`,
construct `PacketPlayOutBoss(action, handle)`, and use the same Play lookup
and packet writer as the Spigot Title probe. Capture ADD, UPDATE_PROPERTIES
with each flag set and cleared separately, then REMOVE. Confirm the requested
state with `hasFlag` before each capture. In 1.9 through 1.11.2, `removeFlag`
adds the flag and `addFlag` removes it. Older CraftBossBar versions using a
Set also bypass the server's notifying setters. The delivery tests use the
real CraftBossBar with the simulated connection to catch missing updates.

| Spigot release | ID | Dark sky | Music | Fog | Clear effects | Remove |
| --- | --- | --- | --- | --- | --- | --- |
| 1.9 through 1.13 | 0c | 0501 | 0502 | 0502 | 0500 | 01 |
| 1.13.1 through 1.14.4 | 0c | 0501 | 0502 | 0504 | 0500 | 01 |
| 1.15.2 | 0d | 0501 | 0502 | 0504 | 0500 | 01 |
| 1.16.1 through 1.16.5 | 0c | 0501 | 0502 | 0504 | 0500 | 01 |

The 1.13.1 boundary was checked separately against the
[Spigot snapshot](https://maven.elmakers.com/repository/org/spigotmc/spigot/1.13.1-R0.1-SNAPSHOT/).
The old packet reader and writer both use mask 2 for music and fog.

On Paper 1.20.4 build 499, use the same bar constructor, then pass
`bar.getHandle()` to `ClientboundBossEventPacket.createAddPacket` and
`createUpdatePropertiesPacket`. Pass its UUID to `createRemovePacket`.
The Paper writer above gives ID 0a, ADD payload
`000a0900056578747261080000000100055175657374080004746578740000003f800000060000`
and the same update and removal payloads as 1.16.5.

From 1.17.1 the simulation keeps CraftBossBar and the packet writer in
the isolated server loader and dispatches to simulated viewers. Shared
Paper profiles use the JSON or NBT writer and the release's Play ID.
See the [protocol sources](MATRIX.md#wire-boundaries). In 26.1.2, 26.2
and 26.3 the official server's `GameProtocols` registers the Boss event
at index 9, including the bundle delimiter.

## Shadow colour on a 1.21.4 Title

The [protocol 769 reference](src/test/resources/formatting/1.21.4-shadow.hex)
uses the PrismarineJS packages pinned above. The root A omits the override.
B has RGB `12 67 AB` and alpha `95`, giving the signed NBT integer with
bytes `95 12 67 AB`. C explicitly disables shading with zero. The following
independent writer uses Paper's compound key order for a byte comparison.

```js
const {createSerializer} = require("minecraft-protocol")
const nbt = require("prismarine-nbt")
const codec = createSerializer({state: "play", isServer: true, version: "1.21.4"})
const text = nbt.comp({
  extra: nbt.list(nbt.comp([
    {shadow_color: nbt.int(0x951267ab | 0), text: nbt.string("B")},
    {shadow_color: nbt.int(0), text: nbt.string("C")}
  ])),
  text: nbt.string("A")
})
console.log(codec.createPacketBuffer({name: "set_title_text", params: {text}}).toString("hex"))
```

## Inline graphics

Use the same PrismarineJS packages as the shadow reference. The
[1.21.9 object format](https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-9)
allows omitting the default blocks atlas. The
[1.21.11 change](https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-11)
moves vanilla items to the items atlas. These fixtures use the compact
profile form for Alice, four big-endian words for the UUID and the explicit
texture key for Steve. The final reference adds a shadow to Alice's head.
Compare its component bytes after the Title packet ID with each surface
independently of generated Boss bar and Sidebar identifiers.

For layout, inspect the installed 26.1.2 client with `javap -c -p`.
Both `net.minecraft.client.gui.font.AtlasGlyphProvider` and
`net.minecraft.client.gui.font.PlayerGlyphProvider` use `GlyphInfo.simple(8)`.
`com.mojang.blaze3d.font.GlyphInfo.getAdvance(boolean)` adds one pixel
for bold. The browser check measures the 8 × 8 image and its advance
separately. The Viewer draws original samples without bundling game assets.

```js
const { createSerializer } = require("minecraft-protocol")
const nbt = require("prismarine-nbt")
for (const version of ["1.21.9", "1.21.11"]) {
  const codec = createSerializer({state: "play", isServer: true, version})
  const text = nbt.comp({
    extra: nbt.list(nbt.comp([
      { ...(version === "1.21.11" ? {atlas: nbt.string("minecraft:items")} : {}), sprite: nbt.string("minecraft:item/diamond") },
      {atlas: nbt.string("hud:art"), sprite: nbt.string("hud:item/ruby")},
      {hat: nbt.byte(0), player: nbt.string("Alice")},
      {hat: nbt.byte(1), player: nbt.comp({id: nbt.intArray([0x12345678,0x12341234,0x12341234,0x56789abc])})},
      {hat: nbt.byte(1), player: nbt.comp({texture: nbt.string("minecraft:entity/player/wide/steve")})}
    ])),
    text: nbt.string("A")
  })
  const hex = codec.createPacketBuffer({name:"set_title_text",params:{text}}).toString("hex")
  console.log(version, hex)
}
const codec = createSerializer({state: "play", isServer: true, version: "1.21.9"})
const text = nbt.comp({hat: nbt.byte(0),shadow_color: nbt.int(0x951267ab|0),player: nbt.string("Alice")})
const hex = codec.createPacketBuffer({name:"set_title_text",params:{text}}).toString("hex")
console.log("1.21.9 head", hex)
```

### Animated mining Sidebar

With the same PrismarineJS packages, generate `<version>-mining.hex` for
the first value in the HUD Designer example. Compare the packet ID and
everything after the entry and objective strings, which the server assigns.
This includes the ordering score, absence of display name and fixed value.

```js
const { createSerializer } = require("minecraft-protocol")
const nbt = require("prismarine-nbt")
for (const version of ["1.21.5", "1.21.9", "1.21.11"]) {
  const codec = createSerializer({state: "play", isServer: true, version})
  const text = version === "1.21.5" ? nbt.string("Diamond") : nbt.comp({
    ...(version === "1.21.11" ? {atlas: nbt.string("minecraft:items")} : {}),
    sprite: nbt.string("minecraft:item/diamond")
  })
  const packet = codec.createPacketBuffer({name: "scoreboard_score", params: {
    itemName: "entry", scoreName: "mining", value: 1, number_format: 2, styling: text
  }})
  console.log(version, packet.toString("hex"))
}
```
