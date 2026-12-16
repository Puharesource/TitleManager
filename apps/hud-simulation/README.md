# Inspect TitleManager packets locally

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

The default directory is `apps/hud-simulation/build/viewer-config`. Gradle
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

## Verify the simulation

```sh
./gradlew --offline :apps:hud-simulation:test :modules:hud-client:jvmTest :modules:hud-client:jsNodeTest
```

Read the [Kotlin scenario guide](SCENARIOS.md), [target matrix](MATRIX.md)
and [reference packets](REFERENCES.md) for virtual time, adapter overrides
and independent checks. The simulated server and viewer are separate from
the shipped plugin and documentation playground.

## Repeat the CI title check

Run `./gradlew :apps:hud-simulation:test` once to populate the Gradle cache.
CI runs the same tests during `check`, then repeats the two required
[Hello cases](src/test/kotlin/HelloScenarioTest.kt) with this command.

```sh
time ./gradlew --offline :apps:hud-simulation:test --tests HelloScenarioTest --rerun
```

Use either command to focus on one automatic route. The test names and
expected adapters are fixed independently of the available targets.
`--rerun` forces a fresh test run even when the inputs are unchanged.

```sh
./gradlew --offline :apps:hud-simulation:test --tests HelloScenarioTest.hello_1_8_8 --rerun
./gradlew --offline :apps:hud-simulation:test --tests HelloScenarioTest.hello_1_20_4 --rerun
```

Each run calls `TitleManagerApi.showTitle` for Alice with `Hello`, an empty
subtitle and a static duration of 2,500 ms. TitleManager adds a second of
stay time, giving 0, 70 and 0 ticks for fade-in, stay and fade-out.
The check compares the server build, protocol, selected adapter and every
packet against the [reference packets](REFERENCES.md). It expects timings,
title and subtitle in that order for Alice at tick 1. The client must display
`Hello` at full opacity with an empty subtitle, retain the title through
tick 70 and clear it at tick 71.

The [diagnostic tests](src/test/kotlin/TitleReferenceTest.kt) omit the
reference and send `World` instead of `Hello` in separate runs. Run them with
`--tests TitleReferenceTest`. A failure identifies the target, adapter,
action and tick. For example, a changed title produces the first difference
below. The bytes after the packet ID are the payload.

```text
showTitle(Hello) 1.8.8 (legacy-direct-nms-v1_8_R3) packet #2: expected tick 1 Alice 0x45 00072248656c6c6f22, got tick 1 Alice 0x45 000722576f726c6422
```

Two local runs on macOS ARM64 with JDK 25 took 11.60 s and 8.32 s including
Gradle startup (2.44 s and 2.57 s in the test suite). Both used
`--no-daemon` and a sandbox blocking outbound IP connections except loopback.
The scenarios advance virtual time without sleeps, a game or a live server.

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
