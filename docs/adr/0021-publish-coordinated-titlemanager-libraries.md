# Publish coordinated TitleManager libraries

Focus the supported entry points on the [standalone presentation engine](0015-separate-presentation-from-minecraft-displays.md), shared Minecraft behaviour and the installed Bukkit API. Each independently supported library adds documentation, compatibility and release work. Keep smaller modules where they isolate dependencies, and publish the transitive artifacts required for consumers to resolve those entry points. A Maven BOM lets applications combine modules from the same tested release without repeating versions.

Recommend the aggregate engine first in installation guides and examples. Retain individual entry points where they provide meaningful dependency isolation or size savings. Before retiring a standalone artifact, check examples, published dependencies and external consumer builds. Preserve every type exposed by a stable signature under [ADR 0016](0016-define-stable-consumer-and-extension-contracts.md).

## Names

Use `dev.tarkan.titlemanager` as the Maven group and package root. Give each package one owning module. Use feature names such as `engine.color.Gradient`, `engine.text.RichText` and `minecraft.hud.sidebar.Sidebar` under that root. Reserve the TitleManager prefix for entry points where it clarifies usage. Keep implementation classes out of API packages.

| Intended use | Target package or artifact |
| --- | --- |
| Use the complete presentation engine | `dev.tarkan.titlemanager:engine` |
| Use the complete presentation engine from TypeScript | `@titlemanager/engine` |
| Use colour operations on the JVM | `dev.tarkan.titlemanager:engine-color` |
| Integrate with the installed Bukkit plugin | `dev.tarkan.titlemanager:bukkit-api` as a compile-only dependency |
| Use colour operations from TypeScript | `@titlemanager/color` |

These are target names for 3.0.0. Internal modules stay private unless they serve an independent consumer. Keep version selection separate from dependency direction so the libraries can adopt independent releases later if needed.

## Targets

JVM and JavaScript are the current production targets. Keep the macOS ARM64 [Kotlin/Native playback verification](../contracts.md#compare-playback-on-macos-arm64-jvm-and-chromium). Each new target needs its own external consumer and playback checks before claiming support. Record which targets ship artifacts separately from those used for verification.

After 3.0.0, prioritise [browser WebAssembly](https://github.com/Puharesource/TitleManager/milestone/11) (`wasmJs`). Compare compatibility, performance and download size with JavaScript before choosing the website backend. Retain JavaScript support. Track [native library distribution](https://github.com/Puharesource/TitleManager/milestone/12) separately. Limit initial distribution on both new targets to the independent presentation engine and retain existing portability checks for shared Minecraft code.
