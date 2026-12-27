# Verify a sidebar

Run the focused checks after resolving the server dependencies.

```sh
./gradlew --offline :testing:hud-simulation:test --tests '*Sidebar*' \
  :testing:hud-client:jvmTest --tests '*Sidebar*' \
  :testing:hud-client:jsNodeTest --tests '*Sidebar*'
```

[SidebarReferenceTest](src/test/kotlin/SidebarReferenceTest.kt) feeds independent
[packet sequences](src/test/resources/sidebar/) into the client and separately
compares the output of the simulated Bukkit API with those same bytes.
[SidebarDeliveryTest](src/test/kotlin/SidebarDeliveryTest.kt) exercises
TitleManager through the public API and player commands. The client sorts by
descending score. Structured `rows` start at the top and hide scores where supported.
The first legacy `content` line and the first string API line (score zero) appear at the
bottom. A blank line still occupies its own score.

## Installed Definitions

[InstalledSidebarTest](src/test/kotlin/InstalledSidebarTest.kt) shows the shared
[Shop](../../scripts/contracts/sidebar.txt) through the installed owner API.
At 175 ms the Viewer and the server both show “Sho”. The stall sends only one
heading update. Once the animation settles, changing 10 coins to 35 reads
one provider, renders one Sidebar state and converts one value. The single
score packet uses 31 unframed bytes on Paper 1.20.4 and 27 with forced NMS,
whose seeded objective name is four bytes shorter. Notifying again with the
same value reads the provider once and sends nothing. The static two-owner
case has no work from ticks 3 through 1199.

The fixed text packet check uses the independent 61ms format bytes from
[SidebarValueTest](../../testing/hud-client/src/commonTest/kotlin/dev/tarkan/titlemanager/hud/SidebarValueTest.kt).
The client also checks removals, repeated rows, replacement and the Spigot
1.12.2 to 1.13 clipping boundary.

## Check changed fields

[SidebarUpdateTest](src/test/kotlin/SidebarUpdateTest.kt) animates one row
through two short values, two long values with the same prefix, then another
short value. Each Bukkit setter broadcasts both fields. The short change at
tick 6 needs one prefix write. At tick 14 only the suffix changes. At tick 18
the prefix changes and a second write clears the old suffix.

The five frames through tick 18 include initial delivery. Compared with
`7cd3ab6`, team writes fall from 10 to 7 and packets from 16 to 13.
Unframed bytes fall from 532 to 422 on 1.12.2 and from 1,447 to 1,102 on
1.13 and 1.17.1. Both runs have six renders, six conversions and 18
scheduled instants. These [Scenario counts](SCENARIOS.md#measure-hud-work)
measure delivery work. Use the benchmarks and Paper profile for CPU and tick costs.

The color check compares the server's own team conversion with the captured
green prefix. On the tested Spigot builds from 1.13 through 1.17.1,
`§aNew` and `§b§aNew` encode identically. On Paper 1.20.2 and 1.20.4, the
second code changes the explicit style resets. Replacing just the superseded
blue code with red, as in `§c§aNew`, leaves the packet unchanged on both routes.

## Inspect a configured sidebar

For a layout check, start with the bundled scoreboard and player list and set
`usingConfig: true` in `advanced.yml`. Open **Player list** and step through
the shine on “My Server”. Both headings should keep their spacing as the
highlight moves. The roster background should meet the header and footer
without gaps. The two struck rows of hyphens should look like solid rules.
Check at 1× and 2× GUI scale.

For a focused preview, use an empty viewer configuration directory. Set
`usingConfig: true` in `advanced.yml` and `enabled: false` in
`player-list.yml` and `announcements.yml`. Use the following in **both**
`welcome-title.yml` and `welcome-actionbar.yml`. The top-level flag alone
leaves first-join messages enabled, so Alice can receive a second title.

```yaml
enabled: false
firstJoin:
  enabled: false
worlds: {}
```

Save this as `sidebar.yml` before starting the viewer.

```yaml
enabled: true
title: "&b&lSky Islands"
content: |-
  &7Ends in 2 minutes
  &eCoins: &f275
  &aTeam: &fLime

  &b%{name}
```

Start with `./gradlew runViewer -PviewerConfig=path/to/directory`.
Inspect the packets at ticks 0 and 1, vary the GUI scale and switch between
1.8.8 and 1.20.4. The player name should be above a blank row, the countdown at
the bottom and the numbers aligned along the right edge. The title may overlap
a long row at high scales. Advance beyond the title to inspect the sidebar alone.
To test removal, grant Alice `titlemanager.command.sidebar.toggle` and run
`/tm sidebar toggle` as Alice.

## Compare old and new designs

[ViewerSessionTest](src/test/kotlin/ViewerSessionTest.kt) runs the shipped MiniMessage
defaults, reloads the [two-column example](../../skills/titlemanager-minecraft-config/examples/columns/sidebar.yml)
in the Nether and rejects a bad style without replacing the displayed design.
It also starts with a 2.x file, migrates it, then compares the result with both
the offline conversion and HUD Designer's manual Ravenhold conversion. The
disabled End and the blank separator should survive every step.

To reproduce the checks alongside the packet tests above, run these tests.

```sh
./gradlew --offline :apps:bukkit-plugin:test --tests '*HudDesignerSidebarTest' \
  --tests '*ValidatorCliTest' --tests '*HudDesignerReferenceTest'
```

[SidebarValueDeliveryTest](src/test/kotlin/SidebarValueDeliveryTest.kt) counts
Sidebar packets per player from tick 5 to tick 105, after creating all 15
positions. Fourteen repeat a gradient on each side. The middle row shows a
static value or alternates between 10 and 20 every ten ticks.

| During 100 ticks | Paper 1.20.4 | Paper 1.20.2 |
| --- | --- | --- |
| Static layout | 0 | 0 |
| Animated value with a static inline fallback | 10 score updates | 0 |
| After toggling the Sidebar off and allowing removal to finish | 0 | 0 |

This measures network updates. It excludes setup, removal, unrelated HUD
packets and server CPU time. On 1.20.4 the ten updates target score 7.
On 1.20.2 the player continues to see the same inline text.

## Reference provenance

Each line is the hexadecimal clientbound PLAY packet ID and payload, in send
order. There is no frame length, compression, time or recipient. These builds
were probed in isolation without loading TitleManager or the simulator.

| Release | Implementation version | Server jar SHA-1 |
| --- | --- | --- |
| 1.8 | git-Spigot-c3c767f-33d5de3 | `a73209e2d2c6b0a8f1eff5573b887177735eb3b6` |
| 1.8.3 | git-Spigot-870264a-0a645a2 | `3283958c3675ed825ef57237131082024cdfd0ce` |
| 1.8.8 | git-Spigot-e4d4710-e1ebe52 | `cc310674a0adcac87488bfc9c85093d2c5ff08f6` |
| 1.9 | git-Spigot-d20369f-7fc5cd8 | `b2ef4e7adb46932e72854877d696b911ffaeeb32` |
| 1.9.4 | git-Spigot-798f32d-0cd0397 | `ed2a5d514e55d6b127491ebabb99394912a5f7c7` |
| 1.10.2 | git-Spigot-850da7e-b5fb9a1 | `a488b07996ca373ff06962a8626ea575bb583f3a` |
| 1.11.2 | git-Spigot-3fb9445-fbb47e8 | `838bf592786aac490e12e703eccc638940ade53e` |
| 1.12.2 | git-Spigot-642f6d2-6103339 | `5501711b30899ef8cab213cffbe1de50dc4011b5` |
| 1.13 | git-Spigot-2b0e71c-4a24108 | `59df42e6dadae2f2e40608dff4c027ef4449b687` |
| 1.13.2 | git-Spigot-f09662d-51d62de | `b43340c635f3dd61af97874cd52107c6073648d9` |
| 1.14.4 | git-Spigot-56f8471-6567017 | `9df2a8045e81d660cbf008870f25a3eb886d1aa3` |
| 1.15.2 | git-Spigot-a99063f-ffc2b25 | `06af3c1c7cf2b4e80805532d9fbef0eda8a1a88a` |
| 1.16.1 | git-Spigot-9639cf7-8fb6585 | `af48f72d8da3996a48fed56d4847289ae559331a` |
| 1.16.3 | git-Spigot-57bbdd8-b8dd5ec | `5925449daef77c0388b501fd5b3532cb90a7d095` |
| 1.16.5 | git-Spigot-9fb885e-296df56 | `23f06608e4687f6900e5c5933a45e681819b640c` |
| 1.20.4 | git-Paper-499 | `893bde0c23cdbabe77023b41200c92c431bd667d` (Paperweight output) |

See the [modern probes](MODERN.md#reproduce-the-reference-packets) for Spigot
1.17.1 and Paper 1.20.2, including the 1.17.1 broadcast order assumption.

The 1.8, 1.8.3 and 1.8.8 probes produced identical streams, stored as
`1.8.8.hex`. The 1.9, 1.9.4, 1.10.2 and 1.11.2 probes share `1.9.hex`.
The second group includes a collision rule in each team definition.
The 1.13 and 1.13.2 probes share `1.13.hex`. The 1.16.1, 1.16.3 and
1.16.5 sequences also matched and share `1.16.1.hex`.

To repeat the capture, use each server's own API, libraries and packet classes.
The probe ran under JDK 21 with ASM 9.7. For Paper, mark Bootstrap initialized
in the isolated process and enable player collisions in GlobalConfiguration.

1. In a separate loader, intercept only the player broadcast loops in
   `ScoreboardServer` (Paper's `ServerScoreboard`). Replace `sendAll` or
   `broadcastAll` with the packet writer below. In tracking methods `e` and
   `g`, write the lists returned by `getScoreboardScorePacketsForObjective`
   and `f`, respectively. On Paper these methods are
   `startTrackingObjective` and `stopTrackingObjective` using
   `getStartTrackingPackets` and `getStopTrackingPackets`. Keep the tracked
   objective set in sync by adding or removing the objective after each list.
2. Construct this scoreboard with a null MinecraftServer and pass it to the
   package-private CraftScoreboard constructor. Register dummy objective
   `obj`, set display name `Hello`, then assign slot SIDEBAR. Register team
   `team`, add entry `row`, set prefix `pre` then suffix `post`. Set the
   entry score to 42 twice. Change prefix to `§aNew`, heading to `World`,
   call `resetScores("row")`, unregister the team and unregister the objective.
3. For Spigot, obtain the packet ID using
   `EnumProtocol.PLAY.a(EnumProtocolDirection.CLIENTBOUND, packet)` and
   append `packet.b(PacketDataSerializer)`. For Paper use
   `ConnectionProtocol.PLAY.codec(PacketFlow.CLIENTBOUND).packetId(packet)`
   and append `packet.write(FriendlyByteBuf)`. Verify the order before
   replacing any fixture. Spigot 1.13 through 1.16.5 send an initial zero
   before the 42. The repeated 42 emits no additional score on these builds.

The [common client test](../../testing/hud-client/src/commonTest/kotlin/dev/tarkan/titlemanager/hud/SidebarTest.kt)
also combines independent Paper 499 writer samples. Its literal objective
`obj` displays `Hello` with integer rendering, then BlankFormat. Team
`team` has display name `Hello`, prefix `pre`, suffix `post` and member
`row`. The client receives score 42, membership changes and a targeted reset.
The samples exercise client retention independently of Bukkit's dispatch order.

### Sidebar values

[SidebarValueTest](../../testing/hud-client/src/commonTest/kotlin/dev/tarkan/titlemanager/hud/SidebarValueTest.kt)
replays the same packets through the common client and the
[browser export](../../testing/hud-client/src/jsTest/kotlin/dev/tarkan/titlemanager/hud/BrowserSidebarTest.kt).
The 1.20.2 sequence uses the objective, display, score and removal packets
from `1.20.2.hex`. The two scores show the native red zero and then 42.

To reproduce the 1.20.4 samples, use the Paper 499 writer above in a separate
JDK 21 process. After setting `Bootstrap.isBootstrapped`, call
`NumberFormatTypes.bootstrap(BuiltInRegistries.NUMBER_FORMAT_TYPE)` once.
Write these packets directly, without the Bukkit broadcast loop.

1. Add integer dummy objective `obj` with literal title `Hello`, automatic
   display updates off and no number format. Display it in `SIDEBAR`.
2. Construct `ClientboundSetScorePacket(owner, "obj", score, display, format)`.
   Use literal display name `Ping` for both owners. Send `b` with score 1
   and no format. Send `a` with score 2 for every subsequent update.
3. For `a`, capture fixed green `24ms`, plain `61ms`, an empty component and
   `BlankFormat.INSTANCE`. Then use `StyledFormat` with italic `#12abef` and
   explicit bold false, then bold gold. Start each style from `Style.EMPTY`.
4. Change the objective format via `ClientboundSetObjectivePacket` mode 2
   to blank, fixed `ms`, bold gold and absent. Only `b` should inherit it.
   Clear the format on `a` and then its display name. The default comes
   from `StyledFormat.SIDEBAR_DEFAULT`.
5. Reset `a` for `obj`, remove the objective and replay the initial objective
   and display packets. The board should have no rows.

The `SidebarReferenceTest` sequence uses the owner `row`, objective `obj`,
score 42 and null display from the original capture. Combine that header
with the captured formats in order, starting with no format, then fixed
green `24ms`, bold gold, blank and finally no format. The simulation routes
these through Paper 499’s `PaperScoreboardFormat.asVanilla` and packet writer.

[SidebarValueDeliveryTest](src/test/kotlin/SidebarValueDeliveryTest.kt)
compares automatic delivery on Paper 1.20.2 and 1.20.4. Paper sends an
update on each setter. For new custom rows, the automatic adapter sets the
format first so the client never receives an unformatted ordering number.
An initial formatted zero can precede the assigned ordering score. Later
value updates keep that score and send only the changed format. On older
servers, changes clipped out of both team fields send no further row packets.

The browser exposes each row's left text and right value as formatted strings.
An empty value occupies no space on the right. The score packet retains the
ordering number even when the value is hidden. Inspect the packet's `display`
and `format` separately to distinguish changes to the two columns.

### Check column alignment

Run the packaged Viewer check from the repository root with Playwright and
Chromium installed (the script can install both in its temporary directory).

```sh
./gradlew :testing:hud-simulation:bundleHudViewer
bash scripts/test-hud-viewer.sh build/distributions/titlemanager-viewer-*.zip
```

The [browser check](../../scripts/check-hud-viewer.cjs) steps through the
Paper 499 samples above. It also imports a design through the plugin, watches
a value animate beside a blank separator and a value-only row, then switches
to 1.20.2. Check the inline player name, authored latency fallback, visible
ordering numbers and warning. Switch GUI scales to check the spacing.

The layout baseline comes from the official 1.20.2 and 1.20.4 clients.
To repeat it, verify the client JAR against its release manifest and inspect
`Gui.displayScoreboardSidebar` with `javap -p -c` using the client mappings.
For 1.20.4 include the drawing lambda. The SHA-1 hashes are
`82d1974e75fc984c5ed4b038e764e50958ac61a0` and
`fd19469fed4a4b4c15b2d5133985f0e3e7816a8a`, respectively.

The widest complete row or heading sets the width. The client measures
the label and value separately, reserving the advance of `: ` (six default
GUI pixels) only for a visible value. It draws the value flush with the
background, one pixel from the right edge and two pixels beyond the
heading's content edge. This makes the smallest visible column gap eight
GUI pixels. Blank rows still occupy nine pixels vertically. When a value
changes width the board can grow or shrink to the left, while the labels
stay aligned. The Viewer uses the same bundled fonts as the rest of the HUD.
Check custom glyph widths in game with the intended resource pack.

## Text limits and scope

A separate probe wrapped an ordinary NMS Scoreboard in CraftScoreboard on
1.12.2 and 1.13. It increased the number of ASCII A characters in each setter
until the first IllegalArgumentException. These are UTF-16 code unit limits.

| Setter | 1.12.2 last accepted / first rejected | 1.13 last accepted / first rejected |
| --- | --- | --- |
| Objective.setDisplayName | 32 / 33 | 128 / 129 |
| Team.setPrefix | 16 / 17 | 64 / 65 |
| Team.setSuffix | 16 / 17 | 64 / 65 |

Inspect `CraftTeam.setPrefix`, `CraftTeam.setSuffix` and
`CraftObjective.setDisplayName` with `javap -c` on the listed server jars.
Through Spigot 1.15.2, formatting counts toward both team limits. On
1.16.1, 1.16.3, 1.16.5 and 1.17.1, the team setters measure
`ChatColor.stripColor(text).length()`. Each field therefore holds 64
UTF-16 units of visible text even when each letter has its own RGB color.
The objective still counts formatting toward its 128-unit limit.

Try `%{gradient:[#fe5555,#ffaa00,bold]ABCDEFGHIJKLMNO}` as a row on
Spigot 1.16.1, then switch to 1.17.1. Expect all 15 bold letters. A plain
65-character row uses the suffix on both builds. A row longer than 128
plain characters is clipped. The viewer and `/tm diagnostics` report the
field and limit once per plugin instance when a heading or row loses
visible text.

The simulated bridge uses those CraftBukkit setters, the target registry and
packet writers. It reproduces broadcast order and board replacement for a
fresh per-player board with a dummy sidebar objective. It does not simulate
sharing an existing populated board or arbitrary scoreboard APIs. Production
keeps random objective names. Each scenario scopes a seeded sequence to its
main thread, preserving distinct names on replacement and byte-stable replay.

Both boundary builds run in the viewer. Legacy NMS modules delegate sidebars to Bukkit.
On Paper 1.20.4, automatic Bukkit and forced direct NMS both reach the same
decoder. The direct module sends a populated team and a targeted score reset.
The shared decoder accepts native, blank, styled and fixed Sidebar values.
