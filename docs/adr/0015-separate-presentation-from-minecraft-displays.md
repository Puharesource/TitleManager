# Separate reusable presentation features from Minecraft displays

Minecraft is TitleManager's primary product. Independent use of the presentation engine is a supported requirement. A game or website must be able to install the engine, supply its own content and time, and play an animation without a Minecraft dependency. Build Minecraft HUD behaviour on those libraries so a server plugin and a browser preview can share the same rules.

## Applications define their own displays

The presentation engine has no Minecraft dependencies or conventions. Another game can animate a message in its top-right corner without adopting Minecraft players, worlds, Sidebar scores or the 15-row limit. The game defines its own display and decides how to draw it. It need not implement a universal display interface. A developer who needs only gradient interpolation can use it without starting a runtime or loading configuration.

Put reusable effects such as shine, marquee, typewriter and gradient animation in the presentation engine. Both Minecraft and independent applications should call the same algorithms. The Minecraft libraries interpret animation files, tick timings, player placeholders and Minecraft formatting before supplying content and time to the engine.

Verify this boundary from [an external application](../../engine/animation/README.md#run-the-standalone-game) consuming staged artifacts. Check both the resolved dependencies and the frames it produces. A test inside the plugin can pass even when an external application would need server classes.

## Minecraft behaviour travels with the design

The Minecraft libraries own the meaning of a Sidebar, including [row order and score visibility](0010-preserve-sidebar-order-when-introducing-structured-rows.md). Given the same design, inputs, clocks and capabilities, a browser preview and a server should agree on which rows appear, their content and when they change. The browser draws them and the server delivers them to the player. A preview with sample inputs cannot verify live data providers or packet delivery.

[Website previews](0014-limit-website-previews-to-multiplatform-features.md) can adopt shared behaviour as it becomes available. This decision leaves whole-configuration validation and Scenario execution outside the website.

## The active Minecraft server owns the player's HUD

Run the plugin on the backend server, where it has access to gameplay events and player state. A proxy may coordinate Announcements or supply network information. The active backend decides what to show and owns the player's Display sessions. A standalone server must remain usable without a proxy.

Support new server platforms through adapters that describe their [capabilities](0003-group-minecraft-versions-by-behavior.md). Designing for a platform does not commit the 3.0.0 release to shipping its adapter.
