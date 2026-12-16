# Verify one title on 1.8.8 and 1.20.4

Use the repository's JDK 25 and Node.js setup. From the repository root, run
either example to open both matching server and client pairs side by side.

```sh
./gradlew runViewer
./gradlew runViewer -Ptitle=World
```

The first run sends `Hello`. The second sends `World` through a new plugin instance
on each version. The JVM prints the received titles. Open
`apps/hud-simulation/build/viewer/index.html` manually when using
`-PopenViewer=false` or running without a desktop. The browser reads the
ordered packets in the adjacent `traces.js` and decodes the title locally.
Each row shows the server tick, recipient, packet ID and payload in hex.

Run the server scenarios and both builds of the shared client tests together.
After Gradle has downloaded the dependencies and toolchains, use `--offline`
for both the checks and the viewer.

```sh
./gradlew :apps:hud-simulation:test :modules:hud-client:jvmTest :modules:hud-client:jsNodeTest
```

## What this verifies

MockBukkit loads the unshaded plugin with defaults. Each server reports its
Bukkit version and CraftBukkit package so production adapter selection runs
unchanged. The scenario invokes `TitleManagerApi.showTitle` for Alice with a
2,500 ms static title and an empty subtitle. TitleManager adds 1,000 ms of
stay time, giving 0, 70 and 0 ticks. The simulator waits for the asynchronous
handoff to the main thread, advances one server tick and records the delivery.
The player is a standalone fixture, so no join listeners run.

- On 1.8.8 the selected `legacy-direct-nms-v1_8_R3` adapter constructs real
  Spigot packets. Simulated CraftPlayer, EntityPlayer and PlayerConnection
  objects capture sends using Spigot's own protocol registry and packet writers.
- On 1.20.4 the selected `bukkit-api` adapter calls the player's five-argument
  `sendTitle`. The simulator reproduces CraftPlayer's dispatch order and
  null checks. Paper's own CraftChatMessage conversion, packet constructors,
  protocol registry and writers run in an isolated class loader with 1.20.4
  dependencies. Paper bootstrap initializes registries in memory.

The [reference packets](REFERENCES.md) document independent checks of both
paths. Compare each test's expected and actual hex in order, starting with
the one-byte packet ID. The simulator omits network framing and compression.

This example covers one plain title, with no styling, supplementary Unicode
characters or gameplay. The shared client validates the subtitle shape and
timing length but only displays the title. It does not simulate fades,
expiration or a general-purpose clock. The simulator and viewer are separate
from the shipped plugin and the animation playground.
