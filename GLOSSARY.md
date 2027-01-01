# TitleManager

TitleManager lets authors create text and animations that change with time and data. In Minecraft, it controls the messages and information a player sees on screen.

## Language

### Reusable content

**Presentation engine**:
The part of TitleManager that turns text, data and time into animation frames. An application can use it independently of Minecraft and decide how to display each frame.

**Definition**:
The reusable description of what to show and how it should change. A **Definition** stays the same as individual **Instances** start and finish.

**Instance**:
One use of a **Definition** with its own lifetime and playback state. Two players can start the same animation at different times without affecting each other.

### Configuration

**Configuration format version**:
The rules used to interpret a configuration file. Several TitleManager releases can share a format version, even as they add optional settings.

**API-only mode**:
An operating mode of the installed plugin in which commands and integrations can request displays while automatic displays, announcements and countdowns stay off.

**Release track**:
The least stable kind of release an administrator wants to hear about. For example, the beta track includes both beta and stable releases.

**Diagnostic**:
A finding about a design or its environment, such as a missing animation, a formatting fallback or a check that requires a live server.

### Minecraft player display

**Player identity**:
The identity of a player across visits. Preferences can follow the same player when they reconnect.

**Player preference**:
A player's saved choice to show or hide an optional part of their **HUD**. It follows their **Player identity** across visits.

**Connection identity**:
The identity of one player's current connection to a server. Reconnecting gives the same **Player identity** a new **Connection identity**.

**HUD**:
The heads-up display over the Minecraft world. It includes the **Title**, **Actionbar**, **Boss bar**, **Player list** and **Sidebar**.

**HUD design**:
The intended appearance and behaviour of the **HUD**, including what players see, where it appears and how it changes over time.

**Title**:
A timed message in the center of the screen. It can include a smaller subtitle beneath the main text.

**Actionbar**:
A short message above the player's hotbar.

**Boss bar**:
A labelled bar at the top of the **HUD**. Several Boss bars can appear together, each showing its own progress.

**Boss bar definition**:
The reusable settings for a named **Boss bar**, including its appearance and how it starts and ends.

**Boss bar activation**:
One run of a **Boss bar** for a player or audience. Hiding an activation for a player leaves future activations eligible to appear.

**Active Boss bar**:
A **Boss bar** that has started and has yet to end. It can remain active while hidden from a player, and its timer keeps running.

**Mandatory Boss bar**:
A **Boss bar** that remains eligible when a player hides optional bars or the configured display limit is reached.

**Personal Boss bar**:
A **Boss bar** for one player. It takes precedence over a **Boss bar broadcast** with the same identifier from the same owner.

**Boss bar broadcast**:
A shared **Boss bar** for an audience. A server-wide broadcast includes late joiners. A world or radius broadcast keeps the audience selected when it started.

**Persistent Boss bar**:
A **Boss bar** that appears automatically while enabled in the server's configuration.

**Timed Boss bar**:
A **Boss bar** that disappears when its duration ends.

**Controlled Boss bar**:
A **Boss bar** shown until stopped explicitly or by a linked **Countdown**.

**Player list**:
The overlay a player opens to see who is online. TitleManager supplies the header above the player names and the footer below them.
_Avoid_: Tab list

**Sidebar**:
The scoreboard displayed on the right of the screen, with a heading and up to 15 visible rows.
_Avoid_: Scoreboard when referring to the sidebar alone

**Sidebar score**:
The number that determines the position of a **Sidebar** row. Higher scores appear above lower scores.

**Sidebar value**:
The optional text or number aligned to the right of a **Sidebar** row. It can show the **Sidebar score** or custom text. Changing the custom text leaves the row in place.

**Display session**:
One application of a **Title**, **Actionbar**, **Player list** header and footer, or **Sidebar** during a player's connection. A replacement starts a new session even if the text is identical, and closing the old session leaves the replacement intact.

**Display owner**:
The plugin or application responsible for a display request. A player can receive requests from several owners, and one owner can show content to many players.

### Messages

**Background Actionbar**:
The configured **Actionbar** a player sees when no other message occupies that space. It returns with current information when a foreground message ends.

**Foreground Actionbar**:
The single **Actionbar** message currently taking the place of the **Background Actionbar**. A newer foreground message replaces the previous one.

**Native Actionbar**:
An **Actionbar** that Minecraft fades and removes after the last update.

**Timed Actionbar**:
An **Actionbar** kept visible for a chosen duration, then cleared or left to fade.

**Persistent Actionbar**:
An **Actionbar** with no expiry. A persistent foreground message lasts until replaced or cleared.

**Actionbar suspension**:
A pause in TitleManager's **Actionbar** output for one player while another plugin controls the display. Message lifetimes continue to advance. Output resumes when all suspension requests have ended.

**Welcome**:
A greeting shown when a player joins the server or changes worlds.

**Welcome context**:
The circumstances that determine which greeting applies. A first visit, a returning join and entering a world from another world can each have different greetings.

**Welcome variant**:
One complete version of a **Welcome**. Its **Title**, subtitle, **Actionbar** and **Boss bar** are chosen together. A player's preferences determine which parts they see.

**Welcome history**:
The record of **Welcome variants** delivered to a player in a particular **Welcome context**. A variant counts once at least one of its parts has been delivered.

**Announcement**:
A message delivered to an audience on a schedule, on demand or in response to an event. It can combine a **Title**, an **Actionbar**, a **Boss bar** and chat messages.

**Announcement definition**:
A reusable, named **Announcement**. Several schedules can use the same definition and customise their own copies independently.

**Announcement schedule**:
A recurring plan for when to select and deliver an **Announcement**. Each schedule has its own **Selection history**.

**Announcement activation**:
One delivery of a selected **Announcement** to an audience. Each part's delay is measured from the start of that activation.

### Selection

**Selection strategy**:
The rule for choosing one eligible entry. Sequential selection follows the configured order, random selection gives each choice equal probability, weighted selection uses relative weights and shuffle visits entries in cycles.

**Selection history**:
The record of confirmed choices used to determine what can come next. **Welcomes** track choices per player and **Welcome context**. **Announcement schedules** track them per schedule.

**Repeat avoidance**:
The rule that excludes the most recently confirmed entry when another eligible choice exists. Two entries with different identifiers remain distinct even if they display the same text.

**Shuffle cycle**:
One pass through a set of entries in shuffled order. An entry can be chosen at most once in a cycle. The next cycle begins when no remaining entry is eligible.

### Text formatting

**Rich text**:
Text whose individual parts can have their own colours, decorations and fonts. It can include **Inline elements** alongside written characters.

**Inline element**:
A visual item that occupies one place in a line of **Rich text**, such as a Minecraft **Sprite** or **Player head**. A typewriter animation reveals it in one step.

**Named style**:
A reusable set of formatting choices that an author can apply to different parts of **Rich text**.

**Text shadow**:
The shading behind a span of **Rich text**. A span can inherit its surroundings' shadow, turn it off or specify a colour and opacity.

**Sprite**:
An image from a Minecraft texture atlas, such as a diamond or a stone block, displayed alongside text.

**Player head**:
A portrait drawn from a player's skin or a specified skin texture. It can include the outer layer of the skin.

**Named icon**:
A reusable name for a **Sprite** or **Player head** and its optional **Fallback text**.

**Fallback text**:
Text that conveys the meaning of a symbol or label when the intended font or **Inline element** cannot be displayed.

### Text colors

**Named gradient**:
A reusable sequence of colors that an animation selects by name.

**Inline gradient**:
A gradient defined inside a placeholder that colors the text in that placeholder.

**Color stop**:
One of the colors a **Named gradient** or **Inline gradient** passes through, including the first and last colors.

**Color notation**:
The way an author writes a text color or **Color stop**, such as hexadecimal or **OKLCH**. A single gradient can mix both notations.

**Interpolation color space**:
The color space a gradient uses to calculate colors between successive stops. Authors can choose it independently of the **Color notation** of each stop.

**OKLCH**:
A way to describe a color by its perceived lightness, chroma (color intensity) and hue. Authors can use it as a **Color notation** or choose it as the **Interpolation color space** to keep colors vivid through a transition.

**OKLCH Long**:
A gradient mode that takes the longer path around the **OKLCH** hue circle. Two non-neutral stops with the same hue produce a full rotation.

**Neutral stop**:
A black, white or gray **Color stop** with no meaningful hue. In an **OKLCH** gradient, a transition between a neutral stop and a colored stop keeps the colored stop's hue, even in **OKLCH Long**.

### Placeholders

**Placeholder**:
A reference that resolves to a value when content is evaluated. A Minecraft **HUD design** might refer to a player's health or the number of online players.

**Placeholder value**:
The result of resolving a **Placeholder** before formatting it for display. A balance of 1250.75 can appear as $1,250.75 and still be used in a calculation.

**External placeholder**:
A **Placeholder** whose value comes from another plugin, such as a rank supplied by a PlaceholderAPI expansion or a balance supplied through Vault.

**Built-in placeholder**:
A **Placeholder** supplied by TitleManager. A player placeholder uses the state of the player receiving the display.

**Placeholder alias**:
A name an administrator assigns to a fixed value or an expression evaluated for the receiving player. If a new **Built-in placeholder** has the same name, the existing alias keeps its meaning.

**Placeholder transformation**:
An operation that changes a **Placeholder** value, such as rounding health or capitalizing a rank. When several transformations are used together, each receives the result of the previous one.

**Named number format**:
A reusable rule for displaying numbers, such as a currency symbol followed by a balance with two decimal places.

### Timing

**Timeline**:
The order and timing of changes during playback, measured from the start of a run.

**Server tick**:
One step of the server's game clock. At normal speed, 20 server ticks pass in one second.

**Tick duration**:
A span measured in **Server ticks**. When the server slows down, the same number of ticks takes longer.

**Elapsed duration**:
A span measured in real time. It continues to pass at the same rate when the server slows down.

**Countdown**:
A timer that tracks the time remaining until an event. Several parts of the **HUD** can follow the same Countdown.

**Countdown animation**:
A visual effect that displays decreasing numbers as it plays. Each playback follows its own **Timeline** and does not start a shared **Countdown** or trigger **Milestones**.

**Countdown definition**:
The reusable settings for a named **Countdown**, including its duration or deadline, display format and **Milestones**.

**Countdown state**:
A **Countdown** is idle before it starts, running while it advances and paused while its remaining time is frozen. It is completed when it reaches zero or cancelled when stopped early. Resetting returns it to idle.

**Relative Countdown**:
A **Countdown** that starts with an **Elapsed duration** or a **Tick duration**. Pausing it preserves the time remaining.

**Absolute Countdown**:
A **Countdown** to a specific date and time. Its remaining time follows the deadline even while the server is offline.

**Server-wide Countdown**:
A **Countdown** with one timeline shared by all players, including those who join after it starts.

**Personal Countdown**:
A **Countdown** with its own timeline for one player. Two players using the same **Countdown definition** can finish at different times.

**Milestone**:
A threshold of time remaining in a **Countdown**, such as one minute before the end. Extending the Countdown above that threshold allows the Milestone to occur again.

### Compatibility

**Capability**:
A specific behaviour a Minecraft platform or an individual player's connection can support. Displaying a **Sidebar** and showing a custom **Sidebar value** are separate capabilities.

**Full support**:
A server can run the complete default **HUD design** with all its intended displays.

**Partial support**:
A server can run TitleManager with documented limits on which displays are available. For example, it might support the **Sidebar** but lack the **Player list**.

**Server version**:
The Minecraft release running TitleManager. It helps determine which **Capabilities** are available to send an update.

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

**Scenario**:
The initial configuration, players and world conditions together with the timed actions that change them. Running the same scenario on two **Server versions** can produce different **Packet streams**.

**Replay**:
A fresh run of a **Scenario** up to a chosen point in simulated time. The selected **Server version** generates its own **Packet stream** as the actions repeat.

**HUD capture**:
A local **Replay** for one player at a selected tick. It records **Diagnostics**, the **Packet stream**, **Client state** and a simulated image rendered by the website.

**HUD preview**:
An interactive demonstration of a **HUD design** on the TitleManager website. It shows a player's view using sample data or a recorded **Scenario**.

**Playground**:
The website's workspace for trying animations, colors and gradients in a **HUD preview** and copying the result for use on a server.

**Showcase design**:
A complete example **HUD design** that visitors can preview, customize and download for their own server.
