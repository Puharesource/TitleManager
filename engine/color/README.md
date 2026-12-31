# TitleManager Color

Use `dev.tarkan.titlemanager:engine-color` to parse opaque colours and sample gradients on the JVM or in Kotlin/JS. The library needs only Kotlin's platform libraries. It has no playback clock, text formatter or server dependency.

## Install from a local build

Run `./gradlew syncPublicMavenRepository :engine:color:jsNodeProductionLibraryDistribution` at the repository root. Add the generated `build/maven-repository` to a Gradle consumer alongside Maven Central. Use the same version as `titleManagerCoreVersion` in [gradle.properties](../../gradle.properties).

```kotlin
dependencies {
    implementation("dev.tarkan.titlemanager:engine-color:3.0.0-SNAPSHOT")
}
```

Use the unsuffixed coordinate in a Kotlin Multiplatform common source set. A Maven JVM application uses `engine-color-jvm`.

## Sample a gradient

Stops can mix strict `#RRGGBB` and opaque `oklch()` notation. Choose the interpolation space independently with `RGB`, `HSL`, `HSL Long`, `OKLCH` or `OKLCH Long`. Names are case-insensitive. Construct the gradient once with at least two stops. Sampling clamps finite positions to the endpoints and returns packed 24-bit sRGB.

```kotlin
import dev.tarkan.titlemanager.engine.color.Gradient

val gradient = Gradient(arrayOf("#ff0000", "oklch(.6 .5 30)", "#bbbbbb"), "OKLCH")
check(gradient.sampleRgb(.75) == 0xff624e)
```

For browser use, install the generated `engine/color/build/dist/js/productionLibrary` directory as a local package. It contains the ES module and TypeScript declarations.

```js
import { Gradient } from "@titlemanager/color"

const gradient = new Gradient(["#ff0000", "oklch(.6 .5 30)", "#bbbbbb"], "OKLCH")
console.log(gradient.sampleRgb(0.75).toString(16)) // ff624e
```

Use `parseColor` to retain OKLCH channels, `parseColorRgb` for a display value or `parseHexColorRgb` to require hexadecimal input. Invalid stops, unsupported modes and non-finite positions raise an error.

## Existing Core callers

Replace `TitleManagerCoreApi.createGradient(stops, mode)` and `GradientSampler(stops, mode)` with `Gradient(stops, mode)`. Import `Gradient`, `parseColor`, `parseColorRgb` and `parseHexColorRgb` directly from `dev.tarkan.titlemanager.engine.color`. In Java, use `ColorsKt` for the parsing functions. Core exports the library transitively. Browser callers can import the same names from `@titlemanager/core`. Named animations and motion effects prepare the same `Gradient` directly. Core keeps Minecraft formatting and the [inline endpoint rules](../../docs/adr/0006-choose-gradient-interpolation-independently-of-color-notation.md). For three characters, an inline RGB gradient samples 0, ⅓ and ⅔. An inline OKLCH gradient samples 0, ½ and 1.
