# Timed HUD scenarios

Run the [scenario tests](src/test/kotlin/ScenarioTest.kt) from the repository root
after the initial dependency and toolchain downloads.

```sh
./gradlew --offline :apps:hud-simulation:test --tests '*ScenarioTest'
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
    val alice = join("Alice")
    join("Bob")
    command("tm msg -fadein=4 -stay=2 -fadeout=6 Alice Hello<nl>Hi")
    advanceTo(3)
    assertEquals(0.5, client("Alice").opacity)
    assertEquals("Hi", client("Alice").subtitle)
    assertEquals(TitlePacket.Times(4, 2, 6), decoded("Alice").first())
    assertEquals(emptyList(), packets("Bob"))
    api.clearTitle(alice)
    advanceTo(72_000)
}

val expected = welcome()
welcome().assertMatches(expected)
```

- `command` uses the console by default. Pass a joined player as the second
  argument to exercise their permissions. `api` is the registered TitleManager API.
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
ticks. See the [client tests](../../modules/hud-client/src/commonTest/kotlin/dev/tarkan/titlemanager/hud/TitleTimingTest.kt)
for examples.

## Reproduce a welcome message

Use the [environment scenarios](src/test/kotlin/EnvironmentTest.kt) to try
the production welcome listener with a temporary configuration directory.
To show just the welcome title, set `usingConfig: true` in `advanced.yml`
and `enabled: false` in `player-list.yml`, `scoreboard.yml` and
`welcome-actionbar.yml`. Also disable `firstJoin.enabled` in
`welcome-actionbar.yml` as [shown here](SIDEBAR.md#inspect-a-configured-sidebar).
Save this as `welcome-title.yml`.

```yaml
title: 'Back %{name}'
subtitle: '%{online} online'
delayMilliseconds: 0
firstJoin:
  title: 'First %{name}'
  subtitle: '%{world}'
  delayMilliseconds: 0
worlds:
  island:
    title: '%{nick} in %{world}'
    subtitle: '%{ping} ms'
    delayMilliseconds: 0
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

Use the same inputs as the Viewer. An edit changes only the supplied fields.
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
    at(9, initial.copy(lobbyCount = 70))
    command(message)
    advanceTo(10)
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
- Bukkit delivers a BungeeCord `PlayerCount` response for `lobby` through an
  online player on join, reload or response change. A missing server counts
  as zero. The simulation requires no live proxy or expansion downloads.

### Compare placeholder refresh cost

Run the following check from the repository root.

```sh
./gradlew :apps:hud-simulation:test --tests '*IntegrationScenarioTest.account refresh*'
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

Set `roster = true` on a [verified viewer target](MATRIX.md) to include player info packets for
joins, ping changes and disconnects. The viewer always enables this option.
The default Kotlin scenario omits those server-generated packets to keep
plugin-only traces focused. Header and footer packets are captured in either case.

```kotlin
scenario("1.20.4", roster = true) {
    val alice = join("Alice")
    join("Bob")
    api.setPlayerListHeaderAndFooter(alice, "&aHello\n\nAlice", "&lBye")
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
