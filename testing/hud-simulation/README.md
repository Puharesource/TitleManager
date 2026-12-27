# Inspect TitleManager packets locally

[Open the read-only Ravenhold sample](https://titlemanager.tarkan.dev/hud-preview/) with just a browser.
[Preview a package in the downloadable Viewer](https://titlemanager.tarkan.dev/web-viewer#preview-your-own-package)
with Java 25. Use the local Viewer below for live edits and commands.

Use the repository's JDK 25 and Node.js setup. From the repository root, run

```sh
./gradlew runViewer
```

The task starts a server on an available loopback port and opens your browser.
Use the printed URL if the browser does not open or pass `-PopenViewer=false`
to skip automatic launch. Keep the task running. Press Ctrl+C to stop it.
The viewer runs offline after Gradle has downloaded the toolchains and
dependencies. It needs no game installation, game assets or live server.

The [compatibility matrix](MATRIX.md) lists the 15 Spigot builds through
1.16.5, including the direct and mixed adapter routes.
The [modern API matrix](MODERN.md) lists the 16 viewer targets from 1.17.1
through 26.3, the builds that supply their conversions and the independent
checks for packet layout changes.

## Try a title

1. Alice joins automatically and receives `Hello`. Use `-Ptitle=World` to
   change the initial message. Choose **+ Join** and enter `Bob`.
2. Run `/tm msg -fadein=40 -stay=20 -fadeout=20 Bob Welcome<nl>Back`.
   Playback starts after the command. Click **Pause** during the fade.
   Switch the player above the HUD to check Alice’s title, then return to
   Bob. Change **GUI scale** to check alignment and clipping.
3. Drag the slider or use its arrow keys to seek. **+1 tick** advances
   to the next server tick. **+1 frame** advances 1/60 of a second.
   **Play** resumes from the current frame. **Replay** runs the original
   inputs again and plays from the beginning.
4. Select a packet row to see its decoded fields and hex bytes. The first
   byte is the packet ID on these targets. Framing and compression are
   omitted. The browser feeds each recipient's bytes to a separate instance
   of the same Kotlin client used by the JVM tests.
5. Switch Minecraft versions while paused. A fresh simulation repeats the
   inputs and the viewer returns to the same elapsed time. The title packet
   changes from `0x63` on 1.20.4 to `0x45` on 1.8.8. Use **Adapter** to
   compare the automatic selection with a compatible forced path. Switching
   to an incompatible version restores automatic selection.

The viewer stores environment changes, commands and successful reloads at the selected
server tick in the running session. Commands advance two ticks to allow
separate timings and text. Playback extends 200 server ticks past the last
input. Seeking preserves later inputs. **Adding an input after rewinding
replaces later inputs** in the session.

The HUD displays the shared client’s formatted title, subtitle and opacity.
The backdrop is a local illustration. The bundled fonts may differ from
particular game releases.

## Compare text shadows

In **Configuration**, set `usingConfig: true` in `advanced.yml`. Save this
`welcome-title.yml` and join a returning player on Minecraft 1.21.4.

```yaml
textFormat: minimessage
delayMilliseconds: 0
title: '<shadow:#33669980>L<font:hud:icons><!shadow>★</!shadow></font>R</shadow>'
subtitle: '<shadow:#000000FF><gradient:red:gold>Go</gradient><st><!shadow>--</!shadow></st></shadow>'
```

Pause after the fade-in. L and R have the same translucent blue shadow.
The star and the struck dashes have none. Both letters of Go cast a black
shadow despite their different foreground colours. The Viewer uses a bundled
font for `hud:icons`, so check custom glyphs in game with the resource pack.

Switch to 1.21.3 while paused. Check the compatibility warning and each
surface's usual shadow. Switch back to 1.21.4 to restore the overrides.
The [browser checks](../../scripts/check-hud-viewer.cjs) also replay the
[reference Title](REFERENCES.md#shadow-colour-on-a-1214-title) on every HUD
surface and compare rendered pixels for a span with its shadow disabled.

## Replay a Welcome

Point `-PviewerConfig` at a copy of your configuration with `advanced.yml` set to
`usingConfig: true`. For example, put this in `welcome.yml`.

```yaml
delay: 1s
variants:
  explore: {title: Explore, actionbar: Visit the map}
  community:
    title: Community
    actionbar: {text: Join the chat, delay: 3s}
```

Open **Welcome**, enter `community` as the variant ID and select **Apply and replay**.
Seek to tick 22 to see the Title and tick 62 for the Actionbar. Switch versions
while paused to compare their packets. A forced ID applies to every eligible
visit in the Scenario. A context without that ID skips the greeting. Split
Welcome files keep their original behaviour.

Clear the ID and enter a seed such as `42` to use the configured selection strategy.
The seed defaults to `0`. Reopen **Welcome** to copy it. The same seed, player UUID,
context and ordered eligible variants reproduce the same draws. Another player's
joins do not change them. A reload keeps earlier deliveries in the replay. Use
**Environment** to disconnect, then **+ Join** to check the next greeting.
The simulation leaves the server's player database untouched.

The equivalent Kotlin Scenario input is `welcome = WelcomePreview(seed = 42, variant = "community")`.
Omit `variant` for seeded selection.

## Replay a scheduled Announcement and a personal Countdown

Copy the [Quest example](../../skills/titlemanager-minecraft-config/examples/announcements)
into a temporary folder. Run `./gradlew runViewer -PviewerConfig=/absolute/path/to/that/folder`.
Join Bob before tick 10. Pause and seek before each command. Use the console as sender.

| Tick | Action or expected result |
| --- | --- |
| 10 | The Quest Boss bar starts. Join Late after this tick to see the bar without the earlier chat, Title or delayed Actionbar. |
| 11 | Alice and Bob see Quest and Chapter One. |
| 16 | Ready replaces Lobby. Run `/tm cd start -player=Alice challenge`. |
| 23 | Only Alice sees Your turn and Go Alice. Run `/tm ann cancel quests`. Bob returns to Lobby and Alice keeps her personal displays. |
| 35 | Lobby has returned for Alice too. Reload the same configuration. |
| 110 | The next Quest starts on its original schedule. Late joins this delivery. |
| 137 | The Actionbar has returned to Lobby. The Title and Boss bar remain. |
| 151 | The bar has ended. The Title remains until tick 181. |

Switch to 1.8.8 and replay to check the same sequence without the Boss bar.
Try `/tm ann pause -silent quests`, then `/tm ann schedules` to see the remaining time.
Select Alice as sender and add `titlemanager.command.announce.preview` under **Environment → Permissions**.
Run `/tm ann preview -schedule=quests chapter` to see her two chat lines in the command
feedback and her delayed Actionbar. The Viewer shows immediate replies to the sender.
[AnnouncementScenarioTest](src/test/kotlin/AnnouncementScenarioTest.kt) also checks
each recipient’s chat, the Paper packet bytes and the timing across reload.

The same suite measures 500 empty ticks, 12 simultaneous schedules with 100 players,
and 100 ticks after cancellation and removal. The 1,200 delivered chat lines need
100 rank lookups. Both idle windows need zero. Wall times appear in the test report
for comparison on the same machine.

### Replay a weighted rotation

Start a fresh replay with the Quest files, Alice and Bob. The Viewer seeds each
schedule from its name. Repeating the same inputs gives the same choices.
A live server can draw a different order. Use the console for controls and
give Alice preview permission as above.

| Tick | Action or expected result |
| --- | --- |
| 1 | Run `/tm ann pause quests` to keep Quest out of the replay. |
| 2 | Run `/tm ann next news`. Each player sees Map with their own name. |
| 4 | Run `/tm ann pause news`. |
| 6 | As Alice, run `/tm ann preview -schedule=news lobby`. Only Alice sees Lobby guide. |
| 10 | Reload the same files. |
| 11 | Run `/tm ann schedules`. The paused `news` schedule still has 38 ticks left. |
| 12 | Run `/tm ann resume news`. |
| 51 | Both players see Lobby guide with their own names. |

The load check compares 12 weighted activations for one player with the same
12 for 100 players. It interleaves the second run with `tours`, which uses
the same two definitions. Each recipient gets 24 personalized Actionbars.
The extra schedule and the larger audience leave the weighted sequence intact.

## Replay a Countdown through lag and reconnects

Copy the [Countdown example](../../skills/titlemanager-minecraft-config/examples/countdowns)
into a temporary folder. Add `advanced.yml` with `usingConfig: true`, then run
`./gradlew runViewer -PviewerConfig=/absolute/path/to/that/folder`.
The Viewer fills in missing files. Keep `playerinfo.sqlite` and `countdown-state.json` private.
The Scenario starts at the Unix epoch, so the example uses Copenhagen times ten seconds apart in 1970.

Open **Player list**. Seek to each tick before making the change and pause after each command.
Use the console as sender. The command reply includes the tick it describes.

| Tick | Action |
| --- | --- |
| 0 | In **Environment**, keep 20 TPS and set **Lag (ms/tick)** to 50. Each tick now takes 100 ms. |
| 20 | Choose **+ Join** and enter Bob. |
| 22 | Select Alice and choose **Environment → Disconnect**. Her personal round pauses. |
| 25 | Run `/tm cd pause event`. The server-wide timer holds 7,500 ms. |
| 30 | Run `/tm cd add event 2s`. |
| 35 | In **Configuration**, change the event duration to `30s` and add `format: s.SSS` under `event`. Choose **Save and reload**. The paused reading becomes `9.500`. |
| 40 | Run `/tm cd resume event`. |
| 62 | Join Alice again. Her round resumes. |
| 82 | Run `/tm cd status event` and seek back to tick 82. Both players see `Event 5.300 \| Doors 00:02`. Alice has eight seconds on her round and Bob has seven. |
| 138 | Both shared timers have ended. Alice has six nominal seconds left and Bob has five. |

Choose **Replay**, then switch between 1.8.8 and 1.20.4. The
[Viewer test](src/test/kotlin/ViewerSessionTest.kt) repeats the same inputs on both versions.
[CountdownDisplayTest](src/test/kotlin/CountdownDisplayTest.kt) checks a second workload
against independent Paper header packets with eight players and 1,000 idle definitions.
Each player receives one initial reading, ten changes in 200 ticks, zero packets in
200 paused ticks and one update on completion. Restarting after everyone disconnects
sends no further packets.

## Replay competing Boss bars

Use the [race example](../../skills/titlemanager-minecraft-config/examples/boss-bars) as the Viewer configuration.
At tick 1, select **Environment → Show plugin Boss bar** for Alice. At tick 12, run
`/tm bb show Alice stop` from the console. Stop takes the only TitleManager slot and darkens the sky.
Quest belongs to another plugin and stays visible. At tick 42 run `/tm bb hide Alice stop`.
Seek back to tick 42 to see Race return at 50% with fog. It ends at tick 82. On 1.8.8 only the Title
appears. [ViewerSessionTest](src/test/kotlin/ViewerSessionTest.kt) repeats the inputs on three versions.

[DynamicBossBarTest](src/test/kotlin/DynamicBossBarTest.kt) uses the same ten-second, 20 TPS windows
as the Actionbar checks. Eight players receive one add each, then 40 label updates each at 250 ms.
One shared calculation per sample gives 41 reads including activation. During the next ten seconds
a static mandatory bar hides the animation. After the swap there are zero packets and zero reads,
including three reloads. A 250 ms stall skips straight to the current frame. The test reconnects a
player three times and disables the owner, then checks another ten seconds for stray work.

## Compare Actionbar clocks

Join Bob and set **TPS** to 10 in **Environment**, with no added lag. As console, run
`/tm actionbar msg -duration=20t Alice Ticks` and pause. Seek back to the tick where
you entered the command, then run `/tm actionbar msg -duration=1s Bob Elapsed`.
Inputs at the same tick are retained. Select **Replay** and check the packets.

Both messages appear on the next tick. Ten ticks later (one second), Bob’s
message clears and Alice’s refreshes. After another ten ticks, Alice’s clears.
Try 20 TPS in a fresh run and both clear together. The
[automated scenarios](src/test/kotlin/DurationScenarioTest.kt) also simulate
a single stalled update and repeat the comparison without sleeping.

## Replay an Actionbar handoff

Use the [four example files](../../skills/titlemanager-minecraft-config/examples/actionbar)
with `usingConfig: true` in `advanced.yml`. The [Viewer walkthrough](../../docs/site/docs/web-viewer.mdx#replay-an-actionbar-handoff)
covers the Welcome, the scheduled replacement and suspension. A suspension affects only the selected
player and ends on disconnect. Try sending a five-second message during ten seconds of suspension.

[ActionbarDeliveryTest](src/test/kotlin/ActionbarDeliveryTest.kt) compares successive ten-second windows
at 20 TPS against [independent packets](REFERENCES.md). An animation changing every 250 ms sends
40 packets, the unchanged replacement sends 10, and suspension sends zero. The hidden background
makes no Vault requests. Disabling the owner sends one current frame and disconnect stops refreshes.

## Compare formatting

Run the following command and pause while the title is visible.

```text
/tm msg Alice %{color:#fc7f21}&lRGB&r XP<nl>&aGo &n&mnow&r!
```

On 1.20.4, expect orange bold `RGB` and plain white ` XP`. On 1.8.8,
expect gold in place of orange. The warning below the command shows the
first color substitution. The server logs this once per plugin instance
even if an animation changes color on every frame. Server owners can
review the same example with `/tm diagnostics`. In both versions the
green subtitle underlines and strikes through `now`, then resets at `!`.
The viewer preserves the obfuscated style in packet details but displays
the original glyphs.

To compare a gradient, try
`/tm actionbar msg Alice %{gradient:[#fe5555,#ffaa00,bold]Go}&r!`.
The [formatting checks](REFERENCES.md#formatting) cover the corresponding
public API calls, including a rejected 16-row sidebar.

## Try an actionbar during a title

Run `/tm actionbar msg Alice &a&lReady` as console while Alice's title
is visible. The message appears above an empty, illustrative hotbar.
Seek 50 ticks past the actionbar packet to see it at half opacity.
It disappears after 60 ticks. Send it again during the fade to refresh it.
Switch between 1.8.8 and 1.20.4 or force the direct adapter and compare the
[actionbar packets](REFERENCES.md#actionbars).

For an animation, add `animations/startline.txt` to the viewer configuration
directory with the two lines below. Reload and run
`/tm actionbar msg Alice ${startline}`. Watch the green bold text change
to gold before fading.

```text
[0;20;0]&a&lReady
[0;20;0]&6Go!
```

**Viewport** sets a simulated screen resolution independent of the browser
window. **GUI scale** applies to the whole HUD. Options that would leave
less than 320 × 240 logical pixels are disabled. Try 854×480 at 1× and 2×,
1280×720 at 3× and 1920×1080 at 4×.

## Change a player or world

Select Alice and open **Environment**. Set her display name to Ace,
ping to 87, world to reef, world time to 6100 and server capacity to 67.
Add `titlemanager.command.title.message` under **Permissions** and click
**Apply**. Set **Run as** to Alice and run this command.

```text
/tm msg Alice %{nick} %{ping}<nl>%{world} %{world-time} %{max}
```

The title reads `Ace 87` and the subtitle reads `reef 6100 67`. Changing
the name or ping affects subsequent messages. Server time uses UTC.
Lowering TPS or adding lag slows the server while title fades continue
in elapsed time.

To try automatic welcomes, start the viewer with the
[welcome configuration](SCENARIOS.md#reproduce-a-welcome-message).
Use **+ Join** for Bob, then **+1 tick** to see `First Bob` in the
packet stream. Change Bob's world to `island` and step again.
**Disconnect** in **Environment** closes Bob's connection. Join Bob
again to see `Back Bob`. Select **Play** to watch the fade.

### Replay damage and a level change

In **Environment**, set **Max health** to 35 and **Health** to 24.5.
Under **Experience**, set level to 30, progress to 0.25 and total XP to 900.
Apply and run this command.

```text
/tm msg Alice %{health-percentage}%<nl>%{xp}/%{xp-required} · %{total-xp}
```

Expect `70%` and `28/112 · 900`. Later in playback, set health to 8.75,
level to 31 and progress to 0. Run the command again for `25%` and
`0/121 · 900`. Seek back or switch versions to compare both points.
[Timed Scenario edits](SCENARIOS.md#replay-player-placeholders) also
cover survival, identity, movement and location.

## Try integration responses

1. In **Configuration**, open `advanced.yml`, add or set
   `usingBungeeCord: true`, then **Save and reload**. With BungeeCord
   disabled, TitleManager uses the local player count for `%{online:lobby}`.
2. Select Alice and open **Integrations**. Enter `Guide` for the
   PlaceholderAPI rank, `81` for the Vault balance and `31` for the lobby
   count. Click **Apply**, then run the following command.

   ```text
   /tm msg Alice %hud_rank% %{balance}<nl>%{online:lobby}
   ```

3. Expect `Guide 81` above `31`. Join Bob and set his rank and balance to
   `Guest` and `7`. Send the same command to Bob. Expect `Guest 7` above
   the shared count of `31`.
4. Pause, change the lobby count and run another command. Switch versions
   or replay to inspect the messages before and after the edit.

Clearing a rank leaves the placeholder visible. Adding the first balance
or clearing the last one reloads TitleManager because it detects Vault on
startup. The [Kotlin scenario guide](SCENARIOS.md#simulate-integrations)
describes the available responses and fallbacks.

## Edit configuration and animations

The default directory is `testing/hud-simulation/build/viewer-config`. Gradle
clean removes it. To keep edits, use a dedicated directory outside the
build tree. Relative paths resolve from the repository root.

```sh
./gradlew --offline runViewer -PviewerConfig=local/titlemanager
```

The viewer adds missing plugin defaults on startup. Its initial
`advanced.yml` sets `usingConfig: false` to keep automatic join messages
out of the stream. **Configuration** opens the YAML and animation editor.
**Save and reload** tries the change before writing the file. Alternatively,
edit the files on disk and click **Reload**. Try adding
`animations/greeting.txt` with `[0;20;0]Welcome`, reloading and running
`/tm title msg Alice ${greeting}`.

The viewer copies root `*.yml` and `animations/*.txt` into a disposable
plugin directory. A successful reload records the file contents for future
commands. Earlier commands still use the files in effect when they ran.
A failed reload keeps the last working inputs for later commands.
Invalid external edits stay on disk for correction. If startup fails with
the supplied files, the viewer reports the error and tries defaults.

## Verify the browser sample

`./gradlew :testing:hud-simulation:prepareHudPreview` creates `docs/site/static/hud-preview/`.
Open its `index.html` directly or use `/hud-preview/` in the built docs. The docs build runs this task
and packages only the Viewer assets and a set of precomputed Viewer responses.
Each version gets a fresh run of the same [Scenario](src/main/kotlin/SamplePreview.kt)
with matching server and client. The shared browser client replays that version’s Packet stream.
No JVM or connection to a simulation service is needed for playback.

1. Open a clean tab. At tick 22 on 1.20.4, check Alice’s gold Ravenhold Title,
   “Welcome, Alice” subtitle, “Guide · 81 coins” Actionbar and Keep Sidebar row.
   Open **Player list** and look for the simulated lobby count of 31.
2. Select **Replay**, pause during the fade and switch to 1.8.8. The clock stays put
   and the Title packet ID changes from `0x63` to `0x45`. Choose Bob for his return to Harbor.
   Inspect **Environment** and **Integrations**. Settings are read-only.
3. Open a second tab. It starts independently at tick 22 with Alice. Disable networking in the
   browser after loading and repeat playback. The sample has no transfer or consent step
   because it accepts no user configuration and sends no playback data.

## Verify the downloadable Viewer

Build `./gradlew :testing:hud-simulation:bundleHudViewer` and extract the ZIP from
`build/distributions/` outside the repository. Run `sh Viewer.command --offline`
or `Viewer.bat --offline` with the build’s cached dependencies. The release includes the compiled
Viewer and plugin. The wrapper provisions server classes separately using the same definitions as
`runViewer`. First-time users need internet access during startup.

1. ZIP the contents of `skills/titlemanager-minecraft-config/examples/ravenhold/` at the archive root.
   Select **Import ZIP**. Leave consent unchecked and verify that no request goes to `/preview`.
2. Confirm local preview. Check the Sidebar and animated Player list, then switch versions at tick 22.
   Compare Alice’s first visit with Bob’s return. A second tab should start with the original sample.
3. Supply the same ZIP as a baseline for **Focused changes** and replace just the animation.
   Check its first frame, then import a malformed ZIP. Verify the last good Replay still works.
4. Choose **Edit files**, change the Sidebar title in `sidebar.yml` and switch to
   `animations/ravenhold.txt` to change both frames. Select **Apply and replay**. Review
   the Sidebar and open Player list at ticks 10 and 30. Try a broken YAML edit and cancel.
5. **Download ZIP** should still contain the last valid Sidebar and animation only. In a new
   tab, import the download over the same baseline and compare both ticks. Repeat in **Fresh**
   mode and check that the ZIP also includes the plugin defaults and unchanged inputs.

## Verify the simulation

Use JDK 25 and Node.js 26. Run this once with network access from the
repository root to resolve server artifacts, Kotlin toolchains and test
dependencies, run the suite and build the viewer.

```sh
./gradlew :testing:hud-simulation:test :testing:hud-client:jvmTest \
  :testing:hud-client:jsNodeTest :testing:hud-simulation:prepareViewer
```

[CI](../../.github/workflows/ci.yml) runs these checks alongside the plugin
and documentation build. Repeat the same matrix offline with the following
command. Each `--rerun` forces fresh tests even with unchanged inputs.

```sh
time ./gradlew --offline \
  :testing:hud-simulation:test --rerun \
  :testing:hud-client:jvmTest --rerun \
  :testing:hud-client:jsNodeTest --rerun
```

The [matrix](MATRIX.md) covers 32 matching targets, with 32 automatic and
34 forced routes. It checks all four surfaces, text limits, RGB fallback,
client state, malformed packets and [independent references](REFERENCES.md).
The [Kotlin scenario guide](SCENARIOS.md) shows how to add a test, control
virtual time and compare traces. [IntegrationScenarioTest](src/test/kotlin/IntegrationScenarioTest.kt)
changes rank, balance and lobby count at tick 9 and repeats the run.
[ViewerSessionTest](src/test/kotlin/ViewerSessionTest.kt) also changes
responses during playback and switches away and back.

On macOS ARM64 with Temurin 25.0.5.1, warm dependency caches and a
running Gradle daemon, the offline command took 28.64 s. It passed 86
simulation tests and 21 client tests on each of JVM and Kotlin/JS under
Node. No game or live server was running.

The unrelated site build and npm audit need network access. To check the
shipped plugin separately, run `./gradlew preparePluginReleaseJar`. This
copies the checked shadow jar to `build/release-assets/`. The build rejects
HUD client, simulator, MockBukkit, coroutine test and server classes there.

## Reproduce a packet mismatch

This [focused case](src/test/kotlin/ViewerSessionTest.kt) deliberately
compares two title commands. It catches the expected failure, then checks
the viewer's regenerated stream and client state. The test should pass.
Use an empty configuration directory for this example.

```sh
./gradlew --offline :testing:hud-simulation:test --tests ViewerSessionTest.reproduceTitleMismatch --rerun
./gradlew --offline runViewer '-Ptitle=World<nl>One' -PviewerConfig=testing/hud-simulation/build/mismatch
```

```text
/tm title msg Alice World<nl>One 1.8.8 (legacy-direct-nms-v1_8_R3) packet #3: expected tick 1 Alice 0x45 00072248656c6c6f22, got tick 1 Alice 0x45 000722576f726c6422
```

1. Choose **Minecraft 1.8.8**, **Automatic** and Alice. Drag the seek
   slider to the start, then click **+1 tick**. Check **Tick 1 · 0.050 s**.
2. Select Alice's **Title** packet after the roster and timing packets.
   The inspector includes the ID. Expect `45 00 07 22 57 6f 72 6c 64 22`
   for `World`. The control run with `'-Ptitle=Hello<nl>One'` gives
   `45 00 07 22 48 65 6c 6c 6f 22`.
3. Both titles have subtitle `One` and start at zero opacity. Step ten
   more ticks to see them halfway through the fade at tick 11, 0.550 s.
   Changing versions while paused keeps the elapsed time. Switch back to
   verify the original bytes.

For a regression, match the original configuration, roster, commands and
timed inputs. Use the same adapter and recipient. With lag or custom TPS,
use the recorded tick durations to find the elapsed time. A server tick
only corresponds to 50 ms at the default speed.

## Focus on an API title

The [Hello cases](src/test/kotlin/HelloScenarioTest.kt) use the public API
with no roster packets and a static title. Run one automatic route at a time.

```sh
./gradlew --offline :testing:hud-simulation:test --tests HelloScenarioTest.hello_1_8_8 --rerun
./gradlew --offline :testing:hud-simulation:test --tests HelloScenarioTest.hello_1_20_4 --rerun
```

Each calls `TitleManagerApi.showTitle` with `Hello`, an empty subtitle and
a duration of 2,500 ms. The plugin adds one second of stay, so Alice receives
timings (0, 70, 0), title and subtitle at tick 1. The title stays fully
visible through tick 70 and clears at tick 71. [TitleReferenceTest](src/test/kotlin/TitleReferenceTest.kt)
checks the diagnostics for missing evidence and a changed packet.

## Manual HUD checks

Try 854×480 at GUI scale 2 and 1280×720 at scale 3, then repeat across
the [version boundaries](MATRIX.md#feature-and-hud-boundaries).

- During a title fade, check centering, subtitle spacing, shadows and
  replacement. Send an [actionbar](#try-an-actionbar-during-a-title)
  and watch it fade above the hotbar without moving the title.
- [Open the player list](#inspect-the-player-list), add a long header
  and check wrapping, alignment and background. Try 21 players for two
  columns. Close the list, change the roster and reopen it.
- [Configure a sidebar](SIDEBAR.md#inspect-a-configured-sidebar). Check
  right-aligned scores, blank rows, row order and background. Shorten it
  and check that old rows disappear. Toggle it off and on.

The bundled regular and bold fonts approximate the HUD. Glyph widths,
line breaks and clipping can vary across game versions and resource packs.
These visual checks are manual.

## Inspect the player list

Click **Player list** to open or close the overlay. Choose **+ Join** to
add players. In **Environment**, change a ping, disconnect a player or raise
capacity to try more than 20 players. Closing the overlay keeps the roster,
header and footer current as playback continues.

To display a formatted greeting, save the following as `player-list.yml`
in **Configuration**. Then set `usingConfig: true` in `advanced.yml`,
save and step a few ticks. This also enables other configured features.

```yaml
header: |-
  &b&lWelcome

  &aHello %{name}
footer: '&e%{online} players online'
```

Give Alice `titlemanager.command.playerlist.toggle` in **Environment**,
choose **Run as** Alice and run `/tm playerlist toggle`. This switches
her configured header and footer off or back on. The roster stays visible.
See the [Kotlin scenario](SCENARIOS.md#include-the-player-list) and
[reference captures](REFERENCES.md#player-list) for details.
