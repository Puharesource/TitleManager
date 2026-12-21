# Support installed and embedded Minecraft runtimes

Some developers need to deliver a HUD without asking administrators to install another plugin. Share Minecraft behaviour across the standalone plugin, integrations using the installed plugin and applications embedding their own runtime. Prefer the installed service for Bukkit plugins that need to coordinate access to the same player's HUD.

## What starts with each mode

The standalone plugin assembles the libraries through their public contracts. It handles startup, configuration loading, commands, permissions, integration discovery and diagnostics. Reusable libraries implement display behaviour, Countdown management and Announcement scheduling.

An integration with the installed plugin uses its service and compile-only API. Setting `usingConfig: false` disables automatic configured displays across the server. It still requires the installed plugin and does not create a private runtime.

An embedding application selects the display features it needs. Configuration files, storage, commands, metrics, update checks and external integrations require explicit opt-in. Start background work only when required. For example, showing a Title must work without creating a database or copying default files.

## Construction and isolation

Use explicit construction and constructor injection in the reusable engine and Minecraft libraries. Keep Koin and other dependency injection frameworks private to applications. Two runtimes in one process must be able to start and stop independently without touching global dependency injection state.

Each runtime coordinates its own requests. Independent runtimes cannot observe all writes to the same HUD. Even with isolated classes and resources, an embedded runtime clearing a timed Actionbar can overwrite another runtime's newer message. Use a shared runtime when that distinction matters.
