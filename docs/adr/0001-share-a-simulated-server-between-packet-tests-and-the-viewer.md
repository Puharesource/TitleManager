# Share a simulated server between packet tests and the viewer

> [ADR 0029](0029-use-the-website-for-hud-previews-and-automate-verification.md) replaces the local Viewer and manual visual checks for 3.0.0. The simulation and Replay rules below still apply to automated rendering.

Starting a Minecraft server for each target would make routine compatibility checks too slow. Run TitleManager against a simulated server and feed the same serialized packet stream to automated checks and the local viewer. This lets both observe packet order, timing and resulting client state, but the simulation needs independent verification wherever it reproduces server behavior.

## Consequences

The initial simulation pairs matching server and client versions. [ViaVersion support](https://github.com/Puharesource/TitleManager/issues/529) will introduce a translation step between them.

The simulator owns a controllable clock for server ticks and client rendering. Tests can advance time without sleeping, and the viewer can pause or replay the same sequence.

Changing versions starts a fresh simulation and replays the original inputs to the same elapsed time. The viewer retains the configuration, player and world settings, integration responses and timed actions, including commands and reloads. Reusing the previous run's packets would hide differences in how the selected server handles those inputs.

Automated checks cover packet contents, order, timing and resulting client state. Visual review is manual. The viewer uses the project's bundled regular and bold fonts, so glyph widths and line breaks may differ from a particular Minecraft release.
