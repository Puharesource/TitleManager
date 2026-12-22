# Organize TitleManager by dependency direction

Keep TitleManager Engine, TitleManager Minecraft, platform integrations and applications in one repository under the TitleManager name. Separate them by what each can depend on so a new application can reuse [presentation or Minecraft behaviour](0015-separate-presentation-from-minecraft-displays.md) without pulling in a server plugin.

## Target layout for 3.0.0

| Area | Responsibilities | Allowed production dependencies within TitleManager |
| --- | --- | --- |
| `engine/` | Color, text, time, animation, expressions, selection and runtime | Other engine libraries |
| `minecraft/` | Minecraft text, HUD, configuration, runtime and platform contracts | Engine and other Minecraft libraries |
| `platforms/` | Bukkit API, runtime, integrations and version-specific NMS adapters | Engine, Minecraft and the platform's own modules |
| `apps/` | Bukkit plugin, website with Playground, Viewer and validator | The libraries and adapters each application needs |
| `testing/` | Engine testing utilities, simulation, simulated Minecraft client, packet verification, benchmarks and load tests | The components under test |

These are areas of responsibility. Split Gradle modules where a dependency boundary or an independently useful library warrants it. Keep build logic, Gradle tooling and documentation at the root.

The website can use Minecraft HUD behaviour without Bukkit. The Viewer and automated checks share the [simulated client](0004-share-the-simulated-client-across-jvm-and-browser.md). Keep this verification code out of the shipped plugin.

## Enforce the boundaries

Use Gradle dependencies, visibility and architecture tests in CI to reject cycles, forbidden dependency directions and platform code in common sources. For example, both the public gradient API and an animation can use the same colour calculation without the animation calling back into the API that constructs it.

Check for split packages, internal types in public signatures and unreviewed changes to the [stable API](0016-define-stable-consumer-and-extension-contracts.md). Verify that a consumer outside the build can resolve each published artifact and all its transitive dependencies.
