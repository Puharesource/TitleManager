# Compose Minecraft platforms from capabilities

A server can support Titles without supporting Sidebars, and its best delivery mechanism can vary by feature. Publish a Minecraft platform SPI with small, independent contracts for player access, scheduling, events, display delivery, permissions and commands. An adapter implements the capabilities it supports and can keep working when a new feature is introduced.

## Prove the contracts on two platforms

Keep the interfaces that adapter authors implement explicitly experimental through 3.0.0. A simulated platform can exercise the contracts but cannot reveal every assumption about Bukkit's scheduler, player connections and lifecycle. Preserve [compatibility for types exposed through stable consumer APIs](0016-define-stable-consumer-and-extension-contracts.md).

Deliver [Minestom support](https://github.com/Puharesource/TitleManager/milestone/10) after 3.0.0 as a first-party library that a server embeds without Bukkit. Share Minecraft behaviour across adapters and keep connection binding, scheduling and delivery specific to each platform. Exercise the contracts on both Bukkit and Minestom before deciding which implementation interfaces to stabilise.

## Select delivery per feature

Minecraft libraries determine the intended HUD state and required transitions. A browser can draw that state directly. A server adapter handles target-specific conversion, thread access and delivery. Keep partial updates, necessary refreshes and the [final comparison after conversion](0009-suppress-redundant-packets-within-a-display-session.md) on the delivery path.

Prefer stable platform APIs when they satisfy the feature. A server can use its native Title API alongside a version-specific Sidebar adapter. Diagnostics identify the mechanism selected for each feature and explain the choice.

Retire a redundant adapter only after checking automatic selection, supported capabilities, fallbacks and independently verified packet behaviour on the affected versions. Preserve the reference packet sources even when the plugin no longer needs a direct adapter.

Expose support queries for the platform and the individual player. Distinguish full, degraded, unavailable and unknown support. A server that can show a Sidebar might have to include a custom value in the row text. Apply the [fallback and rejection rules](0003-group-minecraft-versions-by-behavior.md) even when a caller skips the query.

## Player access and scheduling

Keep the portable player reference small. Distinguish Player identity, Connection identity and Display session without requiring a JVM UUID. Supply additional data through providers and capabilities. Platform APIs can accept their native player objects directly.

Describe the resource an operation needs and let the host route player, world, global and background work. If a player moves between regions, use the execution context that currently owns the player. If they reconnect, discard pending delivery for the old connection. Recheck session ownership before sending or clearing.

## Verify the public contract

Keep a minimal in-memory implementation using the published contracts without Bukkit, Paper, NMS or a live server. Supply a reusable suite for platform authors covering lifecycle, replacement, capability reporting, fallback, execution ownership, connection isolation, cleanup, refreshes and redundant updates.

Use the in-memory platform to test Minecraft behaviour. Retain the [Bukkit simulation](0001-share-a-simulated-server-between-packet-tests-and-the-viewer.md) and [independent packet checks](0002-verify-packet-generation-independently-of-titlemanager.md) to verify actual adapter behaviour. Passing the contract suite alone cannot establish packet compatibility.

## Bukkit adapters retained for 3.0.0

Keep the legacy direct modules for the capabilities missing from their API fallbacks. Keep both modern direct modules while the [independent comparisons](../../testing/hud-simulation/MATRIX.md#publishing-capabilities) show different packet representations and update counts. The automatic selector continues to prefer the complete Bukkit API. Revisit removal when the affected versions have matching evidence for conversion, timing, partial updates and fallback behaviour.
