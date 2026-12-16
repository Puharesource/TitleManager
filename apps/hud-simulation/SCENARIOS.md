# Timed title scenarios

Run the [scenario tests](src/test/kotlin/ScenarioTest.kt) from the repository root
after the initial dependency and toolchain downloads.

```sh
./gradlew --offline :apps:hud-simulation:test --tests '*ScenarioTest'
```

Each scenario starts a new server and loads the plugin with its real command
registration. The default configuration sets `usingConfig: false` so automatic
join features do not add unrelated messages. The plugin API and commands
remain available.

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
  the virtual clock by 50 ms per tick, runs the Bukkit scheduler, then drains
  continuations. The clock starts at the Unix epoch in UTC. A combined title
  and subtitle need one main-thread handoff. A title alone can take two ticks
  because the plugin sends its timings and text separately.
- `packets(name)` returns ordered packet IDs and payload bytes. `decoded(name)`
  exposes title fields. Each `client(name)` call reconstructs client state at
  the current tick. The returned trace records all recipients before shutdown.
  `assertMatches` reports the first differing packet and includes its tick,
  recipient, ID and hex payload. Assertions inside a scenario include the
  version, selected adapter and tick.
- Set `adapter` to a compatible override from the [matrix](MATRIX.md). Pass
  `dataDirectory` to load YAML and `animations/*.txt` from a local directory.
  Missing defaults are copied back. SQLite data stays in the disposable
  MockBukkit folder. Player IDs derive from names, the update client returns
  no releases and the unshaded plugin disables metrics.

The [reference packets](REFERENCES.md) cover the static title, which keeps
the existing extra second of stay. Timed titles with fades preserve the three
phases. The API clears both lines by sending empty strings. The shared client
also handles protocol clear and reset packets. Reset restores 10, 70 and 20
ticks. See the [client tests](../../modules/hud-client/src/commonTest/kotlin/dev/tarkan/titlemanager/hud/TitleTimingTest.kt)
for examples.
