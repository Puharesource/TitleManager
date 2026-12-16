# TitleManager

TitleManager controls the messages and information a player sees on their Minecraft screen.

## Language

### Player display

**HUD**:
The heads-up display over the game world. TitleManager controls the **Title**, **Actionbar**, **Player list** header and footer, and **Sidebar**.

**Title**:
A timed message in the center of the screen. It can include a smaller subtitle beneath the main text.

**Actionbar**:
A short message above the player's hotbar.

**Player list**:
The overlay a player opens to see who is online. TitleManager supplies the header above the player names and the footer below them.
_Avoid_: Tab list

**Sidebar**:
The scoreboard displayed on the right of the screen, with a heading and up to 15 visible rows.
_Avoid_: Scoreboard when referring to the sidebar alone

**Display session**:
One application of a **Title**, **Actionbar**, **Player list** header and footer, or **Sidebar** for a player. A replacement starts a new session even if the text is identical, and closing the old session leaves the replacement intact.

### Compatibility

**Server version**:
The Minecraft release running TitleManager. It determines which features TitleManager can use to send an update.

**Client version**:
The Minecraft release a player uses to connect. It determines how the player receives updates and how the **HUD** displays them.

**Packet stream**:
The ordered sequence of Minecraft packets a player receives over time.

**Reference packet**:
A packet from an independently verified source for a known **Server version** and action. It provides a baseline for checking simulated output.

**Client state**:
The information a player's client retains about the **HUD** as it processes the **Packet stream** and time passes.

**Redundant packet**:
A packet that can be omitted from a player's **Packet stream** without changing the intended **Client state** now or later. An identical **Actionbar** message that restarts its fade is a refresh, not a redundant packet.

### Simulation

**Server tick**:
One step of the server's game clock. At normal speed, 20 server ticks pass in one second.

**Scenario**:
The initial configuration, players and world conditions together with the timed actions that change them. Running the same scenario on two **Server versions** can produce different **Packet streams**.

**Replay**:
A fresh run of a **Scenario** up to a chosen point in simulated time. The selected **Server version** generates its own **Packet stream** as the actions repeat.

**Viewer**:
The local tool for running a **Scenario**, inspecting the **Packet stream** and seeing how the **HUD** changes for a simulated player.
