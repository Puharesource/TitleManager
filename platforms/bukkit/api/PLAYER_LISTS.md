# Player lists through the installed service

Use the [compile-only API and plugin dependency](../../../platforms/bukkit/titles/README.md#use-the-installed-service). Acquire the service in `onEnable`. Pass a current Bukkit player on the server thread. Each viewer has one header and footer above and below the roster, even when several plugins use the installed service.

```kotlin
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices

val lists = TitleManagerServices.requireFor(plugin).playerLists
val session = lists.show(player, header = "Welcome %{name}", footer = "Visible players %{safe-online}")
```

```java
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices;

var lists = TitleManagerServices.requireFor(plugin).getPlayerLists();
var session = lists.show(player, "Welcome %{name}", "Visible players %{safe-online}");
```

Use trusted templates. These strings accept legacy formatting, Placeholders and animations. An empty string clears its field. To remove both fields later, call `session.close()`. Closing the handle twice is safe. A later `show` starts a new session and closing the old handle leaves its replacement intact. Disabling the plugin or disconnecting the viewer releases its sessions and pending updates. On reconnect, use the new player object.

The existing `TitleManagerApi.setPlayerListHeaderAndFooter` shares this display. Its `clearPlayerListHeaderAndFooter` clears the current session on the supplied connection regardless of owner.

## Configuration and delivery

When loading `player-list.yml`, preserve the selected text format, the world's enabled flag, header, footer and `updateIntervalMilliseconds`. Keep the two sources separate. For example, an animation in the footer can advance while the header keeps the same viewer's name. A visibility event can change `%{safe-online}` for just one viewer. `%{online}` is the server count and `%{world-online}` is the population of the viewer's world.

The protocol writes the pair together, including clears. The adapter can reuse the unchanged field. With MiniMessage, component transports can preserve a custom font. Older clients can still read ordinary text. Configure `fontFallbacks` for custom glyphs and check `/tm diagnostics` for the selected route and formatting warnings. A pack failure can change one viewer's effective text even if the source stays the same.

[Field scenarios](../../../testing/hud-simulation/src/test/kotlin/PlayerListFieldsTest.kt) measure steady state, visibility, world changes and a shared animation. [Packet fixtures](../../../testing/hud-simulation/src/test/kotlin/PlayerListDeliveryTest.kt) and [Viewer replay](../../../testing/hud-simulation/src/test/kotlin/ViewerSessionTest.kt) check the automatic and forced paths. [Installed service scenarios](../../../testing/hud-simulation/src/test/kotlin/InstalledPlayerListOwnerTest.kt) cover ownership, disconnection and delayed writes.
