![TitleManager](media/banner.png)

**TitleManager** is a free Minecraft plugin that lets you customize what each player sees on your server. Greet new players by name, show live stats and announce events without filling chat.

[Playground](https://titlemanager.tarkan.dev/playground/) · [Documentation](https://titlemanager.tarkan.dev/docs/) · [Commands and permissions](https://titlemanager.tarkan.dev/docs/commands/) · [Placeholders](https://titlemanager.tarkan.dev/docs/placeholders/)

![Simulated welcome title greeting Steve with animated diamonds and hearts](media/title.gif)

## Features

- **[Welcome titles](https://titlemanager.tarkan.dev/docs/getting-started/)** — Give new players a tip and returning players a personal welcome. Set a different greeting for each world.
- **[Scoreboard sidebar](https://titlemanager.tarkan.dev/docs/sidebar/)** — Show health, balance and other live stats in up to 15 rows.
- **[Actionbar](https://titlemanager.tarkan.dev/docs/actionbar/)** — Show coordinates above the hotbar. After a temporary alert, the coordinates return automatically.
- **[Boss bars](https://titlemanager.tarkan.dev/docs/boss-bar/)** — Count down to a match or show progress toward a shared goal.
- **[Player list](https://titlemanager.tarkan.dev/docs/player-list/)** — Animate the header and footer players see when they press Tab.
- **[Announcements](https://titlemanager.tarkan.dev/docs/announcements/)** — Schedule reminders or rotate messages throughout the day.
- **[Colors and formatting](https://titlemanager.tarkan.dev/docs/formatting/)** — Style text with MiniMessage gradients or familiar legacy color codes.
- **[Animations](https://titlemanager.tarkan.dev/docs/animations/)** — Add a moving highlight, cycle through colors or build an animation frame by frame.

## Requirements

- **Server** — {{platforms}}
- **Minecraft adapter target** — {{minecraft}}
- **Runtime** — Java {{java}} or later

{{verified}}

These lists cover the tested builds only. Check the exact build before upgrading. Other releases and forks remain unverified. Adapter selection by Minecraft release gives {{support}} matches for the default HUD. Partial support can mean missing displays or default Title timing. Unsupported builds have no maintained route. Check Java support and delivery on your live server. [Compare features by Minecraft version](https://titlemanager.tarkan.dev/reference/compatibility/).

## Optional integrations

Player names, online counts and other built-in placeholders work without extra plugins.

- **[PlaceholderAPI](https://titlemanager.tarkan.dev/docs/placeholderapi/)** — Display values from other plugins and installed expansions.
- **Vault** — Show balances and groups from compatible economy and permissions plugins.
- **BungeeCord** — Show how many players are online across your network or on a specific server.

## Get started

Place the JAR in `plugins/` and restart your server. Open `plugins/TitleManager/player-list.yml` and replace the entire top-level `footer` block with this line.

```yaml
footer: "Welcome, %{name}!  |  %{online} online"
```

Run `/tm reload` and press Tab in the Overworld. With three players online, Alex sees `Welcome, Alex!  |  3 online`.

[Install TitleManager](https://titlemanager.tarkan.dev/docs/install/) · [Edit your configuration](https://titlemanager.tarkan.dev/docs/configuration/) · [Troubleshooting](https://titlemanager.tarkan.dev/docs/troubleshooting/)

## What players see

Try the [interactive showcase](https://titlemanager.tarkan.dev/showcase/) or [create your own design](https://titlemanager.tarkan.dev/playground/).

![Simulated sidebar showing Steve’s health, level, player count and location in the Overworld](media/sidebar.gif)

![Simulated location actionbar cycling through biome, coordinates, direction and dimension](media/actionbar.gif)

![Simulated TitleManager event timer with a color-changing boss bar](media/boss-bar.gif)

![Simulated player list with Alex, Puharesource and Steve among ten players online, with changing stats in the footer](media/tab-list.gif)

## Building a plugin?

Use the TitleManager API to control player displays from Java or Kotlin. [Developer guide](https://titlemanager.tarkan.dev/developers/getting-started/) · [API reference](https://titlemanager.tarkan.dev/developers/api/)

[Report an issue](https://github.com/Puharesource/TitleManager/issues) · [Source code](https://github.com/Puharesource/TitleManager) · [{{license}}](https://github.com/Puharesource/TitleManager/blob/main/LICENSE.md)
