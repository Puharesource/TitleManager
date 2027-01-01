# YAML loading and conversion

TitleManager uses SnakeYAML Engine KMP 5.0.0 for the JVM and JavaScript reader, the Bukkit plugin, the offline validator and schema tooling. The [original experiment for #773](https://github.com/Puharesource/TitleManager/blob/18f19c5e3ab38f0ea165996041fe328f174511a6/docs/yaml-evaluation.md) evaluated sharing an engine while keeping Kaml. This implementation removes both Kaml and the separate JVM SnakeYAML Engine.

## Compatibility

- The [shared reader](../minecraft/yaml/README.md) consumes parser events before implicit type resolution. It retains source locations, omitted fields, explicit nulls and the spelling of numeric or boolean text. Invalid documents keep the structural diagnostic category. Error wording can change, and the reader limits nesting to 256 levels.
- The plugin decodes settings from the same source tree using the existing Kotlin serialization models. Their descriptors determine field types and required properties. Omitted fields still use model defaults. The adapter builds a JSON tree in memory without writing or re-parsing text. Typed settings ignore tags on values, as before. Root tags, tagged keys and tags in documents with extensions remain invalid.
- The 2.x migrator and the node editor use the engine's JSON schema for scalar resolution. The default core schema would change unquoted strings such as `TRUE`, `Null` and `0x10`. The editor reads comments and scalar styles and batches additions to named maps.
- Parsing happens during configuration loading, validation and explicit edits. The plugin shares the resulting configuration across players. This change adds no per-tick work or packet delivery.

## Results

The baseline at `6f2f28e2` used Kaml 0.104.0, SnakeYAML Engine KMP 4.0.1 and JVM SnakeYAML Engine 3.2. The release JAR went from 23,487,221 to 22,980,170 bytes, a reduction of 507,051 bytes (2.16%). All 22 editor schemas matched byte for byte. The generated HUD guide and published JVM and JavaScript API signatures were unchanged.

The packaged comparison produced byte-for-byte identical files and backups in all four pairs. The table shows the median of the four per-process medians on an Apple M5 Pro running macOS 27.2.1 and Temurin 25.0.5.1+2.

| Operation | Baseline time | KMP 5 time | Baseline allocated bytes | KMP 5 allocated bytes |
| --- | ---: | ---: | ---: | ---: |
| Load configuration | 1.90 ms | 1.91 ms | 1,286,904 | 1,208,040 |
| Preview Sidebar conversion | 18.22 ms | 17.73 ms | 3,619,412 | 3,451,080 |

The time ranges overlap. The probe consistently recorded fewer allocated bytes for both operations.

## Current checks

- [Portable YAML tests](../minecraft/yaml/src/commonTest/kotlin/dev/tarkan/titlemanager/minecraft/yaml) cover shared parsing and Diagnostics. [YamlCompatibilityTest](../apps/bukkit-plugin/src/test/kotlin/YamlCompatibilityTest.kt) preserves scalar spelling, defaults, field paths and 2.x backups through reload.
- [ValidatorCliTest](../apps/bukkit-plugin/src/test/kotlin/ValidatorCliTest.kt) checks the packaged parser, rejects extra YAML engines and verifies that unknown settings, malformed sequences and duplicate keys leave the source directory untouched. It also checks fresh defaults, Sidebar preview, comments, blank rows and apply with a backup.
- [HudDesignerSidebarTest](../apps/bukkit-plugin/src/test/kotlin/HudDesignerSidebarTest.kt) checks per-world replacements and inherited values. [HudDesignerMigrationTest](../apps/bukkit-plugin/src/test/kotlin/HudDesignerMigrationTest.kt) converts 200 Announcements, checks the backup and reloads every schedule and title.

```sh
./gradlew :minecraft:yaml:jvmTest :apps:bukkit-plugin:test --tests YamlCompatibilityTest \
    --tests ValidatorCliTest --tests HudDesignerSidebarTest --tests HudDesignerMigrationTest
```

## Historical comparison

Use the [original instructions and probe at `dd0c07c9`](https://github.com/Puharesource/TitleManager/blob/dd0c07c9f42139b473416f5df6735474a2f51cbb/docs/yaml-evaluation.md#reproduce-the-comparison) with [baseline `6f2f28e2`](https://github.com/Puharesource/TitleManager/commit/6f2f28e206bc7b3dced5a9c90789958830a379ba). The [comparison programs](https://github.com/Puharesource/TitleManager/tree/dd0c07c9f42139b473416f5df6735474a2f51cbb/scripts/yaml) checked engine classes, validation errors and byte-for-byte equality of the resulting directories. Those revisions predate versioned global configuration and the corrected 2.x Sidebar import.

Each of four pairs alternates which revision runs first. Each JVM warms up ten times and records 21 samples. The probe measures elapsed time and bytes allocated on the calling thread for a directory load and an offline Sidebar preview. Preview includes temporary directory I/O. These measurements do not establish retained heap, live tick cost or server performance. Follow the [runtime comparison requirements](agents/performance.md) before opening a PR.
