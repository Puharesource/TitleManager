# Publish coordinated TitleManager libraries

Consumers should be able to install only the features they use or select the complete engine in one dependency. Publish independently useful libraries and convenient aggregates under a coordinated release version. A Maven BOM lets applications combine modules from the same tested release without repeating versions.

## Names

Use `dev.tarkan.titlemanager` as the Maven group and package root. Give each package one owning module. Use feature names such as `engine.color.Gradient`, `engine.text.RichText` and `minecraft.hud.sidebar.Sidebar` under that root. Reserve the TitleManager prefix for entry points where it clarifies usage. Keep implementation classes out of API packages.

| Intended use | Target package or artifact |
| --- | --- |
| Use colour operations on the JVM | `dev.tarkan.titlemanager:engine-color` |
| Use the complete presentation engine | `dev.tarkan.titlemanager:engine` |
| Integrate with the installed Bukkit plugin | `dev.tarkan.titlemanager:bukkit-api` as a compile-only dependency |
| Use colour operations from TypeScript | `@titlemanager/color` |

These are target names for 3.0.0. Internal modules stay private unless they serve an independent consumer. Keep version selection separate from dependency direction so the libraries can adopt independent releases later if needed.

## Targets

Continue using Kotlin Multiplatform for shared behaviour. Prioritize JVM and JavaScript for production. Use macOS ARM64 as the first Kotlin/Native target for [verification before the API freeze](0016-define-stable-consumer-and-extension-contracts.md). Add other native targets as needed and evaluate WebAssembly when a concrete use case warrants it.
