# Timed HUD scenarios

Run the [scenario tests](src/test/kotlin/ScenarioTest.kt) from the repository root
after the initial dependency and toolchain downloads.

```sh
./gradlew --offline :testing:hud-simulation:test --tests '*ScenarioTest'
```

Each `scenario` starts a fresh simulated server and loads the plugin with its real command
registration. The default configuration sets `usingConfig: false` so automatic
join features do not add unrelated messages. The plugin API and commands
remain available.

For an independent check, use `serverScenario("1.20.4") { ... }` to join a
player and call Bukkit methods directly. This starts the same simulated
server without loading TitleManager or selecting a runtime adapter. See
[TitleReferenceTest](src/test/kotlin/TitleReferenceTest.kt) and
[SidebarReferenceTest](src/test/kotlin/SidebarReferenceTest.kt).

```kotlin
fun welcome() = scenario("1.20.4") {
    join("Alice")
    join("Bob")
    command("tm msg -fadein=4 -stay=2 -fadeout=6 Alice Hello<nl>Hi")
    advanceTo(3)
    assertEquals(0.5, client("Alice").opacity)
    assertEquals("Hi", client("Alice").subtitle)
    assertEquals(TitlePacket.Times(4, 2, 6), decoded("Alice").first())
    assertEquals(emptyList(), packets("Bob"))
    advanceTo(72_000)
}

val expected = welcome()
welcome().assertMatches(expected)
```

- `command` uses the console by default. Pass a joined player as the second
  argument to exercise their permissions. `api` is the installed service bound to a simulated caller named `Viewer`.
- `advanceTo` takes an absolute tick. It drains pending coroutine work, advances
  the virtual clock (50 ms per tick by default), runs the Bukkit scheduler,
  then drains continuations. An uncaught plugin job failure interrupts
  `advanceTo` with the version, adapter, tick and underlying error.
  The clock starts at the Unix epoch in UTC.
  A combined title and subtitle need one main-thread handoff. A title alone
  can take two ticks because the plugin sends timings and text separately.
- `packets(name)` returns ordered packet IDs and payload bytes. `decoded(name)`
  exposes typed packets for all four surfaces. Each `client(name)` call
  reconstructs client state at the current tick. The returned trace records
  all recipients before shutdown.
- `assertMatches` compares packet order, tick durations and the final tick.
  It shows the tick, recipient, ID and hex payload of the first differing
  packet. Pass `action = commandLine` to include the triggering command
  in the [failure report](README.md#reproduce-a-packet-mismatch). Assertions
  inside a scenario include the version, selected adapter and tick.
- Set `adapter` to a compatible override from the [matrix](MATRIX.md). Pass
  `dataDirectory` to load YAML and `animations/*.txt` from a local directory.
  Missing defaults are copied back. SQLite data stays in the disposable
  MockBukkit folder. Player IDs default to a UUID derived from the name, the update client returns
  no releases and the unshaded plugin disables metrics.

The [reference packets](REFERENCES.md) cover the static API title, which
keeps one second of animation overlap. Message and broadcast commands
preserve explicit timing even with both fades at zero. For example,
`/tm msg -fadein=0 -stay=2 -fadeout=0 Alice Hello<nl>Hi` sends 0, 2 and 0 ticks.
The API clears both lines by sending empty strings. The shared client
also handles protocol clear and reset packets. Reset restores 10, 70 and 20
ticks. See the [client tests](../../testing/hud-client/src/commonTest/kotlin/dev/tarkan/titlemanager/hud/TitleTimingTest.kt)
for examples.

## Capture a private Scenario

Run this one-time setup from the repository root with Java 25 and Bun. It
installs the browser locally, provisions the simulation dependencies and
checks the independent [Title references](REFERENCES.md).

```sh
(cd website && bun install --frozen-lockfile && bunx playwright install chromium)
./gradlew :testing:hud-simulation:test --tests '*HudCaptureTest' --tests '*TitleReferenceTest'
```

For a local capture, supply a design directory, [Scenario](capture/two-players.json),
online recipient, server version, client version, absolute server tick and
**new** output directory. Its parent must exist. Use a matching [version
pair](MATRIX.md). The simulator does not translate protocols.

```sh
sample=testing/hud-simulation/capture
out=$(mktemp -d)
bun website/capture.ts "$sample/design" "$sample/two-players.json" Alice 1.20.4 1.20.4 7 "$out/alice"
bun website/capture.ts "$sample/design" "$sample/two-players.json" Bob   1.20.4 1.20.4 7 "$out/bob"
```

The sample sends two commands at tick 4. At tick 5, Alice receives “Hello”
and Bob receives “World”. At tick 7 both Titles have 50% opacity. Each run
starts fresh and includes every step through the selected tick. Inspect
the files in each directory together.

- `frame.png` is a simulated website frame at 1280 × 720, scale 1, reduced
  motion, with the valley background, local sample skins and bundled fonts.
  Private resource packs and live skins are unavailable.
- `frame.json` contains the selected Kotlin Client state used to draw the HUD.
- `packets.json` contains all recipients' ordered packets with decimal IDs,
  hex payloads, server ticks, tick durations, connection boundaries, the
  selected adapter and command feedback. The screenshot alone cannot prove
  delivery.
- `diagnostics.json` contains the [offline validator](../../docs/offline-validation.md)
  report and any simulation warnings. An invalid design returns a nonzero
  status and leaves only this report. Use `bun website/verify-capture.ts`
  to repeat both captures and check a missing-animation failure.

The design supplies root YAML and `animations/*.txt`. Missing defaults are
generated in a disposable copy. Use an empty directory for a fresh installation.
Keep private inputs and outputs outside published directories. Captures use
offline Gradle and a headless, offline Chromium page with local requests
fulfilled in memory. The command starts no web server and keeps these
files on your machine. Only attach captures made with safe sample data.

In the Scenario JSON, list `steps` in tick order. Each step specifies `tick`
and either a TitleManager `command` (optional player `sender`, otherwise
console) or a `change` with the fields of an [EnvironmentInput](src/main/kotlin/Environment.kt).
Change types include `join`, `disconnect`, `player`, `server` and
[integrations](src/main/kotlin/SimulatedIntegrations.kt). For example,
`{"tick":2,"change":{"type":"player","name":"Alice","health":8}}` sets
Alice's health. The optional top-level `playerListOpen` defaults to false.
Set `integrations`, `welcomeSeed` or `welcomeVariant` to control initial
provider responses and Welcome selection.

## Measure HUD work

Use [WorkScenarioTest](src/test/kotlin/WorkScenarioTest.kt) to compare initial
delivery with later ticks. Both ends of the interval are inclusive. Omit
any filter to include all ticks, players or displays.

```kotlin
val trace = scenario("1.20.4") {
    api.playerLists.show(join("Alice"), "Hello", "")
    advanceTo(1200)
}
val initial = trace.work(0L..1, "Alice", Display.PLAYER_LIST)
assertEquals(HudWork(), trace.work(2L..1200))
```

- A render formats one text field. A lookup evaluates a built-in variable
  (including Vault) or calls a simulated PlaceholderAPI expansion. Unchanged
  results count as lookups even when the field needs no new formatting.
  Shared built-in reads (initial values, event-driven reads and periodic
  polls) count as `SAMPLE` operations in the unfiltered lookup total. They
  belong to no one display session, so player and display filters exclude
  them. The separate `formats` count records lazy formatting once, in the
  first session to consume a new snapshot. For example, two display names
  read every second for two seconds add four lookups and zero formats
  if neither changes.
  [ExternalRefreshScenarioTest](src/test/kotlin/ExternalRefreshScenarioTest.kt)
  covers timed changes, override intervals, reloads and provider costs.
- `preparedFrames` counts raw frames built for reusable loops in persistent
  fields. It counts every frame in the cycle on first use, including frames
  used later and repeated text. A loop inside personalized text can reuse
  these frames even when every recipient still needs a separate render.
- A conversion parses one rendered field into a component or passes a Sidebar
  heading or row to the version adapter for conversion.
- Scheduled work counts distinct simulated instants when each display session
  runs, including initial work, timers and main-thread delivery. Work for the
  same session at the same instant counts once. A timer reached while advancing
  to a tick belongs to that tick.
- Packets include the selected recipients' entire matching stream, including
  roster updates when enabled. Bytes include the VarInt packet ID and payload
  before framing and compression.

`pendingHandoffs()` counts HUD operations admitted for the next Bukkit
callback. It excludes a batch already being processed. Unlike
`pendingPluginTasks()`, it counts operations within a batch. Up to 2,048
can run per batch. Additional producers suspend within their sessions
until capacity is available. Replacing a display cancels its waiter or
removes its queued operation. [BukkitHandoffTest](src/test/kotlin/BukkitHandoffTest.kt)
exercises both paths and checks that other requests still arrive.

Inspect `trace.operations` for the tick, player and display behind each work
count. For packet order and timed Client state, use `trace.packets` and
`client(name)`. These counts measure simulated operations, not live CPU time.

The fixed-field Scenario advances one minute per tick for 50 simulated days,
crossing the unsigned 32-bit millisecond range. It checks both Player list
fields, a Sidebar heading and repeated and blank rows. After delivery, all
work counters stay at zero, even after the players leave. A separate
Scenario checks that an animation beside a fixed field renders only the
changing field. Timed messages still use their own refresh and expiry rules.

Within a configuration, the first display to use a fixed source string
records its render. Other recipients, rows or displays can reuse that
formatted string. Every display session still owns its delivery state.
Changing worlds reapplies the affected player's displays. Successful reload
starts a fresh set of shared strings. Text supplied only by the API stays
outside this fixed-text cache.

[SharedAnimationTest](src/test/kotlin/SharedAnimationTest.kt) runs a two-frame
file in four fields for one and ten players. Each run prepares two frames
and formats each once over three deliveries per field. Reuse requires the
same source and configuration. Each session starts at its own first frame.
The last active display releases the loop, including any API-supplied text.
A successful reload starts a fresh registry. The test also checks recipient
names, worlds, external ranks, different colors and staggered starts.

### Measure an installed Countdown

[InstalledCountdownTest](src/test/kotlin/InstalledCountdownTest.kt) counts
`COUNTDOWN_PULSE` and `COUNTDOWN` in `trace.operations` separately from
display sessions. A pulse checks the shared clocks. A Countdown wake-up
samples one due timeline, regardless of viewer count. Two viewers following
the same sixty-tick timer on Paper need just three pulses and three wake-ups,
at ticks 20, 40 and 60. The test compares the Title packets and bytes with
direct server sends, then checks that completion stops the work.

Elapsed and absolute timers share a check every server tick to catch stalls.
Servers without a tick counter also need that check to count ticks. Pausing
or cancelling the last running timer stops the shared task.

## Reproduce an animation stall

[AnimationStallTest](src/test/kotlin/AnimationStallTest.kt) exercises two
kinds of delay. By default, `timing(lagMillis = 400)` adds 400 ms to each
Bukkit tick while background timers keep running. With
`scenario("1.20.4", pauseWorkersDuringLag = true)`, workers due during the
slow tick resume together at its end. Call `timing(lagMillis = 0)` to
restore normal ticks.

The three-frame Player list loop starts at 0 ms. After a normal tick and
one slow tick the clock reads 500 ms, so the Client should see Pink.
Adding 99 more 600 ms loops to the delay must still produce a single
packet. The test counts both the frame prepared before the handoff and
the correction prepared on recovery. It also checks the next Blue frame
against the original start time.

## Reproduce a welcome message

Use the [environment scenarios](src/test/kotlin/EnvironmentTest.kt) to try
the production welcome listener with a temporary configuration directory.
To show just the welcome title, set `usingConfig: true` in `advanced.yml`
and `enabled: false` in `player-list.yml`, `sidebar.yml` and
`welcome-actionbar.yml`. Also disable `firstJoin.enabled` in
`welcome-actionbar.yml` as [shown here](SIDEBAR.md#inspect-a-configured-sidebar).
Save this as `welcome-title.yml`.

```yaml
title: 'Back %{name}'
subtitle: '%{online} online'
delay: 0ms
firstJoin:
  title: 'First %{name}'
  subtitle: '%{world}'
  delay: 0ms
worlds:
  island:
    title: '%{nick} in %{world}'
    subtitle: '%{ping} ms'
    delay: 0ms
```

With those files in `folder`, the same inputs can drive a fresh server
on any [delivery target](MATRIX.md).

```kotlin
fun welcome() = scenario("1.20.4", folder) {
    join("Alice")
    join("Bob", returning = true)
    advanceTo(2)
    assertEquals("First Alice", client("Alice").title)
    assertEquals("Back Bob", client("Bob").title)
    at(3, EnvironmentInput.Player("Alice", displayName = "Ace", ping = 33, world = "island"))
    advanceTo(5)
    assertEquals("Ace in island", client("Alice").title)
    assertEquals("33 ms", client("Alice").subtitle)
    disconnect("Alice")
    join("Alice")
    advanceTo(7)
    assertEquals("Back Alice", client("Alice").title)
}

welcome().assertMatches(welcome())
```

- A new name defaults to a first join. Rejoining after a disconnect starts a
  fresh client and triggers a returning join. Override either with `returning`.
  Use `updatePlayer` to set the display name, health, ping and permission grants.
  To change more inputs together, use a timed player edit as shown below.
- `capacity(80)` changes `%{max}` from its default of 20. Joins and disconnects
  change `%{online}`. Moving with `changeWorld` also affects `%{world-online}`.
- `worldTime("island", 6000)` sets the world's current tick. Time advances once
  per server tick and wraps at 24000. `serverTime(Instant.parse("2024-06-01T12:00:00Z"))`
  sets the UTC clock without changing elapsed time or pending delays.
- `timing(tps = 10, lagMillis = 25)` reports 10 TPS to the plugin and advances
  UTC, asynchronous work and the client by 125 ms per server tick. The base
  interval is 1000 ms divided by TPS, rounded to the nearest millisecond.
  Lag adds a fixed delay to every tick until changed. Clients run at 20 ticks
  per second throughout. Inspect `environment()` for the current snapshot.

## Replay player placeholders

Use the same inputs as local capture. An edit changes only the supplied fields.
The plugin reads the simulated Bukkit player and derives related values on
the next display refresh. For example, put
`header: '%{health-percentage}% %{xp}/%{xp-required} %{total-xp}'`
in `player-list.yml` with `usingConfig: true` in `advanced.yml`.

```kotlin
scenario("1.20.4", folder) {
    join("Alice")
    at(0, EnvironmentInput.Player("Alice", health = 24.5, maxHealth = 35.0,
        level = 30, xpProgress = 0.25f, totalXp = 900))
    advanceTo(25)
    fun header() = client("Alice").apply { playerListOpen = true }.playerList!!.header
    assertEquals("70% 28/112 900", header())

    at(30, EnvironmentInput.Player("Alice", health = 8.75, level = 31, xpProgress = 0f))
    advanceTo(60)
    assertEquals("25% 0/121 900", header())
}
```

- Set `absorption` separately from health. Set `food`, `saturation`,
  `exhaustion`, `air` and `maxAir` to simulate hunger and submersion.
  Air uses ticks. Negative air displays as zero.
- Set `gamemode`, `locale`, `flying`, `swimming`, `sprinting`, `sneaking`
  and `op` independently. Changing `uuid` starts a fresh connection.
  Rejoining by name reuses the chosen UUID and resets player attributes.
- Set `world`, `x`, `y`, `z`, `yaw` and `pitch` together to teleport.
  A `biome` such as `dark_forest` applies at the destination block or
  the entire column on older targets. The `dimension` applies to everyone
  in that world. Use `overworld`, `nether` or `the_end`.

## Simulate integrations

Set `usingBungeeCord: true` in the scenario folder's `advanced.yml` to
receive the lobby count. The [integration tests](src/test/kotlin/IntegrationScenarioTest.kt)
run entirely in memory with local plugin files.

```kotlin
val initial = IntegrationResponses(
    balances = mapOf("Alice" to 81.0, "Bob" to 7.0),
    ranks = mapOf("Alice" to "Guide", "Bob" to "Guest"),
    lobbyCount = 31
)
fun run() = scenario("1.20.4", folder, integrations = initial) {
    join("Alice")
    join("Bob")
    val message = "tm msg Alice %hud_rank% %{balance}<nl>%{online:lobby}"
    command(message)
    advanceTo(2)
    assertEquals("Guide 81", client("Alice").title)
    at(199, initial.copy(lobbyCount = 70))
    advanceTo(201)
    command(message)
    advanceTo(203)
    assertEquals("70", client("Alice").subtitle)
}
run().assertMatches(run())
```

Each timed input replaces all responses. Use `copy` to keep unchanged
values. Player names match exactly.

- PlaceholderAPI's percent parser uses a local `hud` expansion. Unset ranks
  and unknown placeholders remain literal.
- A Bukkit service supplies Vault balances. TitleManager formats the values
  using `placeholder.yml`. A missing account returns zero. Setting `balances`
  to `null` removes the economy service and produces `no-econ`. Changing
  service availability triggers a TitleManager reload.
- The simulated proxy answers `GetServer`, `GetServers` and `PlayerCount` for
  `lobby` through one online player. Omit `lobbyCount` or set it to `null` to
  withhold replies. Supply a count later to deliver a delayed response.
  Changing a confirmed count takes effect at the next 200-tick poll. A
  confirmed zero is distinct from a missing response.

Run `./gradlew :testing:hud-simulation:test --tests '*IntegrationScenarioTest.BungeeCord*'`
to check the proxy requests and the resulting Titles. Two players share
three requests for one responding server. A missing proxy receives two
requests per poll. With no players or the integration off, the request count
stays unchanged. The expiry Scenario checks the previous values at tick 203
and the fallback at tick 403 after a missed refresh.

### Compare placeholder refresh cost

Run the following check from the repository root.

```sh
./gradlew :testing:hud-simulation:test --tests '*IntegrationScenarioTest.account refresh*'
```

The test measures provider calls and outgoing Player list updates on 1.20.4.
It starts 16 viewers with rank `senior_builder` and balance `1234.565`,
takes a baseline after tick 5 and changes one balance at tick 9. Five
refreshes run through tick 105. The [account aliases](../../skills/titlemanager-minecraft-config/examples/account/placeholder.yml)
combine a rank and localized balance.

| Player list workload | Vault calls before sharing | Vault calls now | PlaceholderAPI calls | Header/footer updates |
| --- | ---: | ---: | ---: | ---: |
| One balance and one rank | 80 | 80 | 80 | 1 |
| Three copies of the account alias | 240 | 80 | 80 | 1 |
| Named, compact and rounded balances with three rank formats | 240 | 80 | 80 | 1 |

The test requires one lookup per player per provider each refresh. Only
the changed viewer receives an update. These counts exclude initial
delivery and avoid machine-dependent timing thresholds. They measure
provider and packet load, leaving CPU time for formatting unmeasured.

## Include the player list

Set `roster = true` on a [verified simulation target](MATRIX.md) to include player info packets for
joins, ping changes and disconnects. Local capture always enables this option.
The default Kotlin scenario omits those server-generated packets to keep
plugin-only traces focused. Header and footer packets are captured in either case.

```kotlin
scenario("1.20.4", roster = true) {
    val alice = join("Alice")
    join("Bob")
    api.playerLists.show(alice, "&aHello\n\nAlice", "&lBye")
    advanceTo(2)
    val hud = client("Alice")
    hud.playerListOpen = true
    assertEquals("§aHello\n\nAlice", hud.playerList!!.header)
    assertEquals(listOf("Alice", "Bob"), hud.playerList!!.columns.single().map { it.name })
}
```

The overlay initially stays closed. Closing it retains the client state
and packets received while hidden apply normally. The roster uses offline
survival profiles sorted by account name, with up to 80 visible players
and 20 rows per column. Change capacity before adding more than 20 players.

## Optional update checks

[UpdateScenarioTest](src/test/kotlin/UpdateScenarioTest.kt) enables checks after a static
Player list has settled, holds one request off the server thread, reloads the same
settings three times and simulates a timeout. Alice keeps the same header and ticks
6–105 have zero HUD work. The plugin tests use a loopback HTTP server for a stalled
body and an unavailable index. No test needs the public release endpoint.

```sh
./gradlew --offline :apps:bukkit-plugin:test --tests UpdateServiceTest --tests ReleaseIndexClientTest --tests TitleManagerPluginUpdateTest
./gradlew --offline :testing:hud-simulation:test --tests '*UpdateScenarioTest'
```
