# Choose a HUD design

For a fresh installation, copy the **contents** of one folder under `examples/designs/` directly into `plugins/TitleManager/` or the root of a ZIP. Each contains ten YAML files. Keep the `animations/` subfolder for Ravnborg and Orbit. For an existing installation, borrow only the requested settings and their assets. Follow the skill’s backup and rollback steps.

All six use local values. They work without Vault, PlaceholderAPI or proxy messaging. Announcements and world overrides are off. Match the [plugin release and capabilities](../references/configuration.md) before adapting them. The examples below assume matching Java Server and Client versions of 1.20.4, except Classic on 1.8.8.

## Compare the layouts

Read each Sidebar from top to bottom. A dash in parentheses represents one blank row. The heading is separate. Alice and Bob are both in `world`.

| Folder and style | Technique | Visible Sidebar rows |
| --- | --- | --- |
| [ravnborg](ravnborg.md) · medieval survival | A slow pulse on the gate brackets keeps the name still. | 3 · Alice / (–) / I riget: 2 |
| [cirrus](designs/cirrus/player-list.yml) · modern Skyblock | A static aqua-to-mint gradient accents the Player list. Solid aqua labels separate white values. | 4 · Alice / (–) / World: world / Online: 2 |
| [clash](designs/clash/scoreboard.yml) · competitive PvP | Keep the centre clear. Red marks the heading, white picks out changing numbers. | 2 · Ping: 0 ms / Online: 2 |
| [grove](designs/grove/player-list.yml) · minimalist vanilla | Put the count behind the Player list key so the landscape stays clear. | 0 · Sidebar off |
| [orbit](designs/orbit/scoreboard.yml) · colourful minigames | Use pink for the name, aqua for counts and yellow for the next action. Two gaps separate the groups. | 6 · Alice / (–) / Here: 2 / Online: 2 / (–) / Pick a portal |
| [classic](designs/classic/scoreboard.yml) · retro Minecraft | Repeat a green and yellow bracketed heading in the Sidebar and Player list with legacy codes and plain ASCII. | 2 · Alice / Online: 2 |

## Adapt the welcome and timing

- **Ravnborg** gives newcomers a Danish shelter hint, then a Title after three seconds. Regulars see a gate hint and a shorter welcome after one second. The [gate frames](designs/ravnborg/animations/gates.txt) hold for three seconds each. Keep the white name against the changing gold accents.
- **Cirrus** warns newcomers about the edge immediately. After half a second a [Title](designs/cirrus/welcome-title.yml) reminds them to save a sapling. Regulars get just a personal Actionbar. The [Sidebar](designs/cirrus/scoreboard.yml) uses a one-second minimum. Remove the world row if a long island name crowds the subtitle. For older clients use `"&bCirrus"` as the header. For coins, replace the local Online row only after confirming a Vault economy.
- **Clash** gives a [first-visit kit hint](designs/clash/welcome-actionbar.yml) and stays silent on return. The Player list repeats the hint on demand. Change both texts if kits are unavailable. A 500 ms Sidebar minimum lets ping change more often than a one-second minimum but can cost more updates. The simulated 0 ms is a sample. Use the local count until a verified expansion can supply match statistics.
- **Grove** shows a [single Actionbar](designs/grove/welcome-actionbar.yml) on the first visit. On return there is no welcome. The Player list uses a three-second minimum, so the count can lag. Keep the local count when network totals are unavailable.
- **Orbit** gives newcomers a two-second [portal invitation](designs/orbit/welcome-title.yml) including fades. Regulars see “Play again, Bob!” above the hotbar. Replace portal directions if players use a different game selector. Here counts players in this world, Online counts everyone on this server. Drop Here on a single-world server. The [arrows](designs/orbit/animations/portals.txt) brighten from the outside in over one second, then rest for 1.5 seconds. The 100 ms Player list update interval leaves time for each 250 ms step to appear. For less motion use `"&dOrbit"` as the header and omit the animation.
- **Classic** gives newcomers a [tree tip](designs/classic/welcome-title.yml) after half a second and regulars a mining Actionbar. Both persistent elements use two-second minimums. Through 1.12.2 allow 32 UTF-16 units for a Sidebar heading and two fields of 16 for a row including formatting. Keep the username on its own row and test long names before adding ranks.

In Viewer Replay, compare Alice’s first visit and Bob’s return around one second, four seconds and seven seconds. Open the Player list, then try a narrow viewport and a larger GUI scale. Check for overlap, dim labels and distracting loops. Confirm the result on the oldest actual client, especially through a proxy. The Viewer uses simulated players and bundled fonts.
