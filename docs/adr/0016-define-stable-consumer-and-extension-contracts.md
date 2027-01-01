# Define stable contracts for consumers and extension authors

Third parties should be able to use TitleManager and add features or platform integrations without maintaining a fork. Designate stable APIs for consumers and stable extension points for implementers. Keep experimental contracts clearly marked and implementation details internal so changes to the engine do not force unrelated upgrades.

## Separate calls from implementations

Give consumers one entry point to focused feature APIs. For example, the Sidebar service owns operations on Sidebars. TitleManager implements these services and supplies testing utilities so callers can test integrations without implementing every service.

Identify the small interfaces that third parties can implement. A new required method on one of these interfaces would break existing providers. Add optional behaviour separately. Use builders, factories and compatible defaults for settings that can grow.

Reserve enums and sealed types for genuinely closed sets. A caller that handles all known display types exhaustively could fail when a future release adds another display. Use open identifiers for categories that can grow.

## Exercise extension points with built-in features

Use the same extension mechanisms for built-in and third-party features wherever practical. For example, a built-in typewriter effect should exercise the registration and playback contracts available to another animation author. Keep optional optimizations internal so extensions can produce correct results without implementing them.

## Share behaviour across languages

Give Java, Kotlin, TypeScript and native callers APIs that fit their language. A builder, a Kotlin DSL and a TypeScript options object can all describe the same gradient and must produce the same colours. Keep convenience APIs separate from the shared calculation.

Prioritize Java, Kotlin and TypeScript for production use. Before freezing the 3.0.0 architecture, compile the shared engine for at least one native target to expose dependencies that only work on the JVM or JavaScript.

## Compatibility from 3.0.0

| Status | Scope |
| --- | --- |
| Stable | Independent presentation engine, colours and gradients, Rich text, animation definition and playback, animation and placeholder extensions, shared durations, Minecraft HUD definitions and the owner-bound Bukkit API |
| Experimental | Platform implementation interfaces, embedded runtime construction, custom storage providers, custom configuration readers and platform conformance utilities |
| Internal | NMS adapters, simulation infrastructure, plugin implementation and configuration classes |

Mark experimental declarations with `@ExperimentalTitleManagerApi` and explain the opt-in to Java and Kotlin consumers. Review the types reachable through stable declarations so callers can use them without opting into experiments. Retire redundant forwarding APIs before establishing the stable baseline.

Use `TitleManagerServices.requireFor(plugin)` or `findFor(plugin)` for the installed service. Port unique capabilities to the [owner-bound API](0023-scope-resources-to-their-owners.md) before retiring the unscoped service and its public accessors. Closing a stale handle must never clear another plugin's newer request. Document the source and binary break from 2.3.6 and require consumers of its v2 API to migrate and recompile.

The first stable 3.0.0 release establishes the baseline. Pre-release APIs can change before then. Throughout 3.x, preserve source compatibility and binary compatibility where applicable, including the shared types exposed by stable signatures.

Check both sides of the contract. An existing plugin must still be able to call TitleManager, and an existing extension must still work when TitleManager calls it. For example, adding a new animation feature must not require every existing provider to implement a new method.

Preserve the behaviour of valid configurations, animations and expressions from stable 3.x releases. A new interpretation that would change an existing design needs an explicit opt-in or migration.

Automate compatibility checks against released versions. Compare the public API and binary signatures, run previously compiled Java and Kotlin integrations against the packaged plugin, and recompile their original sources. Compile and run archived TypeScript consumers against the new distribution. Exercise existing extensions against the new engine. Replay configuration and behaviour fixtures and compare equivalent presentation results across targets.
