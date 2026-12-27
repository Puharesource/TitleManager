# Separate reusable presentation features from Minecraft displays

Web and native applications should be able to use TitleManager's text, animations, placeholders and timing independently of Minecraft. Organize these features as independently usable libraries. Build Minecraft HUD behaviour on those libraries so a server plugin and a browser preview can share the same rules.

## Applications define their own displays

The presentation engine has no Minecraft dependencies or conventions. Another game can animate a message in its top-right corner without adopting Minecraft players, worlds, Sidebar scores or the 15-row limit. The game defines its own display and decides how to draw it. It need not implement a universal display interface. A developer who needs only gradient interpolation can use it without starting a runtime or loading configuration.

## Minecraft behaviour travels with the design

The Minecraft libraries own the meaning of a Sidebar, including [row order and score visibility](0010-preserve-sidebar-order-when-introducing-structured-rows.md). Given the same design, inputs, clocks and capabilities, a browser preview and a server should agree on which rows appear, their content and when they change. The browser draws them and the server delivers them to the player. A preview with sample inputs cannot verify live data providers or packet delivery.

[Website previews](0014-limit-website-previews-to-multiplatform-features.md) can adopt shared behaviour as it becomes available. This decision leaves whole-configuration validation and Scenario execution outside the website.

## The active Minecraft server owns the player's HUD

Run the plugin on the backend server, where it has access to gameplay events and player state. A proxy may coordinate Announcements or supply network information. The active backend decides what to show and owns the player's Display sessions. A standalone server must remain usable without a proxy.

Support new server platforms through adapters that describe their [capabilities](0003-group-minecraft-versions-by-behavior.md). Designing for a platform does not commit the 3.0.0 release to shipping its adapter.
