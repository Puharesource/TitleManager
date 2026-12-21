# Ravnborg · medieval survival

A fresh installation matching the [bundled release](../references/configuration.md), with Minecraft Java 1.20.4 on both ends. All four HUD features are available. The design uses local values and needs no external providers.

## From brief to mockup

**Admin** — We call our medieval survival server Ravnborg. Keep our conversation in English and the HUD in Danish. I want a quiet welcome.

**Designer** — What should new arrivals do first? If you have a logo, share a cropped copy or describe its colours and shape.

**Admin** — Find shelter before dark. The logo is a gold gate between two torches.

**Designer** — I'd echo the gate with two brackets around the name. The Player list could have a moving amber-to-yellow gradient across the letters. I'd keep a white player name and local count under a gold heading on the right. First arrivals would see a shelter tip, then a three-second welcome. Returning players would get a shorter one. Would you like a torch reminder every ten minutes?

**Admin** — Keep the letters still. Let only the brackets change colour. Leave the reminder off and give regulars a line about the gate.

## Revised design

The brackets switch from gold to yellow about 3.5 seconds after joining, then alternate every three seconds. The white letters stay legible through both frames. A half-second minimum between Player list updates is fast enough for this slow pulse. The Sidebar uses a one-second minimum and leaves one blank row to separate the player and population. No gradient or world-specific welcome is active.

```text
Player list, when open             Sidebar, right
       > Ravnborg <                Ravnborg
        Alice  Bob                 Alice
       Verden: world
                                   I riget: 2
```

| What players see | Alice's first visit | Bob's return |
| --- | --- | --- |
| Actionbar on arrival | Byg et ly før mørket falder på. | Porten står åben. |
| Centre after a wait | 3 seconds, then Ravnborg | 1 second, then Ravnborg |
| Subtitle | Velkommen, Alice | Velkommen igen, Bob |
| Fade in, hold, fade out | 0.5, 2, 0.5 seconds | 0.25, 1, 0.25 seconds |

Regulars see their greeting while the gate hint is still visible. The optional watchman's reminder “Vægteren minder dig om at tænde fakler.” is disabled. Enabling it would broadcast an Actionbar every ten minutes, which could replace a new arrival's hint.

## Deliver the files

Use the contents of `designs/ravnborg/` at the root of the ZIP. In a text-only chat, paste the full contents of each linked file under its path. Keep the placeholders and filenames as written, including `${gates}`.

- [advanced.yml](designs/ravnborg/advanced.yml), [integrations.yml](designs/ravnborg/integrations.yml), [placeholder.yml](designs/ravnborg/placeholder.yml)
- [countdowns.yml](designs/ravnborg/countdowns.yml) leaves named Countdowns empty.
- [actionbar.yml](designs/ravnborg/actionbar.yml) keeps the Background Actionbar off.
- [boss-bars.yml](designs/ravnborg/boss-bars.yml) keeps persistent Boss bars off.
- [welcome-title.yml](designs/ravnborg/welcome-title.yml), [welcome-actionbar.yml](designs/ravnborg/welcome-actionbar.yml)
- [sidebar.yml](designs/ravnborg/sidebar.yml), [player-list.yml](designs/ravnborg/player-list.yml), [animations/gates.txt](designs/ravnborg/animations/gates.txt)
- [gradients.yml](designs/ravnborg/gradients.yml), [announcements.yml](designs/ravnborg/announcements.yml)

Include the installation, verification and rollback steps from the skill. Check both greetings, open the Player list for seven seconds, and compare the rows above. In the file manager, verify that `plugins/TitleManager/animations/gates.txt` has no extra extension or enclosing example folder.
