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

## Reproduce the comparison

Use JDK 25 and Python 3. Build the baseline in a separate checkout with `./gradlew preparePluginReleaseJar` and save its release JAR as `/tmp/titlemanager-before.jar`. From the candidate checkout run

```sh
./gradlew check :minecraft:yaml:allTests :minecraft:yaml:checkKotlinAbi \
    :apps:bukkit-plugin:generateHudConfigurationGuide :apps:bukkit-plugin:bundleConfigurationSchemas \
    preparePluginReleaseJar
python3 scripts/yaml/compare.py /tmp/titlemanager-before.jar build/release-assets/TitleManager-3.0.0-SNAPSHOT.jar
```

The [comparison](../scripts/yaml/compare.py) verifies the engine classes in the candidate and compares selected validation errors. It runs the [Java probe](../scripts/yaml/Probe.java) against each standalone JAR and compares the resulting directories byte for byte. Fixtures cover fresh installs, legacy migration, Sidebar preview and application, per-world overrides, comments, blank rows, backups and conversion of 200 announcements.

Each of four pairs alternates which revision runs first. Each JVM warms up ten times and records 21 samples. The probe measures elapsed time and bytes allocated on the calling thread for a directory load and an offline Sidebar preview. Preview includes temporary directory I/O. These measurements do not establish retained heap, live tick cost or server performance. Follow the [runtime comparison requirements](agents/performance.md) before opening a PR.
