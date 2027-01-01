# Share the simulated Minecraft client across JVM and browser

> [ADR 0029](0029-use-the-website-for-hud-previews-and-automate-verification.md) moves rendering to the website and retains the shared client for automated verification.

Separate implementations could make a passing test disagree with the viewer about what a player sees. Use Kotlin Multiplatform to share the packet decoder and client state transitions between JVM tests and the local browser viewer. Both consume serialized Minecraft packets with timing information, and the browser draws the resulting HUD.

## Consequences

The Kotlin testing DSL exposes the raw bytes, decoded packets and resulting client state. Tests can distinguish a malformed packet from a valid update that leaves stale sidebar rows visible. The viewer can inspect the same packets without teaching the browser how TitleManager constructs a sidebar.
