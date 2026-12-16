# TitleManager 3.0.0-SNAPSHOT configuration

Use these split files under `plugins/TitleManager/`. Each YAML block is the shipped file.
A star represents a map key such as a world name. Int and Long are whole numbers.

## `advanced.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `configVersion` | Int | — | no |
| `threadPoolSize` | Int | — | no |
| `debug` | Boolean | — | no |
| `usingConfig` | Boolean | — | no |
| `usingBungeeCord` | Boolean | — | no |
| `checkForUpdates` | Boolean | — | no |
| `preventDuplicatePackets` | Boolean | — | no |
| `databaseConnectionString` | String | — | no |

```yaml
threadPoolSize: 4
debug: false
usingConfig: true
usingBungeeCord: false
checkForUpdates: false
preventDuplicatePackets: true
databaseConnectionString: "username"
```

When you omit keys from an existing file, the plugin uses these values.

```text
configVersion: 0
threadPoolSize: 4
debug: false
usingConfig: true
usingBungeeCord: false
checkForUpdates: false
preventDuplicatePackets: true
databaseConnectionString: ""
```

## `player-list.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `enabled` | Boolean | — | no |
| `updateIntervalMilliseconds` | Long | milliseconds | no |
| `header` | String | — | no |
| `footer` | String | — | no |
| `worlds` | map of object | — | no |
| `worlds.*.enabled` | Boolean | — | no |
| `worlds.*.updateIntervalMilliseconds` | Long | milliseconds | no |
| `worlds.*.header` | String | — | no |
| `worlds.*.footer` | String | — | no |

```yaml
############################################################
# +------------------------------------------------------+ #
# |                     Player list                      | #
# +------------------------------------------------------+ #
############################################################

# Toggles this feature.
enabled: true

# Minimum delay between animated player-list updates in milliseconds.
updateIntervalMilliseconds: 50

# Sets the header of the player list.
header: |-

  ${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}
  &r

# Sets the footer of the player list.
footer: |-

  &7World time: &b%{12h-world-time}
  &7Server time: &b%{server-time}


  ${right-to-left} &b%{online}&7/&b%{max} &7Online Players ${left-to-right}

############################################################
# +------------------------------------------------------+ #
# |             World specific configuration             | #
# +------------------------------------------------------+ #
############################################################

# Each key under "worlds" is the name of the world that you want to the specific header/footer in.
# Setting enabled to false, will disable the header and footer in the given world.
# Otherwise, the configuration is the exact same as before, just specific to the world you're configuring.
worlds:
  "world_nether":
    enabled: true
    updateIntervalMilliseconds: 50
    header: |-

      ${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}
      &r

    footer: |-

      &7World time: &b%{12h-world-time}
      &7Server time: &b%{server-time}


      ${right-to-left} &b%{online}&7/&b%{max} &7Online Players ${left-to-right}
```

When you omit keys from an existing file, the plugin uses these values.

```text
enabled: true
updateIntervalMilliseconds: 50
header: "\n${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}\n"
footer: "\n&7World time: &b%{12h-world-time}\n&7Server time: &b%{server-time}\n\n\
  ${right-to-left} &b%{online}&7/&b%{max} &7Online Players ${left-to-right}"
worlds:
  "world_nether":
    enabled: true
    updateIntervalMilliseconds: 50
    header: "\n${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}\n"
    footer: "\n&7World time: &b%{12h-world-time}\n&7Server time: &b%{server-time}\n\
      \n${right-to-left} &b%{online}&7/&b%{max} &7Online Players ${left-to-right}"
```

## `placeholder.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `locale` | String | — | no |
| `numberFormat` | object | — | no |
| `numberFormat.enabled` | Boolean | — | no |
| `numberFormat.format` | String | — | no |
| `dateFormat` | String | — | no |
| `aliases` | map of String | — | no |

```yaml
locale: "en-US"
numberFormat:
  enabled: true
  format: "#,###.##"
dateFormat: "EEE, dd MMM yyyy HH:mm:ss z"
aliases: {}
```

## `welcome-title.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `enabled` | Boolean | — | no |
| `delayMilliseconds` | Long | milliseconds | no |
| `title` | String | — | no |
| `subtitle` | String | — | no |
| `fadeIn` | Int | ticks | no |
| `stay` | Int | ticks | no |
| `fadeOut` | Int | ticks | no |
| `firstJoin` | object | — | no |
| `firstJoin.enabled` | Boolean | — | no |
| `firstJoin.delayMilliseconds` | Long | milliseconds | no |
| `firstJoin.title` | String | — | no |
| `firstJoin.subtitle` | String | — | no |
| `firstJoin.fadeIn` | Int | ticks | no |
| `firstJoin.stay` | Int | ticks | no |
| `firstJoin.fadeOut` | Int | ticks | no |
| `worlds` | map of object | — | no |
| `worlds.*.enabled` | Boolean | — | no |
| `worlds.*.delayMilliseconds` | Long | milliseconds | no |
| `worlds.*.title` | String | — | no |
| `worlds.*.subtitle` | String | — | no |
| `worlds.*.fadeIn` | Int | ticks | no |
| `worlds.*.stay` | Int | ticks | no |
| `worlds.*.fadeOut` | Int | ticks | no |

```yaml
enabled: true
delayMilliseconds: 1000
title: "Welcome to My Server"
subtitle: "Hope you enjoy your stay"
fadeIn: 20
stay: 40
fadeOut: 20
firstJoin:
  enabled: true
  delayMilliseconds: 1000
  title: "Welcome to My Server"
  subtitle: "Hope you enjoy your stay"
  fadeIn: 20
  stay: 40
  fadeOut: 20
worlds:
  "world_nether":
    enabled: true
    delayMilliseconds: 1000
    title: "${shine:[0;2;0][&4;&c]Welcome to My Server}"
    subtitle: "&cHope you enjoy your stay"
    fadeIn: 20
    stay: 40
    fadeOut: 20

  "world_the_end":
    enabled: true
    delayMilliseconds: 1000
    title: "&5Welcome to the End!"
    subtitle: "&dHope you enjoy your stay"
    fadeIn: 20
    stay: 40
    fadeOut: 20
```

When you omit keys from an existing file, the plugin uses these values.

```text
enabled: true
delayMilliseconds: 1000
title: "Welcome to My Server"
subtitle: "Hope you enjoy your stay"
fadeIn: 20
stay: 40
fadeOut: 20
firstJoin:
  enabled: true
  delayMilliseconds: 1000
  title: "Welcome to My Server"
  subtitle: "Hope you enjoy your stay"
  fadeIn: 20
  stay: 40
  fadeOut: 20
worlds:
  "nether-world":
    enabled: true
    delayMilliseconds: 1000
    title: "Welcome to My Server"
    subtitle: "Hope you enjoy your stay"
    fadeIn: 20
    stay: 40
    fadeOut: 20
```

## `welcome-actionbar.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `enabled` | Boolean | — | no |
| `delayMilliseconds` | Long | milliseconds | no |
| `title` | String | — | no |
| `duration` | TitleManagerDuration? | ticks or elapsed | no |
| `firstJoin` | object | — | no |
| `firstJoin.enabled` | Boolean | — | no |
| `firstJoin.delayMilliseconds` | Long | milliseconds | no |
| `firstJoin.title` | String | — | no |
| `firstJoin.duration` | TitleManagerDuration? | ticks or elapsed | no |
| `worlds` | map of object | — | no |
| `worlds.*.enabled` | Boolean | — | no |
| `worlds.*.delayMilliseconds` | Long | milliseconds | no |
| `worlds.*.title` | String | — | no |
| `worlds.*.duration` | TitleManagerDuration? | ticks or elapsed | no |

```yaml
enabled: true
delayMilliseconds: 1000
title: "Welcome to My Server"
firstJoin:
  enabled: true
  delayMilliseconds: 1000
  title: "Welcome to My Server"
worlds:
  "world_the_end":
    enabled: true
    delayMilliseconds: 1000
    title: "${shine:[0;2;0][&5;&d]Welcome to My Server}"
```

When you omit keys from an existing file, the plugin uses these values.

```text
enabled: true
delayMilliseconds: 1000
title: "Welcome to My Server"
duration: null
firstJoin:
  enabled: true
  delayMilliseconds: 1000
  title: "Welcome to My Server"
  duration: null
worlds:
  "nether-world":
    enabled: true
    delayMilliseconds: 1000
    title: "Welcome to My Server"
    duration: null
```

The validator accepts `duration: 20t` for server ticks or `duration: 1m30s` for elapsed time. Bare whole numbers count ticks.
This build still uses native expiry for Welcome Actionbars. Omit `duration` in live designs.

## `scoreboard.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `enabled` | Boolean | — | no |
| `updateIntervalMilliseconds` | Long | milliseconds | no |
| `title` | String | — | no |
| `content` | String | — | no |
| `worlds` | map of object | — | no |
| `worlds.*.enabled` | Boolean | — | no |
| `worlds.*.updateIntervalMilliseconds` | Long | milliseconds | no |
| `worlds.*.title` | String | — | no |
| `worlds.*.content` | String | — | no |

```yaml
############################################################
# +------------------------------------------------------+ #
# |                      Scoreboard                      | #
# +------------------------------------------------------+ #
############################################################

# Toggles this feature.
enabled: true

# Minimum delay between animated scoreboard updates in milliseconds.
updateIntervalMilliseconds: 50

# The title displayed at the very top of the scoreboard.
# The title must consist of 32 or fewer characters (this includes color codes).
title: "${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}"

# The content of the scoreboard (Maximum of 15 lines allowed)
# Each line can only have 40 characters (this includes color codes)
content: |-
  ${cycle:sunset}&m----------------------------------
  &b> &3&lPlayer Name:
  &b%{name}

  &b> &3&lOnline:
  &b%{online} players

  &b> &3&lServer Time:
  &b%{server-time}
  ${cycle:sunset}&m----------------------------------

############################################################
# +------------------------------------------------------+ #
# |             World specific configuration             | #
# +------------------------------------------------------+ #
############################################################

# Each key under "worlds" is the name of the world that you want to the specific scoreboard in.
# Setting enabled to false, will disable scoreboards in the given world.
# Otherwise, the configuration is the exact same as before, just specific to the world you're configuring.

worlds:
  "world_nether":
    enabled: true
    updateIntervalMilliseconds: 50
    title: "${shine:[0;2;0][0;25;0][0;25;0][&4;&c]My Server}"
    content: |-
      &c&m----------------------------------
      &c> &4&lPlayer Name:
      &c%{name}

      &c> &4&lOnline:
      &c%{online} players

      &c> &4&lServer Time:
      &c%{server-time}
      &c&m----------------------------------
  "world_the_end":
    enabled: false
```

When you omit keys from an existing file, the plugin uses these values.

```text
enabled: true
updateIntervalMilliseconds: 50
title: "${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}"
content: "&b&m----------------------------------\n&b> &3&lPlayer Name:\n&b%{name}\n\
  &r\n&b> &3&lOnline:\n&b%{online} players\n&r&r\n&b> &3&lServer Time:\n&b%{server-time}\n\
  &b&m----------------------------------&r"
worlds:
  "world_nether":
    enabled: true
    updateIntervalMilliseconds: 50
    title: "${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}"
    content: "&b&m----------------------------------\n&b> &3&lPlayer Name:\n&b%{name}\n\
      &r\n&b> &3&lOnline:\n&b%{online} players\n&r&r\n&b> &3&lServer Time:\n&b%{server-time}\n\
      &b&m----------------------------------&r"
```

Use at most 15 rows of `content`, counting blank lines. The first line is the bottom row.

## `gradients.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `gradients` | map of object | — | yes |
| `gradients.*.colorSpace` | String | — | yes |
| `gradients.*.precision` | Int | — | yes |
| `gradients.*.colors` | list of String | — | yes |

```yaml
############################################################
# +------------------------------------------------------+ #
# |                       Gradients                      | #
# +------------------------------------------------------+ #
############################################################

# Defines all the gradients usable by TitleManager's RGB animations.
# Each key under gradients is a new gradient and will be used as the name when using gradient animations.

gradients:
  sunset:
    # The color space used when creating gradients can affect the outcome of the gradients.
    # Currently, the only color space available is HSL and HSL Long.
    # "HSL" will take the shortest way around the color circle, creating nice seamless gradients.
    # "HSL Long" will take the longest way around the color circle, going through a lot of different colors to get there.
    colorSpace: 'HSL'

    # How many points in the gradient should be displayed.
    # The higher the number the smoother the gradient, but also the higher the memory usage.
    # Generally a precision of 100 should be fine, but for very large gradients, a higher number might look slightly nicer.
    precision: 100

    # RGB colors defined in a standard HEX format. #000000 for black, #FFFFFF for white and so on.
    colors:
      - '#833AB4'
      - '#FD1D1D'
      - '#FCB045'

  sublime-vivid:
    colorSpace: 'HSL'
    precision: 100
    colors:
      - '#FC466B'
      - '#3F5EFB'

  pink-flavour:
    colorSpace: 'HSL'
    precision: 100
    colors:
      - '#800080'
      - '#ffc0cb'

  orange-fun:
    colorSpace: 'HSL'
    precision: 100
    colors:
      - '#fc4a1a'
      - '#f7b733'

  argon:
    colorSpace: 'HSL'
    precision: 100
    colors:
      - '#03001e'
      - '#7303c0'
      - '#ec38bc'
      - '#fdeff9'

  rainbow:
    colorSpace: 'HSL Long'
    precision: 100
    colors:
      - '#FF0000'
      - '#FF0001'
```

## `announcer.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `enabled` | Boolean | — | no |
| `announcements` | map of object | — | no |
| `announcements.*.interval` | Long | seconds | no |
| `announcements.*.timings` | object | — | no |
| `announcements.*.timings.fadeIn` | Int | ticks | no |
| `announcements.*.timings.stay` | Int | ticks | no |
| `announcements.*.timings.fadeOut` | Int | ticks | no |
| `announcements.*.titles` | list of String | — | no |
| `announcements.*.actionbar` | list of String | — | no |

```yaml
############################################################
# +------------------------------------------------------+ #
# |                      Announcer                       | #
# +------------------------------------------------------+ #
############################################################

# Toggles automatic title/actionbar announcements.
# Fresh TitleManager Next installs keep this disabled so example messages are
# not broadcast unexpectedly. Legacy config migration preserves enabled state.
enabled: false

# Each announcement runs on its own interval in seconds. Titles and actionbars
# share one index, matching legacy TitleManager behavior:
# the first title pairs with the first actionbar, the second with the second,
# and missing entries are skipped.
announcements:
  example:
    interval: 60
    timings:
      fadeIn: 20
      stay: 40
      fadeOut: 20
    titles:
      - "&aThis is the 1st title announcement<nl>&aThis is the subtitle"
      - "&bThis is the 2nd title announcement<nl>&bThis is the subtitle"
    actionbar:
      - "&aThis is the 1st actionbar announcement"
      - "&bThis is the 2nd actionbar announcement"
```

When you omit keys from an existing file, the plugin uses these values.

```text
enabled: false
announcements: {}
```

For each named announcement, omitted keys use these values.

```text
interval: 60
timings:
  fadeIn: 20
  stay: 40
  fadeOut: 20
titles: []
actionbar: []
```

## `hooks.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `combatLogX` | Boolean | — | no |

```yaml
combatLogX: true
```

## Registered values

Each row lists equivalent spellings. Custom aliases in `placeholder.yml` add literal values.

| Syntax | Value and requirements |
| --- | --- |
| `%{max-players}`, `%{max}` | Local capacity |
| `%{online-players}`, `%{online}` | Local count. With BungeeCord, append a server name as in `%{online:lobby}`. Without it this still counts local players. |
| `%{safe-online}`, `%{safe-online-players}` | Local players visible to this player |
| `%{bungeecord-online}`, `%{bungeecord-online-players}` | Network count via BungeeCord |
| `%{server}`, `%{server-name}` | Local server name via BungeeCord |
| `%{balance}`, `%{money}` | Vault economy service, formatted by `placeholder.yml` |
| `%{group}`, `%{group-name}` | Vault permissions service with group support |
| `%{world-online}`, `%{world-players}` | Players in this world |
| `%{world}`, `%{world-name}` | Current world name |
| `%{world-time}` | World time in ticks |
| `%{server-time}` | Server clock formatted by `placeholder.yml` |
| `%{24h-world-time}` | World clock in the indicated format |
| `%{12h-world-time}` | World clock in the indicated format |
| `%{name}`, `%{player}`, `%{username}` | Player username |
| `%{displayname}`, `%{display-name}`, `%{nickname}`, `%{nick}` | Formatted display name |
| `%{strippeddisplayname}`, `%{stripped-displayname}`, `%{stripped-nickname}`, `%{stripped-nick}` | Plain display name |
| `%{ping}` | Player latency in milliseconds |
| `%{tps}` | Paper TPS. Use `%{tps:1}`, `%{tps:5}` or `%{tps:15}` for minutes and `%{tps:short}` for all three. |
| `%{color:#ffaa00}`, `%{colour:#ffaa00}`, `%{c:#ffaa00}` | RGB colour for following text |
| `%{gradient:[#ffaa00,#ffff55]Ravenhold}` | Static RGB gradient over the supplied text |

## Registered animations

| Syntax | Effect |
| --- | --- |
| `${cgradient:[sunset]Ravenhold}` | Fit a moving gradient to the text length |
| `${countdown:10}` | Count down from ten |
| `${cycle:sunset}` | Cycle the colour of following text |
| `${gradient:[sunset]Ravenhold}` | Move a named gradient across text |
| `${left-to-right}` | Shipped file `animations/left-to-right.txt` |
| `${marquee:[0;2;0][8]Ravenhold}` | Scroll through eight characters at a time |
| `${right-to-left}` | Shipped file `animations/right-to-left.txt` |
| `${shine:[0;2;0][&6;&e]Ravenhold}` | Sweep yellow across gold |
| `${text_delete:Ravenhold}` | Erase the text |
| `${text_write:Ravenhold}` | Type the text |

Use tick timings for shine, marquee and file frames. A file line starting with `[0;20;0]` holds for 1000 ms.
`cycle`, `gradient` and `cgradient` require the referenced name in `gradients.yml`. The shipped example uses `sunset`.

## Minecraft compatibility

These are Java Server version selector results using the known server revisions. Every group offers Titles and Sidebar.
Confirm capabilities with `/tm diagnostics`. Packaging and server forks can change selection. These checks do not prove live delivery.

| Server versions | Player list | Actionbar | Colour |
| --- | --- | --- | --- |
| 1.8, 1.8.3, 1.8.8, 1.9, 1.9.2, 1.9.4, 1.10.2, 1.11, 1.11.2, 1.12, 1.12.1, 1.12.2, 1.13, 1.13.1, 1.13.2, 1.14, 1.14.2, 1.14.3, 1.14.4, 1.15, 1.15.1, 1.15.2 | yes | yes | legacy |
| 1.8.1, 1.8.2, 1.8.4, 1.8.5, 1.8.6, 1.8.7, 1.8.9, 1.9.1, 1.9.3, 1.10, 1.10.1, 1.11.1 | no | no | legacy |
| 1.14.1 | no | yes | legacy |
| 1.16 | no | yes | RGB |
| 1.16.1, 1.16.2, 1.16.3, 1.16.4, 1.16.5, 1.17, 1.17.1, 1.18, 1.18.1, 1.18.2, 1.19, 1.19.1, 1.19.2, 1.19.3, 1.19.4, 1.20, 1.20.1, 1.20.2, 1.20.3, 1.20.4, 1.20.5, 1.20.6, 1.21, 1.21.1, 1.21.2, 1.21.3, 1.21.4, 1.21.5, 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.3 | yes | yes | RGB |

A legacy server maps RGB to the nearest of 16 colours. A Client version before 1.16 also needs the legacy palette.
Through 1.12.2, budget 32 UTF-16 units for a Sidebar heading and two fields of 16 for each row, including formatting.
