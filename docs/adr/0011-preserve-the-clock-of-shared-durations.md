# Preserve the clock of shared durations

At normal speed, 20 server ticks take one second. At 10 ticks per second they take two. A gameplay effect may need to follow the server clock while a restart warning needs to keep time during lag. Preserve the chosen clock from configuration or direct API construction through scheduling, formatting and replay.

## Consequences

New shared duration fields interpret a bare whole number as server ticks. Write explicit units in generated examples so the clock is visible. Keep existing numeric settings and animation files on their original units and clocks when loading them.

For 3.0.0, [#644](https://github.com/Puharesource/TitleManager/issues/644) extends the shared notation to YAML timing properties. Write elapsed refresh intervals as `updateInterval: 50ms`, elapsed Welcome delays as `delay: 1s` and client Title phases as `20t`, `40t`, `20t`. Preserve the original clock for each setting. Accept a legacy key or its replacement in a given scope and report both names if they conflict.

Leave animation files and inline animation syntax unchanged. A frame marker such as `[20]` keeps its meaning. Interpreting `[1s]` as a duration could turn existing literal text into a timing instruction.

Explicit Announcement conversion preserves the unit declared by the old setting. Write `interval: 60` as `interval: 60s` and a Title phase of `20` ticks as `20t`. The legacy scheduler counts server ticks for an interval declared in seconds. Explain during conversion that the elapsed interval can fire sooner under lag. At 10 ticks per second the old 60-second setting takes two minutes, while the converted interval takes one minute.

The shared duration type is available throughout TitleManager without a running server. Direct construction and parsing preserve the same clock and validation rules. Arithmetic and ordering require a common clock.

Clock formatting displays tick durations at a nominal 20 ticks per second. That convention affects presentation only. Converting a tick duration to an elapsed duration for another API requires an explicit conversion policy.
