# Use TitleManager without a server

The `engine` aggregate includes [Color](color/README.md), [Text](text/README.md), [Animation](animation/README.md), [Placeholder](placeholder/README.md) and [Playback](playback/README.md). Your application supplies the time. The engine requires no Minecraft platform, storage, configuration parser or coroutine scheduler.

## Build the distributions

With JDK 25 and Node.js 26, run the following at the repository root.

```sh
./gradlew bundlePublicMavenRepository bundleBrowserPackages
```

The two ZIPs under `build/distributions` are also release assets. The Maven repository is staged under `build/maven-repository`. All publications share the version in [gradle.properties](../gradle.properties). When testing another version, set both `-PtitleManagerCoreVersion` and `-PtitleManagerJvmVersion` to it.

## Choose a JVM dependency

In Gradle, add Maven Central and `maven("https://repo.tarkan.dev")` or `maven("/absolute/path/to/build/maven-repository")` for a local build. Use the same coordinates for Kotlin Multiplatform JVM and JS consumers.

| Need | Gradle dependency |
| --- | --- |
| Just colour calculations | `implementation("dev.tarkan.titlemanager:engine-color:3.0.0-SNAPSHOT")` |
| The full engine | `implementation("dev.tarkan.titlemanager:engine:3.0.0-SNAPSHOT")` |

For selected libraries, import the BOM to supply versions. The BOM adds no runtime dependencies.

```kotlin
dependencies {
    implementation(platform("dev.tarkan.titlemanager:titlemanager-bom:3.0.0-SNAPSHOT"))
    implementation("dev.tarkan.titlemanager:engine-color")
    implementation("dev.tarkan.titlemanager:engine-animation")
}
```

With Maven, import the same BOM in `dependencyManagement` with `type` set to `pom` and `scope` set to `import`. Declare `engine-color-jvm` and `engine-animation-jvm` without versions in `dependencies`. Use `engine-jvm` for the aggregate. Gradle selects the platform suffix automatically.

The [Java example](../scripts/contracts/consumer/bom/src/main/java/Label.java) resolves only those two versionless JVM dependencies through Maven POMs. The [Kotlin example](../scripts/contracts/consumer/engine/src/commonMain/kotlin/Label.kt) uses the aggregate. Both sample the same gradient and reveal nine characters after 473 ms.

## Install a typed browser package

Unzip `titlemanager-browser-<version>.zip` and install the folder you need. For example, from your application run `npm install /absolute/path/to/@titlemanager/engine`. Use `@titlemanager/color` alone for gradients. Each package includes its own ES module and TypeScript declarations. Import related classes from one entry point so they share the same runtime identity.

```ts
import { Gradient, richText, typewriter } from "@titlemanager/engine"

const gradient = new Gradient(["#004400", "#ff4400"], "RGB")
const label = "Key " + gradient.sampleRgb(8 / 15).toString(16)
const frame = typewriter(richText(label), 50).frameAt(473)
console.log(frame.content.plainText(), frame.remainingMillis) // Key 88440 27
```

The [contract check](../docs/contracts.md) compiles and runs the [TypeScript example](../scripts/contracts/engine.mts) against the extracted release archive.

## Existing consumers

Keep `titlemanager-core` or `@titlemanager/core` when you need legacy Minecraft behaviour. The [Color migration notes](color/README.md#existing-core-callers) cover the existing gradient API. Integrations with the installed plugin still use `titlemanager-bukkit-api` as a compile-only dependency. The BOM manages these existing Maven coordinates too.
