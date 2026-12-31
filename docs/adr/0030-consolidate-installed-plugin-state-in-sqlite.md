# Consolidate installed plugin state in SQLite

The installed plugin already bundles SQLite for offline use. For 3.0.0, store player preferences, Welcome history, persistent Countdowns and saved Announcement selection history in `data/titlemanager.sqlite` under the plugin directory. One database gives administrators a single backup and recovery path. Keep storage optional for embedded runtimes and allow hosts to supply their own implementation.

## Upgrade and first use

Back up existing `playerinfo.sqlite`, `countdown-state.json` and `announcement-history.json` files before automatically importing them. Preserve 2.x Sidebar preferences and the distinction between absent and explicitly saved data. Verify the import before switching to the new database. An interrupted or repeated startup must neither lose existing progress nor replay an old import over newer choices.

Read saved preferences before the first display, including in [API-only mode](0022-support-installed-and-embedded-minecraft-runtimes.md). A new player can use defaults in memory until they change a preference. Save Welcome history independently when a delivery counts, even if the player has never changed a preference.

## Recovery

Queue meaningful state changes asynchronously. Combine pending writes where doing so preserves ordering and observable behaviour. Save deadlines or checkpoints appropriate to the [Countdown clock](0011-preserve-the-clock-of-shared-durations.md). Avoid per-tick writes. Drain pending work during graceful shutdown and surface persistent failures through `/tm diagnostics`.

Document which changes can be lost between checkpoints or while a write is pending. Exercise graceful restarts, abrupt termination, failed writes and interrupted imports in automated tests. Verify recovered preferences, both kinds of selection history and timer progress, including paused timers.
