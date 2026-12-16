# Share the simulated Minecraft client across JVM and browser

Separate implementations could make a passing test disagree with the viewer about what a player sees. Use Kotlin Multiplatform to share the packet decoder and client state transitions between JVM tests and the local browser viewer. Both consume serialized Minecraft packets with timing information, and the browser draws the resulting HUD.

## Consequences

The Kotlin testing DSL exposes the raw bytes, decoded packets and resulting client state. Tests can distinguish a malformed packet from a valid update that leaves stale sidebar rows visible. The viewer can inspect the same packets without teaching the browser how TitleManager constructs a sidebar.
