# Keep i18n4k in the Bukkit application

The [#772 experiment](https://github.com/Puharesource/TitleManager/issues/772) saved **678,810 bytes (2.69%)** with a small Kotlin generator. Both implementations handled the sampled commands. Keep i18n4k 0.11.2 for now. The prototype assumes exactly two languages, valid Kotlin keys and contiguous single-digit parameters. It can silently ignore translation-only keys or accept a translation with the wrong slots. The saving is real, but these tests cannot establish safe migration of every message or future catalog edits.

Only the Bukkit application requires i18n4k. Keep the [UTF-8 catalogues](../apps/bukkit-plugin/src/main/i18n) there. The engine and Minecraft libraries have no command translation dependency.

## Current checks

The [command integration tests](../apps/bukkit-plugin/src/test/kotlin/TitleManagerPluginCommandIntegrationTest.kt) run the installed command through MockBukkit. A migrated Danish console receives a literal `{0}` in its confirmation and Danish usage inside the English error. A Canadian French player gets English fallback messages while the Player list keeps the server's Danish decimal separator and weekday. [ValidatorCliTest](../apps/bukkit-plugin/src/test/kotlin/ValidatorCliTest.kt) checks that the packaged plugin includes i18n4k.

```sh
./gradlew :apps:bukkit-plugin:test --tests 'TitleManagerPluginCommandIntegrationTest.migrated command*' \
    --tests 'TitleManagerPluginCommandIntegrationTest.untranslated*' --tests 'ValidatorCliTest.the plugin bundles*'
```

## Historical comparison

To reproduce the measurements, follow the [original instructions at `a7ad5419`](https://github.com/Puharesource/TitleManager/blob/a7ad541990f1aa1263243fa24a36b84c280df3b2/docs/localization.md#reproduce) in a checkout of that revision. Its [runner and generator](https://github.com/Puharesource/TitleManager/tree/a7ad541990f1aa1263243fa24a36b84c280df3b2/scripts/localization) compared two temporary exports of [`1c894f19`](https://github.com/Puharesource/TitleManager/commit/1c894f19f7052873ed35cc57997a5da4b8cb83ea), applying the prototype only to the second. Both builds used three workers and disabled the build cache. At that revision the 20 bundles contained 114 English messages and three Danish translations.

## Command behaviour

The historical dispatcher fixture registers the real Actionbar broadcast command directly as `bc`. It captures the console sender's text with legacy colour codes stripped. The server has no recipients. The fixture tests confirmations and errors, leaving delivery and styling outside this comparison.

| Input | Both implementations |
| --- | --- |
| `da-DK`, broadcast `Hej {0}` | `Du har udsendt actionbar titlen "Hej {0}".` The argument stays literal. |
| `fr-CA`, broadcast `Hej` | `You have broadcast the actionbar title "Hej".` |
| `da-DK`, no arguments | English `Invalid parameters. Correct usage:` followed by Danish usage ending in `<titel>`. |
| Remove only Danish `usage` after packaging and repeat | English usage including `[-animationMode=loop\|hold]` and `[-message=<id>] [text]`. |
| Also remove the only `invalidUsage` key | Kotlin compilation must fail at `TitleManagerSubCommand.kt` with `Unresolved reference 'invalidUsage'`. |

Incomplete translations fall back without a user-visible warning. A missing referenced accessor gives a compiler diagnostic at the caller. Neither check supplies a catalog-level diagnostic for translators.

## Measurements

Apple M5 Pro, macOS 27.2.1, Temurin 25.0.5.1+2, Gradle 9.9.4 and Kotlin 2.5.0. The comparison uses the unmodified catalogs before either missing-key probe.

| Measure | i18n4k | Generated |
| --- | ---: | ---: |
| Release JAR, bytes | 25,244,925 | 24,566,115 |
| Generated Kotlin, bytes | 51,160 | 11,249 |
| Generation task, ms | 83 | 55 |
| Plugin Kotlin compilation, s | 6.033 | 5.684 |
| First description lookup, ms | 41.43 (37.35–52.51) | 12.39 (11.66–14.04) |
| Warm description lookup, ns/op | 25.16 (22.46–27.66) | 2.80 (2.57–3.04) |
| Warm parameterized component, ns/op | 584 (556–777) | 444 (434–473) |

The only removed shipped artifacts were `i18n4k-core-jvm:0.11.2` and its transitives `atomicfu-jvm:0.32.1` and `kotlinx-collections-immutable-jvm:0.4.0`. Their compressed classes account for 272,259, 53,382 and 209,959 bytes respectively. TitleManager classes fell by 23,263 bytes, resources by 651 and ZIP overhead by 119,296. No artifacts were added.

Build times come from one Gradle profile per export, i18n4k first. Shared daemon state and concurrent work can affect either build. The historical Java probe compiles against each release JAR separately. Runtime values show the median and range across six fresh JVMs per variant, reversing order each pair. The first lookup includes bundle initialization and class loading after JVM startup. Warm runs alternate Danish and Canadian French and store each result in a volatile field. They measure one million description lookups after 100,000 warmups and 100,000 text-to-component operations after 20,000 warmups. The latter includes Adventure rendering.

These are isolated estimates. Commands and suggestions trigger lookups on demand. This exercise cannot predict plugin enable time, allocation, retained memory or Paper tick cost. No runtime, dependencies or shipped defaults change, so the HUD benchmarks and live Paper profile are exempt for this evaluation.

## Before reconsidering

The published Gradle module metadata for `de.comahe.i18n4k:i18n4k-core:0.11.2` lists JVM, JavaScript and macOS ARM64 variants. Only the JVM implementation was exercised. The prototype uses JVM `Properties` at build time and emits `java.util.Locale` plus `@JvmField`. A shared version would need a portable locale input and target tests. Keep either solution at the application boundary.

A replacement would take ownership of key validation, escaping, plural or regional rules as needed, and Gradle integration. Keep the existing UTF-8 files. Compare every locale and key, including literal backslashes, reordered parameters and styled component arguments. Reject duplicate keys, missing source entries and mismatched slots with file and key diagnostics. Migrate the command description types and formatter adapters, remove the Gradle plugin, dependency and Shadow rules, then repeat packaging, command and [runtime checks](agents/performance.md) before shipping.
